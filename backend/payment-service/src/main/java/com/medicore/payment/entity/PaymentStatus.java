package com.medicore.payment.entity;

public enum PaymentStatus {
    PENDING,
    AUTHORIZED,
    CAPTURED,
    REFUND_PENDING,
    REFUNDED,
    FAILED;

    public boolean canTransitionTo(PaymentStatus next) {
        return switch (this) {
            case PENDING -> next == AUTHORIZED || next == FAILED;
            case AUTHORIZED -> next == CAPTURED;
            case CAPTURED -> next == REFUND_PENDING;
            case REFUND_PENDING -> next == REFUNDED;
            case REFUNDED, FAILED -> false;
        };
    }
}
