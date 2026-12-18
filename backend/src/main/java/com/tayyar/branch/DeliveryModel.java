package com.tayyar.branch;

public enum DeliveryModel {
    RESTAURANT_DELIVERY,
    TAYYAR_DELIVERY;

    public boolean supportsCheckout() {
        return this == TAYYAR_DELIVERY;
    }
}
