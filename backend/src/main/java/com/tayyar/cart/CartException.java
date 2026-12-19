package com.tayyar.cart;

import org.springframework.http.HttpStatus;

public class CartException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public CartException(HttpStatus status, String message) {
        this(status, status.name(), message);
    }

    private CartException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    String code() {
        return code;
    }

    static CartException unsupportedDelivery() {
        return new CartException(HttpStatus.CONFLICT, "DELIVERY_MODEL_UNAVAILABLE",
                "This branch cannot fulfill orders through Tayyar yet");
    }

    public static CartException invalid(String message) {
        return new CartException(HttpStatus.BAD_REQUEST, message);
    }

    public static CartException missing() {
        return new CartException(HttpStatus.NOT_FOUND, "Cart resource not found");
    }

    public static CartException conflict(String message) {
        return new CartException(HttpStatus.CONFLICT, message);
    }
}
