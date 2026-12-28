package com.stack.ecom.dto;

/** Amount is in rupees. */
public record PaymentOrderDto(String razorpayOrderId, long amount, String currency, String keyId) {}
