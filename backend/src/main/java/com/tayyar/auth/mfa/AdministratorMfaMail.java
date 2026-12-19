package com.tayyar.auth.mfa;

import com.tayyar.email.TransactionalEmailDelivery;
import com.tayyar.user.UserRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.UUID;

@Component
@Profile({"production", "admin-mfa"})
final class AdministratorMfaMail {
    record Outbound(UUID account, String email, String subject, String text) {}

    private final UserRepository users;
    private final TransactionalEmailDelivery delivery;
    private final AdministratorMfaStore store;
    private final Clock clock;

    AdministratorMfaMail(UserRepository users, TransactionalEmailDelivery delivery, AdministratorMfaStore store, Clock clock) {
        this.users = users;
        this.delivery = delivery;
        this.store = store;
        this.clock = clock;
    }

    void notifyAdministrator(UUID account, String event, String message) {
        var user = users.findWithRolesById(account).orElse(null);
        if (user != null && user.getEmailVerifiedAt() != null)
            send(new Outbound(account, user.getEmail(), "Tayyar administrator security event", message), event + "_NOTICE");
    }

    void send(Outbound outbound, String event) {
        var outcome = delivery.send(UUID.randomUUID(), outbound.email(), outbound.subject(), outbound.text());
        store.audit(outbound.account(), null, event + "_" + outcome.name(), clock.instant());
    }
}
