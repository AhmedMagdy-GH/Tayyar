package com.tayyar.restaurant;

import com.tayyar.auth.EmailAddress;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

final class StaffInvitationDtos {
    private StaffInvitationDtos() {}

    enum Role { STAFF }
    enum State { PENDING, ACCEPTED, REVOKED, EXPIRED }
    enum DeliveryState { PENDING, SENT, FAILED, SIMULATED }

    record Create(@NotBlank @Email @Size(max = 254) String email, @NotNull Role role,
                  @NotNull @Size(max = 20) List<@NotNull UUID> branchIds) {
        Create {
            if (email != null) email = EmailAddress.normalize(email);
        }
    }

    record Accept(@NotNull @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token) {}

    record View(UUID id, UUID restaurantId, String email, Role role, List<UUID> branchIds,
                State state, DeliveryState deliveryState, Instant createdAt, Instant expiresAt) {}

    record Accepted(UUID restaurantId) {}
}
