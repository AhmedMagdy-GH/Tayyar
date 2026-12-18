package com.tayyar.restaurant;

import static com.tayyar.restaurant.RestaurantOperationsDtos.*;

import com.tayyar.auth.SessionPrincipal;
import com.tayyar.auth.AdministratorMfaAuthorization;
import com.tayyar.user.RestaurantStaffRoleService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
@PreAuthorize("hasAnyRole('RESTAURANT_OWNER','ADMIN')")
public class RestaurantStaffService {
    private final AdministratorMfaAuthorization mfaAuthorization;
    private final RestaurantService restaurants;
    private final RestaurantStaffStore staff;
    private final RestaurantStaffRoleService roles;
    private final Clock clock;
    private final StaffInvitationStore invitationAudit;

    public RestaurantStaffService(
            RestaurantService restaurants,
            RestaurantStaffStore staff,
            RestaurantStaffRoleService roles,
            Clock clock,
            StaffInvitationStore invitationAudit,
            AdministratorMfaAuthorization mfaAuthorization) {
        this.mfaAuthorization = mfaAuthorization;
        this.restaurants = restaurants;
        this.staff = staff;
        this.roles = roles;
        this.clock = clock;
        this.invitationAudit = invitationAudit;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public StaffPage list(
            UUID restaurant, SessionPrincipal actor, RestaurantDtos.Window window) {
        restaurants.details(restaurant, actor);
        return staff.list(restaurant, window);
    }

    @Transactional
    public void remove(UUID restaurant, UUID user, SessionPrincipal actor) {
        mfaAuthorization.requireFreshIfAdmin(actor);
        restaurants.details(restaurant, actor);
        if (!staff.lockUser(user) || !staff.lockStaffMembership(restaurant, user))
            throw RestaurantException.missing();
        boolean hadStaffAccess = invitationAudit.verifiedStaff(restaurant, user);
        staff.remove(restaurant, user);
        roles.revokeWhenNoMembershipsRemain(user);
        if (hadStaffAccess && !invitationAudit.hasVerifiedStaffAccess(user)) invitationAudit.invalidateSessions(user);
        invitationAudit.audit(restaurant, null, null, actor.id(), user,
                StaffInvitationStore.Event.PERMISSION_REMOVED, clock.instant());
    }
}
