package com.tayyar.restaurant;

import static com.tayyar.restaurant.StaffInvitationDtos.*;
import static com.tayyar.restaurant.StaffInvitationStore.Event.*;

import com.tayyar.auth.AuthRateLimiter;
import com.tayyar.auth.SessionPrincipal;
import com.tayyar.auth.AdministratorMfaAuthorization;
import com.tayyar.email.TransactionalEmailDelivery;
import com.tayyar.restaurant.StaffInvitationStore.Invitation;
import com.tayyar.user.RestaurantStaffRoleService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
class StaffInvitationService {
    private static final Duration LIFETIME = Duration.ofHours(24);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AdministratorMfaAuthorization mfaAuthorization;
    private final RestaurantService restaurants;
    private final StaffInvitationStore store;
    private final RestaurantStaffRoleService roles;
    private final AuthRateLimiter rate;
    private final TransactionalEmailDelivery email;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final URI origin;

    StaffInvitationService(RestaurantService restaurants, StaffInvitationStore store,
            RestaurantStaffRoleService roles, AuthRateLimiter rate, TransactionalEmailDelivery email,
            TransactionTemplate tx, Clock clock, Environment environment, AdministratorMfaAuthorization mfaAuthorization,
            @Value("${tayyar.email.public-origin:http://localhost:5173}") URI origin) {
        this.mfaAuthorization = mfaAuthorization;
        this.restaurants = restaurants;
        this.store = store;
        this.roles = roles;
        this.rate = rate;
        this.email = email;
        this.tx = tx;
        this.clock = clock;
        this.origin = validateOrigin(origin, environment.matchesProfiles("production"));
    }

    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER','ADMIN')")
    RestaurantDtos.Page<View> list(UUID restaurant, SessionPrincipal actor, RestaurantDtos.Window window) {
        restaurants.details(restaurant, actor);
        return tx.execute(status -> store.list(restaurant, window));
    }

    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER','ADMIN')")
    View create(UUID restaurant, SessionPrincipal actor, Create request) {
        mfaAuthorization.requireFreshIfAdmin(actor);
        restaurants.details(restaurant, actor);
        rate.acquire("staff-invitation-create:" + actor.id(), 20);
        rate.acquire("staff-invitation-destination:" + request.email(), 5);
        try {
            var delivery = tx.execute(status -> {
                Instant now = clock.instant();
                var pending = store.lockPending(restaurant, request.email()).orElse(null);
                if (pending != null && pending.view().expiresAt().isAfter(now)) return new Prepared(pending, null);
                if (pending != null) expire(pending, now);
                if (!store.canInvite(restaurant, actor.id())) throw RestaurantException.missing();
                requireValidScope(restaurant, request.branchIds().stream().distinct().toList());
                String token = token();
                UUID id = UUID.randomUUID();
                UUID dispatch = UUID.randomUUID();
                UUID requiredMembership = store.existingStaff(restaurant, request.email()).orElse(null);
                store.create(id, restaurant, actor.id(), request, hash(token), dispatch, now, now.plus(LIFETIME),
                        requiredMembership);
                store.audit(restaurant, id, 1L, actor.id(), null, CREATED, now);
                store.audit(restaurant, id, 1L, actor.id(), null, DELIVERY_ATTEMPT, now);
                return new Prepared(store.lock(restaurant, id).orElseThrow(), token);
            });
            return deliver(delivery);
        } catch (DataIntegrityViolationException failure) {
            throw RestaurantException.conflict();
        }
    }

    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER','ADMIN')")
    View resend(UUID restaurant, UUID id, SessionPrincipal actor) {
        mfaAuthorization.requireFreshIfAdmin(actor);
        restaurants.details(restaurant, actor);
        rate.acquire("staff-invitation-create:" + actor.id(), 20);
        String recipient = tx.execute(status -> requireInvitation(restaurant, id).view().email());
        rate.acquire("staff-invitation-destination:" + recipient, 5);
        try {
            return deliver(tx.execute(status -> {
                var current = requireInvitation(restaurant, id);
                if (current.view().state() != State.PENDING && current.view().state() != State.EXPIRED)
                    throw RestaurantException.conflict();
                if (!store.canInvite(restaurant, actor.id())) throw RestaurantException.missing();
                requireValidScope(restaurant, current.view().branchIds());

                Instant now = clock.instant();
                if (current.view().state() == State.PENDING && !current.view().expiresAt().isAfter(now))
                    expire(current, now);

                String token = token();
                store.rotate(id, actor.id(), hash(token), UUID.randomUUID(), now.plus(LIFETIME));
                var next = requireInvitation(restaurant, id);
                audit(next, actor.id(), null, RESENT, now);
                audit(next, actor.id(), null, DELIVERY_ATTEMPT, now);
                return new Prepared(next, token);
            }));
        } catch (DataIntegrityViolationException failure) {
            throw RestaurantException.conflict();
        }
    }

    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER','ADMIN')")
    View revoke(UUID restaurant, UUID id, SessionPrincipal actor) {
        mfaAuthorization.requireFreshIfAdmin(actor);
        restaurants.details(restaurant, actor);
        return tx.execute(status -> {
            var invitation = requireInvitation(restaurant, id);
            if (invitation.view().state() == State.REVOKED || invitation.view().state() == State.EXPIRED)
                return invitation.view();
            if (invitation.view().state() != State.PENDING) throw RestaurantException.conflict();
            var now = clock.instant();
            if (!invitation.view().expiresAt().isAfter(now)) expire(invitation, now);
            else {
                store.updateState(id, State.REVOKED);
                audit(invitation, actor.id(), null, REVOKED, now);
            }
            return store.read(id);
        });
    }

    @PreAuthorize("isAuthenticated()")
    Accepted accept(SessionPrincipal actor, Accept command) {
        rate.acquire("staff-invitation-accept:" + actor.id(), 15);
        var result = tx.execute(status -> acceptMatchingAccount(actor.id(), hash(command.token())));
        if (result == null)
            throw new RestaurantException(HttpStatus.NOT_FOUND, "INVITATION_UNAVAILABLE",
                    "This invitation is unavailable. Check the link and use the invited email.");
        return result;
    }

    @Scheduled(initialDelayString = "${tayyar.email.invitation-expiry-interval:PT5M}", fixedDelayString = "${tayyar.email.invitation-expiry-interval:PT5M}")
    public void expireInvitations() {
        tx.executeWithoutResult(status -> {
            var now = clock.instant();
            store.lockExpiring(now).forEach(invitation -> expire(invitation, now));
        });
    }

    private Accepted acceptMatchingAccount(UUID actor, String digest) {
        var invitation = store.lockToken(digest).orElse(null);
        if (invitation == null) return null;
        // Lock both account rows in UUID order before writing membership or branch grants.
        var accounts = store.lockAccounts(actor, invitation.invitedBy());
        var account = accounts.stream().filter(active -> active.id().equals(actor)).findFirst().orElse(null);
        var view = invitation.view();
        if (account == null || !account.active() || !view.email().equals(account.email())) return null;
        if (view.state() == State.ACCEPTED)
            return actor.equals(invitation.acceptedBy()) && store.verifiedStaff(view.restaurantId(), actor)
                    ? new Accepted(view.restaurantId()) : null;
        if (view.state() != State.PENDING) return null;

        var now = clock.instant();
        if (!view.expiresAt().isAfter(now)) {
            expire(invitation, now);
            return null;
        }
        if (!store.canInvite(view.restaurantId(), invitation.invitedBy())
                || !store.validScope(view.restaurantId(), view.branchIds())) return null;
        var existing = store.lockMembership(view.restaurantId(), actor);
        if (existing.isPresent() && !existing.get().equals("STAFF")) return null;
        if (invitation.requiredMembershipUser() != null
                && (!actor.equals(invitation.requiredMembershipUser()) || existing.isEmpty())) return null;

        boolean hadStaffAccess = store.hasVerifiedStaffAccess(actor);
        store.activateStaff(view.restaurantId(), actor, account.verificationEpoch(), now);
        if (existing.isEmpty()) {
            for (UUID branch : view.branchIds().stream().sorted().toList()) {
                store.assignBranch(view.restaurantId(), branch, actor, invitation.invitedBy(), now);
            }
        }
        store.verifyEmail(actor, now, !hadStaffAccess);
        roles.grant(actor);
        store.accepted(view.id(), actor, now);
        audit(invitation, actor, actor, ACCEPTED, now);
        audit(invitation, actor, actor, PERMISSION_ACTIVATED, now);
        return new Accepted(view.restaurantId());
    }

    private View deliver(Prepared prepared) {
        var invitation = prepared.invitation();
        if (prepared.token() == null) return invitation.view();
        URI link = origin.resolve("/staff-invitation#token=" + prepared.token());
        var view = invitation.view();
        var result = email.send(invitation.deliveryId(), view.email(), "Tayyar staff invitation",
                "Open this invitation and sign in using this email address. The link expires after 24 hours.\n\n" + link);
        return tx.execute(status -> {
            var state = DeliveryState.valueOf(result.name());
            var event = switch (result) {
                case SENT -> DELIVERY_SENT;
                case FAILED -> DELIVERY_FAILED;
                case SIMULATED -> DELIVERY_SIMULATED;
            };
            store.recordDelivery(view.id(), invitation.generation(), state);
            audit(invitation, invitation.invitedBy(), null, event, clock.instant());
            return store.read(view.id());
        });
    }

    private void expire(Invitation invitation, Instant now) {
        store.updateState(invitation.view().id(), State.EXPIRED);
        audit(invitation, null, null, EXPIRED, now);
    }

    private void audit(Invitation invitation, UUID actor, UUID user, StaffInvitationStore.Event event, Instant now) {
        var view = invitation.view();
        store.audit(view.restaurantId(), view.id(), invitation.generation(), actor, user, event, now);
    }

    private Invitation requireInvitation(UUID restaurant, UUID invitation) {
        return store.lock(restaurant, invitation).orElseThrow(RestaurantException::missing);
    }

    private void requireValidScope(UUID restaurant, List<UUID> branchIds) {
        if (!store.validScope(restaurant, branchIds))
            throw new RestaurantException(HttpStatus.BAD_REQUEST, "INVITATION_BRANCH_SCOPE_INVALID",
                    "Choose branches of this restaurant.");
    }

    private static URI validateOrigin(URI origin, boolean production) {
        var scheme = origin.getScheme();
        if (origin.getHost() == null || (!"https".equals(scheme) && (production || !"http".equals(scheme)))
                || origin.getUserInfo() != null || origin.getQuery() != null || origin.getFragment() != null
                || !(origin.getPath().isEmpty() || origin.getPath().equals("/")))
            throw new IllegalArgumentException("Configure an explicit Tayyar origin for invitation links");
        return origin;
    }

    private static String token() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 is unavailable", failure);
        }
    }

    private record Prepared(Invitation invitation, String token) {}
}
