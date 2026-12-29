package com.stack.ecom.services.customer.cart;

import com.stack.ecom.dto.AddProductInCartDto;
import com.stack.ecom.dto.CartItemsDto;
import com.stack.ecom.dto.GuestCartItem;
import com.stack.ecom.dto.OrderDto;
import com.stack.ecom.dto.TrackingDto;
import com.stack.ecom.entity.*;
import com.stack.ecom.enums.OrderStatus;
import com.stack.ecom.exceptions.ValidationException;
import com.stack.ecom.repository.*;
import com.stack.ecom.services.checkout.CartPricing;
import com.stack.ecom.services.checkout.RefundService;
import com.stack.ecom.services.checkout.StockService;
import com.stack.ecom.services.notification.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class CartServiceImpl implements CartService {

    private static final int MAX_GUEST_ITEMS = 50;

    @Autowired private OrderRepository orderRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CartItemsRepository cartItemsRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private CouponRepository couponRepository;
    @Autowired private NotificationService notificationService;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private StockService stockService;
    @Autowired private RefundService refundService;

    @Transactional
    public ResponseEntity<?> addProductToCart(AddProductInCartDto dto) {
        Order cart = lockCart(dto.getUserId());
        if (cart == null) {
            Optional<User> user = userRepository.findById(dto.getUserId());
            if (user.isEmpty()) return ResponseEntity.status(HttpStatus.NOT_FOUND).body("User not found");
            cart = orderRepository.save(Order.emptyCartFor(user.get()));
        }
        Optional<Product> found = productRepository.findById(dto.getProductId());
        if (found.isEmpty()) return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Product Not Found");
        if (findItem(cart, dto.getProductId()) != null) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("Product already exists in the cart.");
        }

        CartItems item = addItem(cart, found.get(), dto.getVariantId());
        CartPricing.refresh(cart);
        return ResponseEntity.status(HttpStatus.CREATED).body(item.cartItemsDto());
    }

    private CartItems addItem(Order cart, Product product, Long variantId) {
        CartItems item = new CartItems();
        item.setProduct(product);
        item.setPrice(product.getPrice());
        item.setQuantity(1L);
        item.setUser(cart.getUser());
        item.setOrder(cart);
        chooseVariant(item, variantId);
        if (stockService.available(item) < 1) throw new ValidationException(product.getName() + " is out of stock");

        item = cartItemsRepository.save(item);
        if (cart.getCartItems() == null) cart.setCartItems(new ArrayList<>());
        cart.getCartItems().add(item);
        return item;
    }

    /** Sending the same cart twice changes nothing, because the larger quantity wins instead of the sum. */
    @Transactional
    public List<String> mergeGuestCart(Long userId, List<GuestCartItem> items) {
        if (items.size() > MAX_GUEST_ITEMS) throw new ValidationException("Too many items");
        List<String> problems = new ArrayList<>();
        Order cart = lockCart(userId);
        if (cart == null) cart = orderRepository.save(Order.emptyCartFor(userRepository.findById(userId).orElseThrow()));
        for (GuestCartItem wanted : items) {
            Product product = wanted.productId() == null ? null : productRepository.findById(wanted.productId()).orElse(null);
            if (product == null) {
                problems.add("An item in your cart is no longer sold");
                continue;
            }
            try {
                CartItems item = findItem(cart, product.getId());
                if (item == null) {
                    item = addItem(cart, product, wanted.variantId());
                } else if (!Objects.equals(item.getVariantId(), wanted.variantId())) {
                    problems.add(product.getName() + " was already in your cart as " + item.getVariantLabel());
                    continue;
                }
                long asked = Math.max(item.getQuantity(), wanted.quantity());
                long available = stockService.available(item);
                if (asked > available) problems.add("Only " + available + " of " + product.getName() + " in stock");
                item.setQuantity(Math.max(item.getQuantity(), Math.min(asked, available)));
            } catch (ValidationException e) {
                problems.add(e.getMessage());
            }
        }
        CartPricing.refresh(cart);
        return problems;
    }

    private void chooseVariant(CartItems item, Long variantId) {
        List<ProductVariant> options = variantRepository.findAllByProductId(item.getProduct().getId());
        if (options.isEmpty()) return;
        ProductVariant chosen = options.stream().filter(v -> v.getId().equals(variantId)).findFirst()
                .orElseThrow(() -> new ValidationException("Please choose an option for " + item.getProduct().getName()));
        item.setVariantId(chosen.getId());
        item.setVariantLabel(chosen.label());
    }

    @Transactional(readOnly = true)
    public OrderDto getCartByUserId(Long userId) {
        List<Order> pending = orderRepository.findByUserIdAndOrderStatusWithItems(userId, OrderStatus.PENDING);
        Order activeOrder = pending.isEmpty() ? null : pending.get(0);
        if (activeOrder == null) {
            OrderDto empty = new OrderDto();
            empty.setCartItems(Collections.emptyList());
            return empty;
        }
        // A product may have been deleted since the last change. This read does not save anything.
        CartPricing.refresh(activeOrder);
        List<CartItemsDto> cartItemsDtoList = activeOrder.getCartItems() != null
                ? activeOrder.getCartItems().stream().map(CartItems::cartItemsDto).toList()
                : Collections.emptyList();
        OrderDto orderDto = new OrderDto();
        orderDto.setAmount(activeOrder.getAmount());
        orderDto.setId(activeOrder.getId());
        orderDto.setOrderStatus(activeOrder.getOrderStatus());
        orderDto.setDiscount(activeOrder.getDiscount());
        orderDto.setTotalAmount(activeOrder.getTotalAmount());
        orderDto.setCartItems(cartItemsDtoList);
        if (activeOrder.getCoupon() != null) {
            Coupon coupon = activeOrder.getCoupon();
            orderDto.setCouponName(coupon.getName());
            List<CartItems> eligibleItems = CartPricing.eligibleItems(coupon, CartPricing.itemsOf(activeOrder));
            orderDto.setDiscountedProductIds(eligibleItems.stream()
                    .map(item -> item.getProduct().getId())
                    .collect(Collectors.toList()));
            orderDto.setEligibleSubtotal(CartPricing.subtotal(eligibleItems));
        }
        return orderDto;
    }

    @Transactional
    public OrderDto applyCoupon(Long userId, String code) {
        Order cart = requireCart(userId);
        Coupon coupon = couponRepository.findByCode(code)
                .orElseThrow(() -> new ValidationException("Coupon not found"));
        String problem = CartPricing.couponProblem(coupon, CartPricing.itemsOf(cart));
        if (problem != null) throw new ValidationException(problem);
        cart.setCoupon(coupon);
        CartPricing.refresh(cart);
        return cart.getOrderDto();
    }

    @Transactional
    public OrderDto removeCoupon(Long userId) {
        Order cart = requireCart(userId);
        cart.setCoupon(null);
        CartPricing.refresh(cart);
        return cart.getOrderDto();
    }

    @Transactional
    public OrderDto increaseProductQuantity(AddProductInCartDto dto) {
        Order cart = requireCart(dto.getUserId());
        CartItems item = requireItem(cart, dto.getProductId());
        if (stockService.available(item) <= item.getQuantity()) {
            throw new ValidationException("Only " + stockService.available(item) + " in stock");
        }
        item.setQuantity(item.getQuantity() + 1);
        CartPricing.refresh(cart);
        return cart.getOrderDto();
    }

    @Transactional
    public OrderDto decreaseProductQuantity(AddProductInCartDto dto) {
        Order cart = requireCart(dto.getUserId());
        CartItems item = requireItem(cart, dto.getProductId());
        if (item.getQuantity() <= 1) return remove(cart, item);
        item.setQuantity(item.getQuantity() - 1);
        CartPricing.refresh(cart);
        return cart.getOrderDto();
    }

    @Transactional
    public OrderDto removeFromCart(Long userId, Long productId) {
        Order cart = requireCart(userId);
        CartItems item = findItem(cart, productId);
        return item == null ? cart.getOrderDto() : remove(cart, item);
    }

    private OrderDto remove(Order cart, CartItems item) {
        cart.getCartItems().removeIf(i -> i.getId().equals(item.getId()));
        cartItemsRepository.delete(item);
        CartPricing.refresh(cart);
        return cart.getOrderDto();
    }

    private Order lockCart(Long userId) {
        List<Order> carts = orderRepository.lockByUserIdAndOrderStatus(userId, OrderStatus.PENDING);
        return carts.isEmpty() ? null : carts.get(0);
    }

    private Order requireCart(Long userId) {
        Order cart = lockCart(userId);
        if (cart == null) throw new ValidationException("No active cart found");
        return cart;
    }

    private static CartItems findItem(Order cart, Long productId) {
        return CartPricing.itemsOf(cart).stream()
                .filter(i -> i.getProduct().getId().equals(productId)).findFirst().orElse(null);
    }

    private static CartItems requireItem(Order cart, Long productId) {
        CartItems item = findItem(cart, productId);
        if (item == null) throw new ValidationException("This product is not in your cart");
        return item;
    }

    @Transactional(readOnly = true)
    public List<OrderDto> getPlacedOrder(Long userId) {
        return orderRepository.findByUserIdAndOrderStatusIn(userId, List.of(
                OrderStatus.PLACED, OrderStatus.SHIPPED, OrderStatus.DELIVERED,
                OrderStatus.CANCELLED, OrderStatus.RETURN_REQUESTED, OrderStatus.RETURNED))
            .stream().sorted(Comparator.comparing(Order::getId).reversed()).map(Order::getOrderDto).collect(Collectors.toList());
    }

    public Optional<TrackingDto> trackOrder(UUID trackingId) {
        return orderRepository.findByTrackingId(trackingId).map(o -> new TrackingDto(
                o.getTrackingId(), o.getOrderStatus(), o.getDate(), o.getDeliveryCity(), o.getDeliveryState()));
    }

    /** The stock goes back and the refund is recorded in the same transaction as the cancellation. */
    @Transactional
    public ResponseEntity<?> cancelOrder(Long userId, Long orderId) {
        Optional<Order> found = lockOwnOrder(userId, orderId);
        if (found.isEmpty()) return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Order not found");
        Order order = found.get();
        if (order.getOrderStatus() == OrderStatus.CANCELLED)
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Order is already cancelled");
        if (order.getOrderStatus() != OrderStatus.PLACED)
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Order cannot be cancelled after it has been shipped");
        order.setOrderStatus(OrderStatus.CANCELLED);
        stockService.release(order);
        refundService.refundOrder(order, "Order cancelled by customer");
        notificationService.create(userId, "Your order #" + orderId + " has been cancelled.");
        return ResponseEntity.ok(order.getOrderDto());
    }

    @Transactional
    public ResponseEntity<?> requestReturn(Long userId, Long orderId, String reason) {
        Optional<Order> found = lockOwnOrder(userId, orderId);
        if (found.isEmpty()) return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Order not found");
        Order order = found.get();
        if (order.getOrderStatus() != OrderStatus.DELIVERED)
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Only delivered orders can be returned");
        if (reason.length() > 255) throw new ValidationException("Please keep the reason under 255 characters");
        order.setOrderStatus(OrderStatus.RETURN_REQUESTED);
        order.setReturnReason(reason);
        notificationService.create(userId, "Your return request for order #" + orderId + " has been submitted.");
        return ResponseEntity.ok(order.getOrderDto());
    }

    private Optional<Order> lockOwnOrder(Long userId, Long orderId) {
        return orderRepository.lockById(orderId)
                .filter(o -> o.getUser().getId().equals(userId) && o.getOrderStatus() != OrderStatus.PENDING);
    }
}
