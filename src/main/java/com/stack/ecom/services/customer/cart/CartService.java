package com.stack.ecom.services.customer.cart;

import com.stack.ecom.dto.AddProductInCartDto;
import com.stack.ecom.dto.GuestCartItem;
import com.stack.ecom.dto.OrderDto;
import com.stack.ecom.dto.TrackingDto;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CartService {

    ResponseEntity<?> addProductToCart(AddProductInCartDto addProductInCartDto);

    /** Moves a visitor's cart into the account. Returns a message for each item that could not be moved as asked. */
    List<String> mergeGuestCart(Long userId, List<GuestCartItem> items);

    OrderDto getCartByUserId(Long userId);

    OrderDto applyCoupon(Long userId, String code);

    OrderDto removeCoupon(Long userId);

    OrderDto increaseProductQuantity(AddProductInCartDto addProductInCartDto);

    OrderDto decreaseProductQuantity(AddProductInCartDto addProductInCartDto);

    List<OrderDto> getPlacedOrder(Long userId);

    Optional<TrackingDto> trackOrder(UUID trackingId);

    OrderDto removeFromCart(Long userId, Long productId);

    ResponseEntity<?> cancelOrder(Long userId, Long orderId);

    ResponseEntity<?> requestReturn(Long userId, Long orderId, String reason);
}
