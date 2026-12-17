package com.tayyar.auth;

import com.tayyar.user.Role;

import java.io.Serializable;
import java.security.Principal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record SessionPrincipal(UUID id, Set<Role> roles, long authVersion, Instant authenticatedAt,
                               AdministratorProof administratorProof) implements Principal, Serializable {
    public SessionPrincipal {
        roles = Set.copyOf(roles);
    }

    public SessionPrincipal(UUID id, Set<Role> roles, long authVersion, Instant authenticatedAt) {
        this(id, roles, authVersion, authenticatedAt, null);
    }

    public boolean administratorMfaPending() {
        return administratorProof != null && administratorProof.verifiedAt() == null;
    }

    @Override
    public String getName() {
        return id.toString();
    }

    public record AdministratorProof(Instant passwordAt, Instant verifiedAt, String credentialId)
            implements Serializable {}
}
