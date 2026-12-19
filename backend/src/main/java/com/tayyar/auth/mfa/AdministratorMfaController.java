package com.tayyar.auth.mfa;

import com.tayyar.auth.IdentityAuthenticationManager;
import com.tayyar.auth.SessionLoginService;
import com.tayyar.auth.SessionPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@Profile({"production", "admin-mfa"})
@RequestMapping("/api/v1/admin-mfa")
class AdministratorMfaController {
    private final AdministratorMfaService mfa;
    private final AdministratorRecoveryService recovery;
    private final SessionLoginService sessions;

    AdministratorMfaController(AdministratorMfaService mfa, AdministratorRecoveryService recovery, SessionLoginService sessions) {
        this.mfa = mfa;
        this.recovery = recovery;
        this.sessions = sessions;
    }

    record Grant(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String authorization) {}
    record EmailProof(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{32}") String code) {}
    record Registration(@NotNull UUID challengeId, @NotNull JsonNode credential, @NotBlank @Size(max = 80) String label) {}
    record Assertion(@NotNull UUID challengeId, @NotNull JsonNode credential) {}
    record Password(@NotBlank @Size(max = 128) String password) {}
    record RecoveryRequest(@Pattern(regexp = "[A-Za-z0-9_-]{24}") String recoveryCode) {}
    record RecoveryApproval(@NotBlank @Size(max = 1000) String identityVerificationReason) {}

    @GetMapping("/status")
    AdministratorMfaService.Status status(@AuthenticationPrincipal SessionPrincipal actor, HttpServletRequest request) {
        return mfa.status(actor, session(request));
    }

    @PostMapping("/enrollment/email")
    ResponseEntity<Void> sendEnrollmentEmail(@AuthenticationPrincipal SessionPrincipal actor,
            HttpServletRequest request, @RequestBody @Valid Grant input) {
        mfa.sendEnrollmentCode(actor, session(request), input.authorization());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/enrollment/email/verification")
    ResponseEntity<Void> verifyEnrollmentEmail(@AuthenticationPrincipal SessionPrincipal actor,
            HttpServletRequest request, @RequestBody @Valid EmailProof input) {
        mfa.verifyEnrollmentEmail(actor, session(request), input.code());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/keys/registration-options")
    AdministratorPasskeys.Challenge registrationOptions(@AuthenticationPrincipal SessionPrincipal actor,
            HttpServletRequest request, Authentication auth) {
        return mfa.registrationOptions(actor, session(request), auth);
    }

    @PostMapping("/keys")
    AdministratorPasskeys.Key register(@AuthenticationPrincipal SessionPrincipal actor,
            HttpServletRequest request, @RequestBody @Valid Registration input) {
        return mfa.register(actor, session(request), input.challengeId(), input.credential(), input.label().strip());
    }

    @PostMapping("/session/options")
    AdministratorPasskeys.Challenge signInOptions(@AuthenticationPrincipal SessionPrincipal actor,
            HttpServletRequest request, Authentication auth) {
        return mfa.signInOptions(actor, session(request), auth);
    }

    @PostMapping("/session")
    ResponseEntity<Map<String, List<String>>> signIn(@AuthenticationPrincipal SessionPrincipal actor,
            HttpServletRequest request, HttpServletResponse response, @RequestBody @Valid Assertion input) {
        var completed = mfa.signIn(actor, session(request), input.challengeId(), input.credential());
        establish(completed.account(), request, response);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("recoveryCodes", completed.recoveryCodes()));
    }

    @PostMapping("/fresh/options")
    AdministratorPasskeys.Challenge freshOptions(@AuthenticationPrincipal SessionPrincipal actor, Authentication auth,
            HttpServletRequest request, @RequestBody @Valid Password input) {
        return mfa.freshOptions(actor, session(request), auth, input.password());
    }

    @PostMapping("/fresh")
    ResponseEntity<Void> freshFinish(@AuthenticationPrincipal SessionPrincipal actor,
            HttpServletRequest request, HttpServletResponse response, @RequestBody @Valid Assertion input) {
        establish(mfa.freshFinish(actor, session(request), input.challengeId(), input.credential()), request, response);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @GetMapping("/keys")
    List<AdministratorPasskeys.Key> keys(@AuthenticationPrincipal SessionPrincipal actor) {
        return mfa.listKeys(actor);
    }

    @DeleteMapping("/keys/{id}")
    ResponseEntity<Void> revoke(@AuthenticationPrincipal SessionPrincipal actor,
            HttpServletRequest request, HttpServletResponse response, @PathVariable String id) {
        establish(mfa.revokeKey(actor, id), request, response);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/recovery")
    ResponseEntity<Map<String, UUID>> requestRecovery(@AuthenticationPrincipal SessionPrincipal actor,
            @RequestBody @Valid RecoveryRequest input) {
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore())
                .body(Map.of("id", recovery.requestRecovery(actor, input.recoveryCode())));
    }

    @GetMapping("/recovery")
    List<AdministratorMfaStore.PendingRecovery> pendingRecoveries(@AuthenticationPrincipal SessionPrincipal actor) {
        return recovery.pendingRecoveries(actor);
    }

    @PostMapping("/recovery/{id}/approval")
    ResponseEntity<Void> approveRecovery(@AuthenticationPrincipal SessionPrincipal actor, @PathVariable UUID id,
            @RequestBody @Valid RecoveryApproval input) {
        recovery.approveRecovery(actor, id, input.identityVerificationReason());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private void establish(SessionPrincipal actor, HttpServletRequest request, HttpServletResponse response) {
        sessions.establish(IdentityAuthenticationManager.authentication(actor), request, response);
    }

    private String session(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null) throw new org.springframework.security.authentication.BadCredentialsException("No active password session");
        return session.getId();
    }
}
