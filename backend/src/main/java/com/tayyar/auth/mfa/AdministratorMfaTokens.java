package com.tayyar.auth.mfa;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

final class AdministratorMfaTokens {
    private static final SecureRandom RANDOM = new SecureRandom();

    private AdministratorMfaTokens() {}

    static boolean constantTime(String saved, String computed) {
        return MessageDigest.isEqual(saved.getBytes(StandardCharsets.US_ASCII), computed.getBytes(StandardCharsets.US_ASCII));
    }

    static String secret(int bytes) {
        byte[] data = new byte[bytes];
        RANDOM.nextBytes(data);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    static String hash(String value) { return AdministratorPasskeys.digest(value); }
}
