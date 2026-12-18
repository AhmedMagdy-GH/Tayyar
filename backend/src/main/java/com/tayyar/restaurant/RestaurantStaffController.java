package com.tayyar.restaurant;

import static com.tayyar.restaurant.RestaurantOperationsDtos.*;

import com.tayyar.auth.SessionPrincipal;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/staff")
public class RestaurantStaffController {
    private final RestaurantStaffService service;
    private final StaffInvitationService invitations;

    public RestaurantStaffController(RestaurantStaffService service, StaffInvitationService invitations) {
        this.service = service;
        this.invitations = invitations;
    }

    @GetMapping
    public StaffPage list(
            @PathVariable UUID restaurantId,
            @AuthenticationPrincipal SessionPrincipal actor,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(restaurantId, actor, new RestaurantDtos.Window(page, size));
    }

    @PostMapping
    public ResponseEntity<StaffInvitationDtos.View> invite(
            @PathVariable UUID restaurantId,
            @AuthenticationPrincipal SessionPrincipal actor,
            @Valid @RequestBody CreateStaff input) {
        var request = new StaffInvitationDtos.Create(input.email(), StaffInvitationDtos.Role.STAFF, java.util.List.of());
        return ResponseEntity.accepted().body(invitations.create(restaurantId, actor, request));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> remove(
            @PathVariable UUID restaurantId,
            @PathVariable UUID userId,
            @AuthenticationPrincipal SessionPrincipal actor) {
        service.remove(restaurantId, userId, actor);
        return ResponseEntity.noContent().build();
    }
}
