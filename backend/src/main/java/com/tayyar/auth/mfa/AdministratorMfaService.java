package com.tayyar.auth.mfa;

import com.tayyar.auth.IdentityAuthenticationManager;
import com.tayyar.auth.SessionPrincipal;
import com.tayyar.user.Role;
import com.tayyar.user.User;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.tayyar.auth.mfa.AdministratorMfaAccess.denied;
import static com.tayyar.auth.mfa.AdministratorMfaTokens.constantTime;
import static com.tayyar.auth.mfa.AdministratorMfaTokens.hash;
import static com.tayyar.auth.mfa.AdministratorMfaTokens.secret;

@Service
@Profile({"production", "admin-mfa"})
class AdministratorMfaService {
    private static final int REQUIRED_KEYS = 2;
    private static final Duration MAILBOX_LIFETIME = Duration.ofMinutes(10);

    record Status(boolean staged, boolean enrolled, int keyCount, boolean fresh, boolean recoveryApprover,
                  boolean emailVerificationPending, boolean enrollmentReady, int enrollmentKeyCount) {}
    record Completed(SessionPrincipal account, List<String> recoveryCodes) {}

    private final AdministratorMfaStore store;
    private final AdministratorPasskeys keys;
    private final IdentityAuthenticationManager passwords;
    private final TransactionTemplate tx;
    private final AdministratorMfaAccess access;
    private final AdministratorMfaSettings settings;
    private final AdministratorMfaMail mail;
    private final Clock clock;

    AdministratorMfaService(JdbcTemplate jdbc, TransactionTemplate tx, IdentityAuthenticationManager passwords,
            Clock clock, AdministratorMfaStore store, AdministratorMfaAccess access,
            AdministratorMfaSettings settings, AdministratorMfaMail mail) {
        this.store = store;
        this.passwords = passwords;
        this.tx = tx;
        this.clock = clock;
        this.access = access;
        this.settings = settings;
        this.mail = mail;
        this.keys = new AdministratorPasskeys(jdbc, tx, clock, settings.origin());
    }

    Status status(SessionPrincipal actor, String session) {
        access.requirePasswordProof(actor);
        return tx.execute(operation -> {
            var user = access.current(actor);
            var grant = store.activeGrant(actor.id(), hash(session), clock.instant());
            boolean verified = grant != null && mailboxVerified(grant, user);
            int enrollmentCount = grant == null ? 0 : store.enrolledKeys(grant).size();
            return new Status(actor.administratorMfaPending(), store.enabled(actor.id()), activeKeys(actor.id()).size(),
                    access.fresh(actor), actor.roles().contains(Role.ADMIN) && settings.responsibility(actor.id()) != null,
                    grant != null && !verified, verified, enrollmentCount);
        });
    }

    void sendEnrollmentCode(SessionPrincipal actor, String session, String authorization) {
        access.requirePending(actor);
        access.limit(actor, "enrollment-mail", 5);
        var outgoing = tx.execute(operation -> {
            User account = access.lockCurrent(actor);
            var grant = requireGrant(actor, authorization);
            var now = clock.instant();
            if (grant.boundSessionHash() != null && !grant.boundSessionHash().equals(hash(session))) throw denied();
            if ("BOOTSTRAP".equals(grant.purpose()) && store.enabled(actor.id())) throw denied();
            for (String abandoned : store.closedEnrollmentKeyIds(actor.id(), now)) keys.revoke(actor.id(), abandoned);
            String proof = secret(24);
            store.bindGrant(grant, hash(session), account.getEmail(), hash(proof), now.plus(MAILBOX_LIFETIME));
            store.audit(actor.id(), actor.id(), "ENROLLMENT_MAIL_REQUESTED", now);
            return new AdministratorMfaMail.Outbound(actor.id(), account.getEmail(), "Confirm your Tayyar administrator email",
                    "Enter this verification code in the administrator enrollment screen within 10 minutes.\n\n" + proof);
        });
        mail.send(outgoing, "ENROLLMENT_MAIL");
    }

    void verifyEnrollmentEmail(SessionPrincipal actor, String session, String proof) {
        access.requirePending(actor);
        access.limit(actor, "enrollment-mail-proof", 10);
        tx.executeWithoutResult(operation -> {
            var user = access.lockCurrent(actor);
            var now = clock.instant();
            var grant = store.activeGrant(actor.id(), hash(session), now);
            if (grant == null || !user.getEmail().equals(grant.email()) || grant.emailCodeHash() == null
                    || grant.codeExpires() == null || !grant.codeExpires().isAfter(now)
                    || !constantTime(grant.emailCodeHash(), hash(proof))) throw denied();
            store.verifyMailbox(grant, now);
            store.audit(actor.id(), actor.id(), "ENROLLMENT_MAIL_VERIFIED", now);
        });
    }

    AdministratorPasskeys.Challenge registrationOptions(SessionPrincipal actor, String session, Authentication auth) {
        access.requirePasswordProof(actor);
        access.limit(actor, "registration", 12);
        return tx.execute(operation -> {
            User account = access.lockCurrent(actor);
            requireRegistrationAccess(actor, account, session);
            if (keys.list(actor.id()).size() >= 10) throw denied();
            return keys.begin(actor, session, auth, AdministratorPasskeys.Purpose.REGISTER, Set.of());
        });
    }

    AdministratorPasskeys.Key register(SessionPrincipal actor, String session, UUID challenge, JsonNode credential, String label) {
        access.requirePasswordProof(actor);
        access.limit(actor, "registration-response", 12);
        var options = keys.consume(actor, session, challenge, AdministratorPasskeys.Purpose.REGISTER);
        AdministratorPasskeys.Key result = tx.execute(operation -> {
            var account = access.lockCurrent(actor);
            requireRegistrationAccess(actor, account, session);
            if (keys.list(actor.id()).size() >= 10) throw denied();
            var registered = keys.register(actor, options, credential, label);
            var grant = store.activeGrant(actor.id(), hash(session), clock.instant());
            if (grant != null) store.enrolledKey(grant, registered.credentialId());
            store.audit(actor.id(), actor.id(), "AUTHENTICATOR_REGISTERED", clock.instant());
            return keys.list(actor.id()).stream().filter(key -> key.credentialId().equals(registered.credentialId()))
                    .findFirst().orElseThrow();
        });
        mail.notifyAdministrator(actor.id(), "AUTHENTICATOR_REGISTERED", "An authenticator was registered for your Tayyar administrator account.");
        return result;
    }

    AdministratorPasskeys.Challenge signInOptions(SessionPrincipal actor, String session, Authentication auth) {
        access.requirePending(actor);
        access.limit(actor, "sign-in-options", 12);
        return tx.execute(operation -> {
            var account = access.lockCurrent(actor);
            var signInAccess = requireSignInAccess(actor, account, session);
            return keys.begin(actor, session, auth, AdministratorPasskeys.Purpose.SIGN_IN, Set.copyOf(signInAccess.keyIds()));
        });
    }

    Completed signIn(SessionPrincipal actor, String session, UUID challenge, JsonNode credential) {
        access.requirePending(actor);
        access.limit(actor, "sign-in-response", 12);
        String options = keys.consume(actor, session, challenge, AdministratorPasskeys.Purpose.SIGN_IN);
        var result = tx.execute(operation -> {
            var user = access.lockCurrent(actor);
            var signInAccess = requireSignInAccess(actor, user, session);
            var grant = signInAccess.grant();
            var verified = keys.verify(actor, options, credential);
            var now = clock.instant();
            if (!signInAccess.keyIds().contains(verified.credentialId())) throw denied();
            if (grant == null) {
                store.audit(actor.id(), actor.id(), "MFA_SIGN_IN", now);
                return new Completed(promote(actor, user.getAuthVersion(), verified.credentialId(),
                        actor.administratorProof().passwordAt(), now), List.of());
            }
            var permitted = signInAccess.keyIds();
            for (var record : keys.list(actor.id())) {
                if (!permitted.contains(record.credentialId())) keys.revoke(actor.id(), record.credentialId());
            }
            store.complete(grant, now);
            var codes = createRecoveryCodes(actor.id(), now);
            store.invalidateSessions(actor.id());
            store.audit(actor.id(), actor.id(), "RECOVERY".equals(grant.purpose()) ? "MFA_RECOVERED" : "MFA_ENROLLED", now);
            return new Completed(promote(actor, user.getAuthVersion() + 1, verified.credentialId(),
                    actor.administratorProof().passwordAt(), now), codes);
        });
        if (!result.recoveryCodes().isEmpty())
            mail.notifyAdministrator(actor.id(), "MFA_ENROLLMENT_COMPLETE", "Your Tayyar administrator MFA enrollment was completed.");
        return result;
    }

    AdministratorPasskeys.Challenge freshOptions(SessionPrincipal actor, String session, Authentication auth, String password) {
        if (!actor.roles().contains(Role.ADMIN)) throw denied();
        access.limit(actor, "fresh-password", 8);
        User user = access.current(actor);
        var proof = passwords.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(user.getEmail(), password));
        if (!(proof.getPrincipal() instanceof SessionPrincipal verified) || !verified.id().equals(actor.id())) throw denied();
        return keys.begin(actor, session, auth, AdministratorPasskeys.Purpose.FRESH, Set.copyOf(activeKeys(actor.id())));
    }

    SessionPrincipal freshFinish(SessionPrincipal actor, String session, UUID challenge, JsonNode credential) {
        if (!actor.roles().contains(Role.ADMIN)) throw denied();
        access.limit(actor, "fresh-response", 10);
        String options = keys.consume(actor, session, challenge, AdministratorPasskeys.Purpose.FRESH);
        return tx.execute(operation -> {
            var user = access.lockCurrent(actor);
            var key = keys.verify(actor, options, credential);
            if (!activeKeys(actor.id()).contains(key.credentialId())) throw denied();
            Instant now = clock.instant();
            store.audit(actor.id(), actor.id(), "MFA_FRESH", now);
            return promote(actor, user.getAuthVersion(), key.credentialId(), now, now);
        });
    }

    List<AdministratorPasskeys.Key> listKeys(SessionPrincipal actor) {
        access.requireFresh(actor);
        var live = Set.copyOf(activeKeys(actor.id()));
        return keys.list(actor.id()).stream().filter(key -> live.contains(key.credentialId())).toList();
    }

    SessionPrincipal revokeKey(SessionPrincipal actor, String key) {
        access.requireFresh(actor);
        var result = tx.execute(operation -> {
            var user = access.lockCurrent(actor);
            var active = activeKeys(actor.id());
            if (key.equals(actor.administratorProof().credentialId()) || active.size() <= REQUIRED_KEYS || !active.contains(key))
                throw denied();
            keys.revoke(actor.id(), key);
            var now = clock.instant();
            store.invalidateSessions(actor.id());
            store.audit(actor.id(), actor.id(), "AUTHENTICATOR_REVOKED", now);
            return promote(actor, user.getAuthVersion() + 1, actor.administratorProof().credentialId(),
                    actor.administratorProof().passwordAt(), actor.administratorProof().verifiedAt());
        });
        mail.notifyAdministrator(actor.id(), "AUTHENTICATOR_REVOKED", "An authenticator was revoked from your Tayyar administrator account.");
        return result;
    }

    @Scheduled(initialDelayString = "PT5M", fixedDelayString = "PT5M")
    public void removeExpiredChallenges() {
        store.expireChallenges(clock.instant());
    }

    private record SignInAccess(AdministratorMfaStore.Grant grant, List<String> keyIds) {}

    private SignInAccess requireSignInAccess(SessionPrincipal actor, User user, String session) {
        var grant = store.activeGrant(actor.id(), hash(session), clock.instant());
        if (grant == null) {
            var active = activeKeys(actor.id());
            if (!store.enabled(actor.id()) || active.size() < REQUIRED_KEYS) throw denied();
            return new SignInAccess(null, active);
        }
        if (!mailboxVerified(grant, user)) throw denied();
        var enrolled = Set.copyOf(store.enrolledKeys(grant));
        var available = keys.list(actor.id()).stream().map(AdministratorPasskeys.Key::credentialId)
                .filter(enrolled::contains).toList();
        if (available.size() < REQUIRED_KEYS) throw denied();
        return new SignInAccess(grant, available);
    }

    private List<String> activeKeys(UUID account) {
        var inactive = Set.copyOf(store.pendingKeyIds(account));
        return keys.list(account).stream().map(AdministratorPasskeys.Key::credentialId)
                .filter(id -> !inactive.contains(id)).toList();
    }

    private void requireRegistrationAccess(SessionPrincipal actor, User user, String session) {
        if (actor.roles().contains(Role.ADMIN)) {
            access.requireFresh(actor);
            if (user.getEmailVerifiedAt() == null) throw denied();
            return;
        }
        var grant = store.activeGrant(actor.id(), hash(session), clock.instant());
        if (grant == null || !mailboxVerified(grant, user)) throw denied();
    }

    private boolean mailboxVerified(AdministratorMfaStore.Grant grant, User current) {
        return grant.emailVerified() != null && current.getEmailVerifiedAt() != null
                && current.getEmail().equals(grant.email());
    }

    private AdministratorMfaStore.Grant requireGrant(SessionPrincipal actor, String authorization) {
        var grant = store.lockGrant(hash(authorization), actor.id(), clock.instant());
        if (grant == null) throw denied();
        return grant;
    }

    private List<String> createRecoveryCodes(UUID who, Instant now) {
        var codes = new ArrayList<String>(10);
        for (int index = 0; index < 10; index++) codes.add(secret(18));
        store.resetRecoveryCodes(who, codes.stream().map(AdministratorMfaTokens::hash).toList(), now);
        return List.copyOf(codes);
    }

    private static SessionPrincipal promote(SessionPrincipal actor, long version, String id, Instant password, Instant mfa) {
        var roles = EnumSet.noneOf(Role.class);
        roles.addAll(actor.roles());
        roles.add(Role.ADMIN);
        return new SessionPrincipal(actor.id(), roles, version, actor.authenticatedAt(),
                new SessionPrincipal.AdministratorProof(password, mfa, id));
    }

}
