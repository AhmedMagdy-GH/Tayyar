package com.tayyar.auth.mfa;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@Profile({"production", "admin-mfa"})
final class AdministratorMfaSettings {
    private final URI origin;
    private final UUID platformOwner;
    private final Set<UUID> securityApprovers;

    AdministratorMfaSettings(Environment environment,
            @Value("${tayyar.admin-mfa.origin}") URI origin,
            @Value("${tayyar.admin-mfa.platform-owner:}") String platformOwner,
            @Value("${tayyar.admin-mfa.security-approvers:}") String securityApprovers) {
        this.origin = checkOrigin(origin, environment.matchesProfiles("production"));
        this.platformOwner = platformOwner.isBlank() ? null : UUID.fromString(platformOwner);
        this.securityApprovers = Arrays.stream(securityApprovers.split(","))
                .map(String::strip).filter(value -> !value.isEmpty()).map(UUID::fromString)
                .collect(Collectors.toUnmodifiableSet());
        if (this.platformOwner != null && this.securityApprovers.contains(this.platformOwner))
            throw new IllegalArgumentException("Recovery requires separate platform owner and security approver identities");
    }

    URI origin() { return origin; }

    String responsibility(UUID actor) {
        if (actor.equals(platformOwner)) return "OWNER";
        return securityApprovers.contains(actor) ? "SECURITY" : null;
    }

    private static URI checkOrigin(URI origin, boolean production) {
        if (origin.getHost() == null || origin.getUserInfo() != null || origin.getQuery() != null || origin.getFragment() != null
                || !(origin.getPath().isEmpty() || origin.getPath().equals("/"))
                || (!"https".equals(origin.getScheme()) && (production || !"http".equals(origin.getScheme())
                        || !"localhost".equals(origin.getHost()))))
            throw new IllegalArgumentException("Administrator passkeys require the exact HTTPS application origin");
        return URI.create(origin.getScheme() + "://" + origin.getAuthority());
    }
}
