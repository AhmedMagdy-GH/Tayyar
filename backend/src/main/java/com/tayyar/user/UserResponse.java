package com.tayyar.user;

import java.util.*;

public record UserResponse(
        UUID id,
        String fullName,
        String email,
        String phone,
        AccountStatus status,
        boolean emailVerified,
        Set<Role> roles,
        boolean administratorMfaPending,
        boolean administratorMfaManaged) {
    public static UserResponse from(User user) {
        return from(user, user.getRoles(), false, false);
    }

    public static UserResponse from(User user, Set<Role> effectiveRoles, boolean administratorMfaPending, boolean administratorMfaManaged) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getStatus(),
                user.getEmailVerifiedAt() != null,
                effectiveRoles,
                administratorMfaPending,
                administratorMfaManaged);
    }
}
