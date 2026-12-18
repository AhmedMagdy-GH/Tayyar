package com.tayyar.restaurant;

import static com.tayyar.restaurant.StaffInvitationDtos.*;

import com.tayyar.auth.SessionPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
class StaffInvitationController {
    private static final String MANAGE = "/restaurants/{restaurantId}/staff/invitations";
    private final StaffInvitationService invitations;

    StaffInvitationController(StaffInvitationService invitations) {
        this.invitations = invitations;
    }

    @GetMapping(MANAGE)
    RestaurantDtos.Page<View> list(@PathVariable UUID restaurantId, @AuthenticationPrincipal SessionPrincipal actor,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return invitations.list(restaurantId, actor, new RestaurantDtos.Window(page, size));
    }

    @PostMapping(MANAGE)
    ResponseEntity<View> create(@PathVariable UUID restaurantId, @AuthenticationPrincipal SessionPrincipal actor,
            @Valid @RequestBody Create command) {
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore())
                .body(invitations.create(restaurantId, actor, command));
    }

    @PostMapping(MANAGE + "/{inviteId}/resend")
    ResponseEntity<View> resend(@PathVariable UUID restaurantId, @PathVariable UUID inviteId,
            @AuthenticationPrincipal SessionPrincipal actor) {
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore())
                .body(invitations.resend(restaurantId, inviteId, actor));
    }

    @PostMapping(MANAGE + "/{inviteId}/revoke")
    View revoke(@PathVariable UUID restaurantId, @PathVariable UUID inviteId,
            @AuthenticationPrincipal SessionPrincipal actor) {
        return invitations.revoke(restaurantId, inviteId, actor);
    }

    @PostMapping("/staff-invitations/acceptance")
    ResponseEntity<Accepted> accept(@AuthenticationPrincipal SessionPrincipal actor, @Valid @RequestBody Accept command) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(invitations.accept(actor, command));
    }
}
