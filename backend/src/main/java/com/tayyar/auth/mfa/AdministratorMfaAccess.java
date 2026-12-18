package com.tayyar.auth.mfa;

import com.tayyar.auth.AdministratorMfaAuthorization;
import com.tayyar.auth.AuthRateLimiter;
import com.tayyar.auth.IdentityException;
import com.tayyar.auth.SessionPrincipal;
import com.tayyar.user.AccountStatus;
import com.tayyar.user.Role;
import com.tayyar.user.User;
import com.tayyar.user.UserRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@Profile({"production", "admin-mfa"})
final class AdministratorMfaAccess {
    private final AdministratorMfaStore store;
    private final UserRepository users;
    private final AuthRateLimiter limits;
    private final AdministratorMfaAuthorization authorization;

    AdministratorMfaAccess(AdministratorMfaStore store, UserRepository users, AuthRateLimiter limits,
            AdministratorMfaAuthorization authorization) {
        this.store = store;
        this.users = users;
        this.limits = limits;
        this.authorization = authorization;
    }

    User lockCurrent(SessionPrincipal actor) {
        store.lockAccount(actor.id());
        return current(actor);
    }

    User current(SessionPrincipal actor) {
        var user = users.findWithRolesById(actor.id()).orElseThrow(AdministratorMfaAccess::denied);
        if (user.getStatus() != AccountStatus.ACTIVE || user.getAuthVersion() != actor.authVersion()
                || !user.getRoles().contains(Role.ADMIN)) throw denied();
        return user;
    }

    void requirePasswordProof(SessionPrincipal actor) {
        if (actor.administratorProof() == null) throw denied();
    }

    void requirePending(SessionPrincipal actor) {
        if (!actor.administratorMfaPending()) throw denied();
    }

    boolean fresh(SessionPrincipal actor) { return authorization.fresh(actor); }

    void requireFresh(SessionPrincipal actor) {
        if (!fresh(actor))
            throw new IdentityException(HttpStatus.FORBIDDEN, "ADMIN_MFA_FRESH_REQUIRED",
                    "Confirm your password and an administrator passkey.");
    }

    void limit(SessionPrincipal actor, String operation, int attempts) {
        limits.acquire("admin-mfa:" + operation + ":" + actor.id(), attempts);
    }

    static IdentityException denied() {
        return new IdentityException(HttpStatus.FORBIDDEN, "ADMIN_MFA_REJECTED", "Administrator authentication step was rejected");
    }
}
