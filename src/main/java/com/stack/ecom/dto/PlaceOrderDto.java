package com.stack.ecom.dto;

/** What Razorpay Checkout returns to the browser after a successful payment. */
public record PlaceOrderDto(String razorpayOrderId, String razorpayPaymentId, String razorpaySignature) {
}
