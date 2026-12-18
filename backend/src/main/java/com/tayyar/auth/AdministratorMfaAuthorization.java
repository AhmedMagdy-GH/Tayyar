package com.tayyar.auth;

import com.tayyar.user.Role;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;

@Component
public final class AdministratorMfaAuthorization {
    private static final Duration FRESH_LIFETIME = Duration.ofMinutes(10);
    private final boolean enforced;
    private final Clock clock;

    AdministratorMfaAuthorization(Environment environment, Clock clock) {
        this.enforced = environment.matchesProfiles("production", "admin-mfa");
        this.clock = clock;
    }

    public boolean fresh(SessionPrincipal actor) {
        var now = clock.instant();
        var proof = actor.administratorProof();
        return actor.roles().contains(Role.ADMIN) && proof != null && proof.verifiedAt() != null
                && now.isBefore(proof.verifiedAt().plus(FRESH_LIFETIME))
                && now.isBefore(proof.passwordAt().plus(FRESH_LIFETIME));
    }

    public void requireFreshIfAdmin(SessionPrincipal actor) {
        if (enforced && actor.roles().contains(Role.ADMIN) && !fresh(actor))
            throw new IdentityException(HttpStatus.FORBIDDEN, "ADMIN_MFA_FRESH_REQUIRED",
                    "Confirm your password and an administrator passkey before making this change.");
    }
}
