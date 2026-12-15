package com.tayyar.order;

public enum OrderStatus {
    PENDING_PAYMENT,
    PLACED,
    ACCEPTED,
    PREPARING,
    READY_FOR_PICKUP,
    OUT_FOR_DELIVERY,
    DELIVERED,
    DELIVERY_FAILED,
    PAYMENT_FAILED,
    REJECTED,
    CANCELLED;

    boolean isTerminal() {
        return switch (this) {
            case DELIVERED, DELIVERY_FAILED, PAYMENT_FAILED, REJECTED, CANCELLED -> true;
            case PENDING_PAYMENT, PLACED, ACCEPTED, PREPARING, READY_FOR_PICKUP, OUT_FOR_DELIVERY -> false;
        };
    }
}
