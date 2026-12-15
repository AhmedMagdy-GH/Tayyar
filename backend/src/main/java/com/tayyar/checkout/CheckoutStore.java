package com.tayyar.checkout;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

@Repository
public class CheckoutStore {
    private final JdbcTemplate jdbc;

    public CheckoutStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Receipt(
            UUID cart, long version, UUID address, String method, String promotionCode, String quoteVersion,
            CheckoutDtos.Summary summary) {}

    public void requireActiveCustomer(UUID customer) {
        if (!Boolean.TRUE.equals(
                jdbc.queryForObject(
                        "SELECT status='ACTIVE' FROM users WHERE id=?", Boolean.class, customer)))
            throw new CheckoutException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "Account is not active");
    }

    public Optional<Receipt> receipt(UUID customer, String key) {
        return jdbc
                .query(
                        """
SELECT cr.cart_id,cr.cart_version,cr.saved_address_id,cr.payment_method,cr.promotion_code,cr.quote_version,
       o.id,o.merchandise_subtotal,o.delivery_fee,o.discount_total,o.final_total,o.currency,o.created_at
FROM checkout_receipts cr JOIN orders o ON o.id=cr.order_id
WHERE cr.customer_id=? AND cr.idempotency_key=?
""",
                        (r, n) ->
                                new Receipt(
                                        r.getObject("cart_id", UUID.class),
                                        r.getLong("cart_version"),
                                        r.getObject("saved_address_id", UUID.class),
                                        r.getString("payment_method"),
                                        r.getString("promotion_code"),
                                        r.getString("quote_version"),
                                        new CheckoutDtos.Summary(
                                                r.getObject("id", UUID.class),
                                                "PLACED",
                                                "CASH",
                                                "PENDING",
                                                r.getBigDecimal("merchandise_subtotal"),
                                                r.getBigDecimal("delivery_fee"),
                                                r.getBigDecimal("discount_total"),
                                                r.getBigDecimal("final_total"),
                                                r.getString("currency"),
                                                r.getTimestamp("created_at").toInstant())),
                        customer,
                        key)
                .stream()
                .findFirst();
    }

    public void complete(
            UUID customer,
            String key,
            CheckoutDtos.Request request,
            UUID order,
            UUID payment,
            String promotionCode,
            Instant now) {
        jdbc.update(
                """
INSERT INTO checkout_receipts(customer_id,idempotency_key,cart_id,cart_version,saved_address_id,
                              payment_method,promotion_code,quote_version,order_id,payment_id,created_at)
VALUES (?,?,?,?,?,'CASH',?,?,?,?,?)
""",
                customer,
                key,
                request.cartId(),
                request.cartVersion(),
                request.savedAddressId(),
                promotionCode,
                request.quoteVersion(),
                order,
                payment,
                Timestamp.from(now));
    }
}
