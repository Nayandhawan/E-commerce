package com.stack.ecom.services.checkout;

import com.stack.ecom.entity.Order;
import com.stack.ecom.entity.PaymentAttempt;
import com.stack.ecom.enums.PaymentStatus;
import com.stack.ecom.repository.PaymentAttemptRepository;
import com.stack.ecom.services.notification.NotificationService;
import com.stack.ecom.services.payment.PaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Refunds are written to the database first and sent to the gateway afterwards.
 * If the gateway is down, the scheduled retry picks them up again.
 */
@Service
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    public record RefundRequested(Long attemptId) {
    }

    private final PaymentAttemptRepository payments;
    private final PaymentGateway gateway;
    private final NotificationService notifications;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;

    public RefundService(PaymentAttemptRepository payments, PaymentGateway gateway, NotificationService notifications,
                         ApplicationEventPublisher events, TransactionTemplate transaction) {
        this.payments = payments;
        this.gateway = gateway;
        this.notifications = notifications;
        this.events = events;
        this.transaction = transaction;
    }

    /** Refunds a payment that never became an order. Does nothing if it has already been dealt with. */
    @Transactional
    public void refundUnplaced(String gatewayOrderId, String paymentId, String reason) {
        PaymentAttempt attempt = payments.lockByGatewayOrderId(gatewayOrderId).orElseThrow();
        if (attempt.getStatus() != PaymentStatus.CREATED) return;
        attempt.setGatewayPaymentId(paymentId);
        request(attempt, reason);
        notifications.create(attempt.getUserId(), "Your order was not placed because " + reason + ". Your payment is being refunded.");
    }

    /** Joins the caller's transaction, so an order is never cancelled without its refund being recorded. */
    @Transactional
    public void refundOrder(Order order, String reason) {
        payments.findFirstByOrderIdAndStatus(order.getId(), PaymentStatus.PAID).ifPresentOrElse(
                attempt -> request(attempt, reason),
                () -> log.error("Order {} has no payment record. If it was paid, refund it in the Razorpay dashboard.", order.getId()));
    }

    private void request(PaymentAttempt attempt, String reason) {
        attempt.setStatus(PaymentStatus.REFUND_PENDING);
        attempt.setRefundReason(reason.length() > 255 ? reason.substring(0, 255) : reason);
        payments.save(attempt);
        events.publishEvent(new RefundRequested(attempt.getId()));
    }

    @Async
    @TransactionalEventListener
    public void onRequested(RefundRequested event) {
        send(event.attemptId());
    }

    @Scheduled(initialDelayString = "${app.refund-retry-ms:600000}", fixedDelayString = "${app.refund-retry-ms:600000}")
    public void retryPending() {
        payments.findIdsByStatus(PaymentStatus.REFUND_PENDING).forEach(this::send);
    }

    /** The row lock and the gateway's own check stop the same payment being refunded twice. */
    private void send(Long attemptId) {
        try {
            transaction.executeWithoutResult(tx -> {
                PaymentAttempt attempt = payments.lockById(attemptId).orElseThrow();
                if (attempt.getStatus() != PaymentStatus.REFUND_PENDING) return;
                attempt.setRefundId(gateway.refundInFull(attempt.getGatewayPaymentId()));
                attempt.setStatus(PaymentStatus.REFUNDED);
                notifications.create(attempt.getUserId(), "Your refund of ₹" + attempt.getAmountInPaise() / 100
                        + " has been issued. It can take 5 to 7 working days to reach you.");
            });
        } catch (RuntimeException e) {
            log.error("Refund for payment attempt {} failed and will be retried: {}", attemptId, e.getMessage());
        }
    }
}
