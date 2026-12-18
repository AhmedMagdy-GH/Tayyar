package com.tayyar.delivery.dispatch;

import static com.tayyar.delivery.dispatch.DriverOperationsDtos.*;

import com.tayyar.auth.SessionPrincipal;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/delivery-assignments")
public class AdminDeliveryAssignmentController {
    private final DeliveryAssignmentService assignments;
    private final DeliveryRecoveryService recovery;

    public AdminDeliveryAssignmentController(
            DeliveryAssignmentService assignments, DeliveryRecoveryService recovery) {
        this.assignments = assignments;
        this.recovery = recovery;
    }

    @PostMapping("/orders/{orderId}/fail")
    public Recovery fail(
            @AuthenticationPrincipal SessionPrincipal actor,
            @PathVariable UUID orderId,
            @Valid @RequestBody RecoveryRequest input) {
        return recovery.fail(actor, orderId, input);
    }

    @PostMapping
    public Assignment assign(
            @AuthenticationPrincipal SessionPrincipal actor,
            @Valid @RequestBody AssignmentRequest input) {
        return assignments.assign(actor, input);
    }
}
