package com.stack.ecom.entity;

import com.stack.ecom.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.Date;

/** One order raised with the payment gateway, for one exact cart total. */
@Entity
@Getter
@Setter
@Table(name = "payment_attempts",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_payment_gateway_order", columnNames = "gateway_order_id"),
                @UniqueConstraint(name = "uk_payment_gateway_payment", columnNames = "gateway_payment_id")
        },
        indexes = {
                @Index(name = "idx_payment_order_status", columnList = "order_id,status"),
                @Index(name = "idx_payment_status", columnList = "status")
        })
public class PaymentAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gateway_order_id", nullable = false)
    private String gatewayOrderId;

    @Column(name = "gateway_payment_id")
    private String gatewayPaymentId;

    /** The cart being paid for. It keeps the same id once it becomes an order. */
    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long amountInPaise;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "VARCHAR(20)")
    private PaymentStatus status = PaymentStatus.CREATED;

    private String refundReason;
    private String refundId;

    @Temporal(TemporalType.TIMESTAMP)
    private Date createdAt = new Date();
}
