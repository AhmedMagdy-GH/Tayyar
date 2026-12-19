package com.tayyar.auth.mfa;

import com.tayyar.auth.SessionPrincipal;
import com.tayyar.user.AccountStatus;
import com.tayyar.user.Role;
import com.tayyar.user.UserRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.tayyar.auth.mfa.AdministratorMfaAccess.denied;
import static com.tayyar.auth.mfa.AdministratorMfaTokens.hash;
import static com.tayyar.auth.mfa.AdministratorMfaTokens.secret;

/** Recovery requests and independent approvals are distinct from credential enrollment and session promotion. */
@Service
@Profile({"production", "admin-mfa"})
class AdministratorRecoveryService {
    private static final Duration RECOVERY_LIFETIME = Duration.ofMinutes(30);

    private final AdministratorMfaStore store;
    private final UserRepository users;
    private final TransactionTemplate tx;
    private final AdministratorMfaAccess access;
    private final AdministratorMfaSettings settings;
    private final AdministratorMfaMail mail;
    private final Clock clock;

    AdministratorRecoveryService(AdministratorMfaStore store, UserRepository users, TransactionTemplate tx,
            AdministratorMfaAccess access, AdministratorMfaSettings settings, AdministratorMfaMail mail, Clock clock) {
        this.store = store;
        this.users = users;
        this.tx = tx;
        this.access = access;
        this.settings = settings;
        this.mail = mail;
        this.clock = clock;
    }

    UUID requestRecovery(SessionPrincipal actor, String recoveryCode) {
        access.requirePending(actor);
        access.limit(actor, "recovery-request", 3);
        var request = tx.execute(operation -> {
            access.lockCurrent(actor);
            if (!store.enabled(actor.id())) throw denied();
            Instant now = clock.instant();
            boolean codeUsed = recoveryCode != null && store.useRecoveryCode(actor.id(), hash(recoveryCode.strip()), now);
            if (recoveryCode != null && !codeUsed) throw denied();
            var id = store.requestRecovery(actor.id(), codeUsed, now, now.plus(RECOVERY_LIFETIME));
            store.audit(actor.id(), actor.id(), codeUsed ? "RECOVERY_CODE_USED" : "RECOVERY_REQUESTED", now);
            return id;
        });
        mail.notifyAdministrator(actor.id(), "RECOVERY_REQUESTED", "Recovery was requested for your Tayyar administrator account.");
        return request;
    }

    List<AdministratorMfaStore.PendingRecovery> pendingRecoveries(SessionPrincipal actor) {
        access.requireFresh(actor);
        if (settings.responsibility(actor.id()) == null) throw denied();
        return store.pendingRecoveries(clock.instant());
    }

    void approveRecovery(SessionPrincipal actor, UUID id, String reason) {
        access.requireFresh(actor);
        String responsibility = settings.responsibility(actor.id());
        if (responsibility == null) throw denied();
        access.limit(actor, "recovery-approval", 8);
        var outgoing = tx.execute(operation -> {
            var recovery = store.lockRecovery(id);
            var now = clock.instant();
            if (recovery == null || recovery.issuedAt() != null || !recovery.expiresAt().isAfter(now)
                    || recovery.accountId().equals(actor.id())) throw denied();
            access.current(actor);
            var target = users.findWithRolesById(recovery.accountId()).orElseThrow(AdministratorMfaAccess::denied);
            if (target.getStatus() != AccountStatus.ACTIVE || !target.getRoles().contains(Role.ADMIN)) throw denied();
            if (store.approve(id, actor.id(), responsibility, reason.strip(), now) != 1) throw denied();
            store.audit(target.getId(), actor.id(), "RECOVERY_APPROVED_" + responsibility, now);
            var approvals = store.activeApprovals(id);
            if (approvals.size() != 2 || approvals.stream().anyMatch(approval ->
                    !approval.responsibility().equals(settings.responsibility(approval.actor())))) return null;
            String authorization = secret(32);
            store.issueRecovery(recovery, hash(authorization), now, now.plus(RECOVERY_LIFETIME));
            store.audit(target.getId(), actor.id(), "RECOVERY_AUTHORIZED", now);
            var link = settings.origin().resolve("/admin-auth#grant=" + authorization);
            return new AdministratorMfaMail.Outbound(target.getId(), target.getEmail(), "Tayyar administrator recovery approved",
                    "Sign in on this device and enrol two new authenticators. This authorization expires in 30 minutes.\n\n" + link);
        });
        if (outgoing != null) mail.send(outgoing, "RECOVERY_AUTHORIZATION_MAIL");
    }
}
