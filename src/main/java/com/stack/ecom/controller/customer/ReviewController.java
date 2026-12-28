package com.stack.ecom.controller.customer;


import com.stack.ecom.repository.OrderRepository;
import com.stack.ecom.utils.SecurityUtils;
import com.stack.ecom.dto.OrderedProductResponseDto;
import com.stack.ecom.dto.ReviewDto;
import com.stack.ecom.services.customer.review.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

@RestController
@RequestMapping("/api/customer")
public class ReviewController {

    private final ReviewService reviewService;
    private final OrderRepository orderRepository;
    private final SecurityUtils securityUtils;

    public ReviewController(ReviewService reviewService, OrderRepository orderRepository, SecurityUtils securityUtils){
        this.orderRepository = orderRepository;
        this.securityUtils = securityUtils;
        this.reviewService = reviewService;
    }

    @GetMapping("/cart/order/{orderId}")
    public ResponseEntity<OrderedProductResponseDto> getOrderedProductsDetailsByOrderId(@PathVariable Long orderId){
        if (orderRepository.findByIdAndUserId(orderId, securityUtils.getCurrentUserId()).isEmpty()) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(reviewService.getProductDetailsByOrderId(orderId));
    }

    @PostMapping("/reviews")
    public ResponseEntity<?> giveReview(@ModelAttribute ReviewDto reviewDto) throws IOException {
        reviewDto.setUserId(securityUtils.getCurrentUserId());
        ReviewDto reviewDto1 = reviewService.giveReview(reviewDto);
        if (reviewDto1 == null){
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Something went wrong.");
        }else {
            return ResponseEntity.status(HttpStatus.CREATED).body(reviewDto1);
        }
    }
}
