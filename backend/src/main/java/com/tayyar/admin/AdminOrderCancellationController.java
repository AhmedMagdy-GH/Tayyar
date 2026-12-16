package com.tayyar.admin;

import com.tayyar.auth.SessionPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/orders")
@PreAuthorize("hasRole('ADMIN')")
class AdminOrderCancellationController {
    private final AdminOrderCancellationService cancellation;

    AdminOrderCancellationController(AdminOrderCancellationService cancellation) {
        this.cancellation = cancellation;
    }

    @PostMapping("/{id}/cancel")
    AdminOrderCancellationService.Result cancel(@AuthenticationPrincipal SessionPrincipal actor,
            @PathVariable UUID id, @Valid @RequestBody AdminOrderCancellationService.Command command) {
        return cancellation.cancel(actor, id, command);
    }
}
