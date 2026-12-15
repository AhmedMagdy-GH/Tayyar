package com.tayyar.checkout;

import com.tayyar.order.MoneyRules;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

final class CheckoutQuoteTerms {
    private CheckoutQuoteTerms() {}

    static CheckoutDtos.Quote quote(
            UUID customer, CheckoutDtos.Request input, long addressVersion, String promotionCode,
            BigDecimal subtotal, BigDecimal delivery, BigDecimal discount) {
        String terms = String.join("|", "v1", customer.toString(), input.cartId().toString(),
                input.cartVersion().toString(), input.savedAddressId().toString(),
                Long.toString(addressVersion), input.paymentMethod().name(),
                promotionCode == null ? "" : promotionCode, MoneyRules.CURRENCY,
                subtotal.toPlainString(), delivery.toPlainString(), discount.toPlainString());
        return new CheckoutDtos.Quote(version(terms), subtotal, delivery, discount,
                MoneyRules.orderTotal(subtotal, delivery, discount), MoneyRules.CURRENCY);
    }

    private static String version(String terms) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(terms.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", exception);
        }
    }
}
