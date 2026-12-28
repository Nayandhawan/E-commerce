package com.stack.ecom.services.checkout;

import com.stack.ecom.repository.PaymentAttemptRepository;
import com.stack.ecom.services.payment.PaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * Catches payments that neither the browser nor the webhook reported, by asking Razorpay.
 * Recent attempts are left alone, because the customer may still be paying.
 */
@Service
public class PaymentRecovery {

    private static final Logger log = LoggerFactory.getLogger(PaymentRecovery.class);

    private final PaymentAttemptRepository payments;
    private final PaymentGateway gateway;
    private final PaymentConfirmation confirmation;

    public PaymentRecovery(PaymentAttemptRepository payments, PaymentGateway gateway, PaymentConfirmation confirmation) {
        this.payments = payments;
        this.gateway = gateway;
        this.confirmation = confirmation;
    }

    @Scheduled(initialDelayString = "${app.payment-recovery-ms:300000}", fixedDelayString = "${app.payment-recovery-ms:300000}")
    public void recoverRecent() {
        Instant now = Instant.now();
        recover(now.minus(Duration.ofDays(1)), now.minus(Duration.ofMinutes(3)));
    }

    public void recover(Instant from, Instant to) {
        for (String gatewayOrderId : payments.findUnfinished(Date.from(from), Date.from(to))) {
            try {
                gateway.findCapturedPayment(gatewayOrderId)
                        .ifPresent(paymentId -> confirmation.fromGateway(gatewayOrderId, paymentId));
            } catch (RuntimeException e) {
                log.warn("Could not check payment order {}: {}", gatewayOrderId, e.getMessage());
            }
        }
    }
}
