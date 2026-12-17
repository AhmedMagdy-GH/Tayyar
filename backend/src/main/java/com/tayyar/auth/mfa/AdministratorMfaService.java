package com.tayyar.auth.mfa;

import com.tayyar.auth.AdministratorMfaAuthorization;
import com.tayyar.auth.AuthRateLimiter;
import com.tayyar.auth.IdentityException;
import org.springframework.http.HttpStatus;
import com.tayyar.auth.IdentityAuthenticationManager;
import com.tayyar.auth.SessionPrincipal;
import com.tayyar.email.TransactionalEmailDelivery;
import com.tayyar.user.AccountStatus;
import com.tayyar.user.Role;
import com.tayyar.user.User;
import com.tayyar.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Profile({"production", "admin-mfa"})
class AdministratorMfaService {
    private static final int REQUIRED_KEYS = 2;
    private static final Duration MAILBOX_LIFETIME = Duration.ofMinutes(10);
    private static final Duration RECOVERY_LIFETIME = Duration.ofMinutes(30);
    private static final SecureRandom RANDOM = new SecureRandom();

    record Status(boolean staged, boolean enrolled, int keyCount, boolean fresh, boolean recoveryApprover,
                  boolean emailVerificationPending, boolean enrollmentReady, int enrollmentKeyCount) {}
    record Completed(SessionPrincipal account, List<String> recoveryCodes) {}
    record Outbound(UUID account, String email, String subject, String text) {}

    private final AdministratorMfaStore store;
    private final AdministratorPasskeys keys;
    private final UserRepository users;
    private final IdentityAuthenticationManager passwords;
    private final TransactionTemplate tx;
    private final TransactionalEmailDelivery email;
    private final AuthRateLimiter limits;
    private final Clock clock;
    private final UUID platformOwner;
    private final Set<UUID> securityApprovers;
    private final URI origin;
    private final AdministratorMfaAuthorization authorization;

    AdministratorMfaService(JdbcTemplate jdbc, TransactionTemplate tx, UserRepository users,
            IdentityAuthenticationManager passwords, TransactionalEmailDelivery email, AuthRateLimiter limits,
            Clock clock, AdministratorMfaAuthorization authorization, org.springframework.core.env.Environment environment,
            @Value("${tayyar.admin-mfa.origin}") URI origin,
            @Value("${tayyar.admin-mfa.platform-owner:}") String platformOwner,
            @Value("${tayyar.admin-mfa.security-approvers:}") String securityApprovers) {
        this.store = new AdministratorMfaStore(jdbc);
        this.users = users;
        this.passwords = passwords;
        this.tx = tx;
        this.email = email;
        this.limits = limits;
        this.clock = clock;
        this.authorization = authorization;
        this.origin = checkOrigin(origin, environment.matchesProfiles("production"));
        this.keys = new AdministratorPasskeys(jdbc, tx, clock, this.origin);
        this.platformOwner = platformOwner.isBlank() ? null : UUID.fromString(platformOwner);
        this.securityApprovers = java.util.Arrays.stream(securityApprovers.split(","))
                .map(String::strip).filter(value -> !value.isEmpty()).map(UUID::fromString).collect(Collectors.toUnmodifiableSet());
        if (this.platformOwner != null && this.securityApprovers.contains(this.platformOwner))
            throw new IllegalArgumentException("Recovery requires separate platform owner and security approver identities");
    }

    Status status(SessionPrincipal actor, String session) {
        requirePasswordProof(actor);
        return tx.execute(operation -> {
            var user = current(actor);
            var grant = store.activeGrant(actor.id(), hash(session), clock.instant());
            boolean verified = grant != null && mailboxVerified(grant, user);
            int enrollmentCount = grant == null ? 0 : store.enrolledKeys(grant).size();
            return new Status(actor.administratorMfaPending(), store.enabled(actor.id()), activeKeys(actor.id()).size(),
                    authorization.fresh(actor), actor.roles().contains(Role.ADMIN) && responsibility(actor.id()) != null,
                    grant != null && !verified, verified, enrollmentCount);
        });
    }

    void sendEnrollmentCode(SessionPrincipal actor, String session, String authorization) {
        requirePending(actor);
        limit(actor, "enrollment-mail", 5);
        var outgoing = tx.execute(operation -> {
            User account = lockCurrent(actor);
            var grant = requireGrant(actor, authorization);
            var now = clock.instant();
            if (grant.boundSessionHash() != null && !grant.boundSessionHash().equals(hash(session))) throw denied();
            if ("BOOTSTRAP".equals(grant.purpose()) && store.enabled(actor.id())) throw denied();
            for (String abandoned : store.closedEnrollmentKeyIds(actor.id(), now)) keys.revoke(actor.id(), abandoned);
            String proof = secret(24);
            store.bindGrant(grant, hash(session), account.getEmail(), hash(proof), now.plus(MAILBOX_LIFETIME));
            store.audit(actor.id(), actor.id(), "ENROLLMENT_MAIL_REQUESTED", now);
            return new Outbound(actor.id(), account.getEmail(), "Confirm your Tayyar administrator email",
                    "Enter this verification code in the administrator enrollment screen within 10 minutes.\n\n" + proof);
        });
        send(outgoing, "ENROLLMENT_MAIL");
    }

    void verifyEnrollmentEmail(SessionPrincipal actor, String session, String proof) {
        requirePending(actor);
        limit(actor, "enrollment-mail-proof", 10);
        tx.executeWithoutResult(operation -> {
            var user = lockCurrent(actor);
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
        requirePasswordProof(actor);
        limit(actor, "registration", 12);
        return tx.execute(operation -> {
            User account = lockCurrent(actor);
            requireRegistrationAccess(actor, account, session);
            if (keys.list(actor.id()).size() >= 10) throw denied();
            return keys.begin(actor, session, auth, AdministratorPasskeys.Purpose.REGISTER, Set.of());
        });
    }

    AdministratorPasskeys.Key register(SessionPrincipal actor, String session, UUID challenge, JsonNode credential, String label) {
        requirePasswordProof(actor);
        limit(actor, "registration-response", 12);
        var options = keys.consume(actor, session, challenge, AdministratorPasskeys.Purpose.REGISTER);
        AdministratorPasskeys.Key result = tx.execute(operation -> {
            var account = lockCurrent(actor);
            requireRegistrationAccess(actor, account, session);
            if (keys.list(actor.id()).size() >= 10) throw denied();
            var registered = keys.register(actor, options, credential, label);
            var grant = store.activeGrant(actor.id(), hash(session), clock.instant());
            if (grant != null) store.enrolledKey(grant, registered.credentialId());
            store.audit(actor.id(), actor.id(), "AUTHENTICATOR_REGISTERED", clock.instant());
            return keys.list(actor.id()).stream().filter(key -> key.credentialId().equals(registered.credentialId()))
                    .findFirst().orElseThrow();
        });
        notifyAdministrator(actor.id(), "AUTHENTICATOR_REGISTERED", "An authenticator was registered for your Tayyar administrator account.");
        return result;
    }

    AdministratorPasskeys.Challenge signInOptions(SessionPrincipal actor, String session, Authentication auth) {
        requirePending(actor);
        limit(actor, "sign-in-options", 12);
        return tx.execute(operation -> {
            var account = lockCurrent(actor);
            var access = requireSignInAccess(actor, account, session);
            return keys.begin(actor, session, auth, AdministratorPasskeys.Purpose.SIGN_IN, Set.copyOf(access.keyIds()));
        });
    }

    Completed signIn(SessionPrincipal actor, String session, UUID challenge, JsonNode credential) {
        requirePending(actor);
        limit(actor, "sign-in-response", 12);
        String options = keys.consume(actor, session, challenge, AdministratorPasskeys.Purpose.SIGN_IN);
        var result = tx.execute(operation -> {
            var user = lockCurrent(actor);
            var access = requireSignInAccess(actor, user, session);
            var grant = access.grant();
            var verified = keys.verify(actor, options, credential);
            var now = clock.instant();
            if (!access.keyIds().contains(verified.credentialId())) throw denied();
            if (grant == null) {
                store.audit(actor.id(), actor.id(), "MFA_SIGN_IN", now);
                return new Completed(promote(actor, user.getAuthVersion(), verified.credentialId(),
                        actor.administratorProof().passwordAt(), now), List.of());
            }
            var permitted = access.keyIds();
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
            notifyAdministrator(actor.id(), "MFA_ENROLLMENT_COMPLETE", "Your Tayyar administrator MFA enrollment was completed.");
        return result;
    }

    AdministratorPasskeys.Challenge freshOptions(SessionPrincipal actor, String session, Authentication auth, String password) {
        if (!actor.roles().contains(Role.ADMIN)) throw denied();
        limit(actor, "fresh-password", 8);
        User user = current(actor);
        var proof = passwords.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(user.getEmail(), password));
        if (!(proof.getPrincipal() instanceof SessionPrincipal verified) || !verified.id().equals(actor.id())) throw denied();
        return keys.begin(actor, session, auth, AdministratorPasskeys.Purpose.FRESH, Set.copyOf(activeKeys(actor.id())));
    }

    SessionPrincipal freshFinish(SessionPrincipal actor, String session, UUID challenge, JsonNode credential) {
        if (!actor.roles().contains(Role.ADMIN)) throw denied();
        limit(actor, "fresh-response", 10);
        String options = keys.consume(actor, session, challenge, AdministratorPasskeys.Purpose.FRESH);
        return tx.execute(operation -> {
            var user = lockCurrent(actor);
            var key = keys.verify(actor, options, credential);
            if (!activeKeys(actor.id()).contains(key.credentialId())) throw denied();
            Instant now = clock.instant();
            store.audit(actor.id(), actor.id(), "MFA_FRESH", now);
            return promote(actor, user.getAuthVersion(), key.credentialId(), now, now);
        });
    }

    List<AdministratorPasskeys.Key> listKeys(SessionPrincipal actor) {
        requireFresh(actor);
        var live = Set.copyOf(activeKeys(actor.id()));
        return keys.list(actor.id()).stream().filter(key -> live.contains(key.credentialId())).toList();
    }

    SessionPrincipal revokeKey(SessionPrincipal actor, String key) {
        requireFresh(actor);
        var result = tx.execute(operation -> {
            var user = lockCurrent(actor);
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
        notifyAdministrator(actor.id(), "AUTHENTICATOR_REVOKED", "An authenticator was revoked from your Tayyar administrator account.");
        return result;
    }

    UUID requestRecovery(SessionPrincipal actor, String recoveryCode) {
        requirePending(actor);
        limit(actor, "recovery-request", 3);
        var request = tx.execute(operation -> {
            lockCurrent(actor);
            if (!store.enabled(actor.id())) throw denied();
            Instant now = clock.instant();
            boolean codeUsed = recoveryCode != null && store.useRecoveryCode(actor.id(), hash(recoveryCode.strip()), now);
            if (recoveryCode != null && !codeUsed) throw denied();
            var id = store.requestRecovery(actor.id(), codeUsed, now, now.plus(RECOVERY_LIFETIME));
            store.audit(actor.id(), actor.id(), codeUsed ? "RECOVERY_CODE_USED" : "RECOVERY_REQUESTED", now);
            return id;
        });
        notifyAdministrator(actor.id(), "RECOVERY_REQUESTED", "Recovery was requested for your Tayyar administrator account.");
        return request;
    }

    List<AdministratorMfaStore.PendingRecovery> pendingRecoveries(SessionPrincipal actor) {
        requireFresh(actor);
        if (responsibility(actor.id()) == null) throw denied();
        return store.pendingRecoveries(clock.instant());
    }

    void approveRecovery(SessionPrincipal actor, UUID id, String reason) {
        requireFresh(actor);
        String responsibility = responsibility(actor.id());
        if (responsibility == null) throw denied();
        limit(actor, "recovery-approval", 8);
        var outgoing = tx.execute(operation -> {
            var recovery = store.lockRecovery(id);
            var now = clock.instant();
            if (recovery == null || recovery.issuedAt() != null || !recovery.expiresAt().isAfter(now)
                    || recovery.accountId().equals(actor.id())) throw denied();
            current(actor);
            var target = users.findWithRolesById(recovery.accountId()).orElseThrow(AdministratorMfaService::denied);
            if (target.getStatus() != AccountStatus.ACTIVE || !target.getRoles().contains(Role.ADMIN)) throw denied();
            if (store.approve(id, actor.id(), responsibility, reason.strip(), now) != 1) throw denied();
            store.audit(target.getId(), actor.id(), "RECOVERY_APPROVED_" + responsibility, now);
            var approvals = store.activeApprovals(id);
            if (approvals.size() != 2 || approvals.stream().anyMatch(approval ->
                    !approval.responsibility().equals(responsibility(approval.actor())))) return null;
            String authorization = secret(32);
            store.issueRecovery(recovery, hash(authorization), now, now.plus(RECOVERY_LIFETIME));
            store.audit(target.getId(), actor.id(), "RECOVERY_AUTHORIZED", now);
            URI link = origin.resolve("/admin-auth#grant=" + authorization);
            return new Outbound(target.getId(), target.getEmail(), "Tayyar administrator recovery approved",
                    "Sign in on this device and enrol two new authenticators. This authorization expires in 30 minutes.\n\n" + link);
        });
        if (outgoing != null) send(outgoing, "RECOVERY_AUTHORIZATION_MAIL");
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
            requireFresh(actor);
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

    private User lockCurrent(SessionPrincipal actor) {
        store.lockAccount(actor.id());
        return current(actor);
    }

    private User current(SessionPrincipal actor) {
        var user = users.findWithRolesById(actor.id()).orElseThrow(AdministratorMfaService::denied);
        if (user.getStatus() != AccountStatus.ACTIVE || user.getAuthVersion() != actor.authVersion()
                || !user.getRoles().contains(Role.ADMIN)) throw denied();
        return user;
    }

    private void notifyAdministrator(UUID account, String event, String message) {
        var user = users.findWithRolesById(account).orElse(null);
        if (user != null && user.getEmailVerifiedAt() != null)
            send(new Outbound(account, user.getEmail(), "Tayyar administrator security event", message), event + "_NOTICE");
    }

    private void send(Outbound outbound, String event) {
        var outcome = email.send(UUID.randomUUID(), outbound.email(), outbound.subject(), outbound.text());
        store.audit(outbound.account(), null, event + "_" + outcome.name(), clock.instant());
    }

    private List<String> createRecoveryCodes(UUID who, Instant now) {
        var codes = new ArrayList<String>(10);
        for (int index = 0; index < 10; index++) codes.add(secret(18));
        store.resetRecoveryCodes(who, codes.stream().map(AdministratorMfaService::hash).toList(), now);
        return List.copyOf(codes);
    }

    private String responsibility(UUID actor) {
        if (actor.equals(platformOwner)) return "OWNER";
        return securityApprovers.contains(actor) ? "SECURITY" : null;
    }

    private void requirePasswordProof(SessionPrincipal actor) {
        if (actor.administratorProof() == null) throw denied();
    }

    private void requirePending(SessionPrincipal actor) {
        if (!actor.administratorMfaPending()) throw denied();
    }

    private void requireFresh(SessionPrincipal actor) {
        if (!authorization.fresh(actor))
            throw new IdentityException(HttpStatus.FORBIDDEN, "ADMIN_MFA_FRESH_REQUIRED",
                    "Confirm your password and an administrator passkey.");
    }

    private void limit(SessionPrincipal actor, String operation, int attempts) {
        limits.acquire("admin-mfa:" + operation + ":" + actor.id(), attempts);
    }

    private static SessionPrincipal promote(SessionPrincipal actor, long version, String id, Instant password, Instant mfa) {
        var roles = EnumSet.noneOf(Role.class);
        roles.addAll(actor.roles());
        roles.add(Role.ADMIN);
        return new SessionPrincipal(actor.id(), roles, version, actor.authenticatedAt(),
                new SessionPrincipal.AdministratorProof(password, mfa, id));
    }

    private static URI checkOrigin(URI origin, boolean production) {
        if (origin.getHost() == null || origin.getUserInfo() != null || origin.getQuery() != null || origin.getFragment() != null
                || !(origin.getPath().isEmpty() || origin.getPath().equals("/"))
                || (!"https".equals(origin.getScheme()) && (production || !"http".equals(origin.getScheme())
                        || !"localhost".equals(origin.getHost()))))
            throw new IllegalArgumentException("Administrator passkeys require the exact HTTPS application origin");
        return URI.create(origin.getScheme() + "://" + origin.getAuthority());
    }

    private static boolean constantTime(String saved, String computed) {
        return java.security.MessageDigest.isEqual(saved.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                computed.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    private static String secret(int bytes) {
        byte[] data = new byte[bytes];
        RANDOM.nextBytes(data);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    private static String hash(String value) { return AdministratorPasskeys.digest(value); }

    private static IdentityException denied() { return new IdentityException(HttpStatus.FORBIDDEN, "ADMIN_MFA_REJECTED", "Administrator authentication step was rejected"); }
}
