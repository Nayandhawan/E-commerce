package com.stack.ecom.enums;

public enum PaymentStatus {
    /** Payment started, nothing confirmed yet. */
    CREATED,
    /** Paid, and an order was placed for it. */
    PAID,
    /** The money must go back to the customer. Retried until the gateway accepts it. */
    REFUND_PENDING,
    REFUNDED
}
