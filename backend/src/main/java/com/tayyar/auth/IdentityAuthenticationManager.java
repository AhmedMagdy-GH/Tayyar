package com.tayyar.auth;

import com.tayyar.user.*;

import org.springframework.core.env.Environment;
import org.springframework.security.authentication.*;
import org.springframework.security.core.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;

@Component
public class IdentityAuthenticationManager implements AuthenticationManager {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final String dummyHash;
    private final boolean mfaRequired;

    public IdentityAuthenticationManager(
            UserRepository users, PasswordEncoder encoder, Clock clock, Environment environment) {
        this.users = users;
        this.encoder = encoder;
        this.clock = clock;
        this.mfaRequired = environment.matchesProfiles("production", "admin-mfa");
        this.dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Override
    public Authentication authenticate(Authentication request) {
        String password = (String) request.getCredentials();
        if (password == null || password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw invalid();
        User user = users.findByEmail(EmailAddress.normalize(request.getName())).orElse(null);
        boolean matches =
                encoder.matches(password, user == null ? dummyHash : user.getPasswordHash());
        if (!matches || user == null || user.getStatus() != AccountStatus.ACTIVE) throw invalid();
        Instant now = clock.instant();
        Set<Role> roles = effectiveRoles(user);
        SessionPrincipal.AdministratorProof proof = null;
        if (mfaRequired && roles.contains(Role.ADMIN)) {
            roles = EnumSet.copyOf(roles);
            roles.remove(Role.ADMIN);
            proof = new SessionPrincipal.AdministratorProof(now, null, null);
        }
        return authentication(new SessionPrincipal(user.getId(), roles, user.getAuthVersion(), now, proof));
    }

    public static Authentication authentication(SessionPrincipal principal) {
        return UsernamePasswordAuthenticationToken.authenticated(
                principal,
                null,
                principal.roles().stream()
                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role.name()))
                        .toList());
    }

    private Set<Role> effectiveRoles(User user) {
        var roles = user.getRoles();
        if (!roles.contains(Role.RESTAURANT_STAFF) || users.hasVerifiedRestaurantStaffAccess(user.getId()))
            return roles;
        var effective = EnumSet.copyOf(roles);
        effective.remove(Role.RESTAURANT_STAFF);
        return effective;
    }

    private BadCredentialsException invalid() {
        return new BadCredentialsException("Invalid email or password");
    }
}
