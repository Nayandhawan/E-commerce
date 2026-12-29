package com.stack.ecom.services.checkout;

import com.stack.ecom.dto.DeliveryDto;
import com.stack.ecom.dto.OrderDto;
import com.stack.ecom.dto.PaymentOrderDto;
import com.stack.ecom.entity.CartItems;
import com.stack.ecom.entity.Order;
import com.stack.ecom.entity.PaymentAttempt;
import com.stack.ecom.entity.User;
import com.stack.ecom.enums.OrderStatus;
import com.stack.ecom.enums.PaymentStatus;
import com.stack.ecom.exceptions.PaidButNotPlacedException;
import com.stack.ecom.exceptions.ValidationException;
import com.stack.ecom.repository.OrderRepository;
import com.stack.ecom.repository.PaymentAttemptRepository;
import com.stack.ecom.services.email.EmailService;
import com.stack.ecom.services.notification.NotificationService;
import com.stack.ecom.services.payment.PaymentGateway;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Turns a cart into a paid order. Every method locks the cart row first, so cart edits,
 * payment and checkout for one customer happen one at a time.
 */
@Service
public class CheckoutService {

    private final OrderRepository orders;
    private final PaymentAttemptRepository payments;
    private final PaymentGateway gateway;
    private final StockService stock;
    private final NotificationService notifications;
    private final EmailService emails;

    public CheckoutService(OrderRepository orders, PaymentAttemptRepository payments, PaymentGateway gateway,
                           StockService stock, NotificationService notifications, EmailService emails) {
        this.orders = orders;
        this.payments = payments;
        this.gateway = gateway;
        this.stock = stock;
        this.notifications = notifications;
        this.emails = emails;
    }

    /** Corrected prices are kept when this refuses to continue, so the customer sees them in the cart. */
    @Transactional(noRollbackFor = ValidationException.class)
    public PaymentOrderDto startPayment(Long userId, DeliveryDto delivery) {
        Order cart = orders.lockByUserIdAndOrderStatus(userId, OrderStatus.PENDING).stream().findFirst()
                .orElseThrow(() -> new ValidationException("No active cart found"));
        List<CartItems> items = CartPricing.itemsOf(cart);
        if (items.isEmpty()) throw new ValidationException("Your cart is empty");

        boolean pricesChanged = false;
        for (CartItems item : items) {
            if (!Objects.equals(item.getPrice(), item.getProduct().getPrice())) {
                item.setPrice(item.getProduct().getPrice());
                pricesChanged = true;
            }
        }
        String couponProblem = CartPricing.refresh(cart);
        if (pricesChanged) throw new ValidationException("Prices in your cart have changed. Please review it and try again.");
        if (couponProblem != null) throw new ValidationException("Your coupon was removed: " + couponProblem);

        for (CartItems item : items) {
            if (stock.available(item) < item.getQuantity()) {
                throw new ValidationException("Not enough stock for " + item.getProduct().getName());
            }
        }
        if (cart.getAmount() <= 0) throw new ValidationException("There is nothing to pay for in this cart");

        cart.setDeliveryStreet(delivery.street());
        cart.setDeliveryCity(delivery.city());
        cart.setDeliveryState(delivery.state());
        cart.setDeliveryZipCode(delivery.zipCode());
        cart.setDeliveryCountry(delivery.country());
        cart.setAddress(delivery.oneLine());
        cart.setOrderDescription(delivery.orderDescription());

        long amountInPaise = cart.getAmount() * 100;
        PaymentAttempt attempt = payments
                .findFirstByOrderIdAndStatusAndAmountInPaiseOrderByIdDesc(cart.getId(), PaymentStatus.CREATED, amountInPaise)
                .orElseGet(() -> newAttempt(cart, userId, amountInPaise));
        return new PaymentOrderDto(attempt.getGatewayOrderId(), cart.getAmount(), "INR", gateway.publicKey());
    }

    private PaymentAttempt newAttempt(Order cart, Long userId, long amountInPaise) {
        PaymentAttempt attempt = new PaymentAttempt();
        attempt.setGatewayOrderId(gateway.createOrder(amountInPaise, "cart_" + cart.getId()));
        attempt.setOrderId(cart.getId());
        attempt.setUserId(userId);
        attempt.setAmountInPaise(amountInPaise);
        return payments.save(attempt);
    }

    /**
     * Call only with a payment the gateway has vouched for. Safe to repeat: the same payment
     * always returns the same order, whether the browser or the webhook arrives first.
     */
    @Transactional
    public OrderDto placeOrder(Long orderId, String gatewayOrderId, String paymentId) {
        Order order = orders.lockById(orderId).orElseThrow(() -> new ValidationException("Order not found"));
        PaymentAttempt attempt = payments.lockByGatewayOrderId(gatewayOrderId)
                .orElseThrow(() -> new ValidationException("Payment not found"));

        if (attempt.getStatus() != PaymentStatus.CREATED) {
            if (attempt.getStatus() == PaymentStatus.PAID && paymentId.equals(attempt.getGatewayPaymentId())) {
                return order.getOrderDto();
            }
            throw new ValidationException("This payment has already been processed");
        }
        if (order.getOrderStatus() != OrderStatus.PENDING) throw new PaidButNotPlacedException("this cart was already paid for");
        // The first two catch products that were deleted while the customer was paying
        if (CartPricing.itemsOf(order).isEmpty()
                || CartPricing.subtotal(CartPricing.itemsOf(order)) != order.getTotalAmount()
                || order.getAmount() * 100 != attempt.getAmountInPaise()) {
            throw new PaidButNotPlacedException("the cart changed after payment started");
        }
        CartItems shortItem = stock.reserve(order);
        if (shortItem != null) throw new PaidButNotPlacedException(shortItem.getProduct().getName() + " sold out");

        attempt.setGatewayPaymentId(paymentId);
        attempt.setStatus(PaymentStatus.PAID);
        order.setDate(new Date());
        order.setOrderStatus(OrderStatus.PLACED);
        order.setTrackingId(UUID.randomUUID());

        User user = order.getUser();
        orders.save(Order.emptyCartFor(user));
        notifications.create(user.getId(), "Order placed: " + CartPricing.describe(order));
        emails.sendOrderConfirmation(user.getEmail(), user.getName(), order, CartPricing.describe(order));
        return order.getOrderDto();
    }
}
