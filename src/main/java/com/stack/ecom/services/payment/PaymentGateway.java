package com.stack.ecom.services.payment;

import java.util.Optional;

public interface PaymentGateway {

    /** Creates a payment order for a fixed amount and returns the gateway's order id. */
    String createOrder(long amountInPaise, String receipt);

    /** True only if the gateway signed this exact order and payment pair. */
    boolean isSignatureValid(String gatewayOrderId, String paymentId, String signature);

    /** True only if the gateway sent exactly this webhook body. */
    boolean isWebhookValid(byte[] body, String signature);

    /** The payment that was captured for this gateway order, if there is one. */
    Optional<String> findCapturedPayment(String gatewayOrderId);

    /** Safe to repeat. Returns the refund id, or a marker if the payment was already refunded. */
    String refundInFull(String paymentId);

    String publicKey();
}
