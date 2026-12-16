package com.tayyar.checkout;

import com.tayyar.auth.SessionPrincipal;
import com.tayyar.auth.AuthRateLimiter;
import com.tayyar.auth.IdentityProperties;
import com.tayyar.operations.CheckoutMetrics;

import jakarta.validation.Valid;

import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/checkout")
public class CheckoutController {
    private final CheckoutService service;
    private final AuthRateLimiter limiter;
    private final IdentityProperties properties;
    private final CheckoutMetrics metrics;

    public CheckoutController(CheckoutService service, AuthRateLimiter limiter,
            IdentityProperties properties, CheckoutMetrics metrics) {
        this.service = service;
        this.limiter = limiter;
        this.properties = properties;
        this.metrics = metrics;
    }

    @PostMapping("/quote")
    public ResponseEntity<CheckoutDtos.Quote> quote(
            @AuthenticationPrincipal SessionPrincipal actor,
            @Valid @RequestBody CheckoutDtos.Request request) {
        limiter.acquire("checkout-quote-user:" + actor.id(), properties.checkoutLimit());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.quote(actor, request));
    }

    @PostMapping
    public ResponseEntity<CheckoutDtos.Summary> checkout(
            @AuthenticationPrincipal SessionPrincipal actor,
            @RequestHeader(value = "Idempotency-Key", required = false) List<String> keys,
            @Valid @RequestBody CheckoutDtos.Request request) {
        if (keys == null || keys.size() != 1)
            throw new CheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IDEMPOTENCY_KEY",
                    "Exactly one Idempotency-Key is required");
        try {
            limiter.acquire("checkout-receipt-user:" + actor.id(), properties.checkoutReceiptLimit());
            String key = keys.getFirst();
            var receipt = service.committedReceipt(actor, key, request);
            if (receipt.isPresent()) {
                metrics.replay();
                return result(receipt.get());
            }
            limiter.acquire("checkout-user:" + actor.id(), properties.checkoutLimit());
            var created = service.checkout(actor, key, request);
            metrics.success();
            return result(created);
        } catch (CheckoutException error) {
            if (error.status() == HttpStatus.CONFLICT) metrics.conflict();
            throw error;
        }
    }

    private ResponseEntity<CheckoutDtos.Summary> result(CheckoutDtos.Summary result) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(result);
    }
}
