package com.stack.ecom.services.checkout;

import com.stack.ecom.dto.OrderDto;
import com.stack.ecom.exceptions.PaidButNotPlacedException;
import com.stack.ecom.exceptions.ValidationException;
import com.stack.ecom.repository.PaymentAttemptRepository;
import com.stack.ecom.services.payment.PaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The browser and the Razorpay webhook both report successful payments, in any order and possibly
 * more than once. Either one is enough to place the order.
 */
@Service
public class PaymentConfirmation {

    private static final Logger log = LoggerFactory.getLogger(PaymentConfirmation.class);

    private final PaymentGateway gateway;
    private final PaymentAttemptRepository payments;
    private final CheckoutService checkout;
    private final RefundService refunds;

    public PaymentConfirmation(PaymentGateway gateway, PaymentAttemptRepository payments,
                               CheckoutService checkout, RefundService refunds) {
        this.gateway = gateway;
        this.payments = payments;
        this.checkout = checkout;
        this.refunds = refunds;
    }

    public OrderDto fromBrowser(Long userId, String gatewayOrderId, String paymentId, String signature) {
        if (!gateway.isSignatureValid(gatewayOrderId, paymentId, signature)
                || !payments.existsByGatewayOrderIdAndUserId(gatewayOrderId, userId)) {
            throw new ValidationException("Payment could not be verified");
        }
        return confirm(gatewayOrderId, paymentId);
    }

    /**
     * For payments reported by Razorpay itself, through the webhook or a lookup.
     * Never throws for a payment that is settled or not ours, because Razorpay would keep resending it.
     */
    public void fromGateway(String gatewayOrderId, String paymentId) {
        if (payments.findOrderId(gatewayOrderId).isEmpty()) {
            log.warn("Payment ignored: gateway order {} was not raised by this shop", gatewayOrderId);
            return;
        }
        try {
            confirm(gatewayOrderId, paymentId);
        } catch (ValidationException e) {
            log.warn("Payment {} did not place an order: {}", paymentId, e.getMessage());
        }
    }

    private OrderDto confirm(String gatewayOrderId, String paymentId) {
        Long orderId = payments.findOrderId(gatewayOrderId)
                .orElseThrow(() -> new ValidationException("Payment not found"));
        try {
            return checkout.placeOrder(orderId, gatewayOrderId, paymentId);
        } catch (PaidButNotPlacedException e) {
            // The failed checkout has rolled back, so the refund is recorded in its own transaction
            refunds.refundUnplaced(gatewayOrderId, paymentId, e.getMessage());
            throw new ValidationException("Your order was not placed because " + e.getMessage()
                    + ". Your payment " + paymentId + " is being refunded.");
        }
    }
}
