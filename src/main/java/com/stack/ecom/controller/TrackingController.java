package com.stack.ecom.controller;

import com.stack.ecom.dto.TrackingDto;
import com.stack.ecom.services.customer.cart.CartService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class TrackingController {

    private final CartService cartService;

    public TrackingController(CartService cartService){
        this.cartService = cartService;
    }

    @GetMapping("/api/customer/cart/track/{trackingId}")
    public ResponseEntity<TrackingDto> searchOrderByTrackingId(@PathVariable UUID trackingId){
        return ResponseEntity.of(cartService.trackOrder(trackingId));
    }
}
