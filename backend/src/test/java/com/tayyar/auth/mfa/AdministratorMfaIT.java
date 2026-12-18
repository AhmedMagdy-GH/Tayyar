package com.tayyar.auth.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

import com.tayyar.auth.IdentityAuthenticationManager;
import com.tayyar.auth.SessionPrincipal;
import com.tayyar.email.TransactionalEmailDelivery;
import com.tayyar.user.Role;
import com.tayyar.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Set;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "tayyar.admin-mfa.origin=http://localhost:42151",
        "tayyar.admin-mfa.platform-owner=00000000-0000-4000-8000-000000002001",
        "tayyar.admin-mfa.security-approvers=00000000-0000-4000-8000-000000002002",
        "tayyar.identity.login-limit=1000", "tayyar.identity.csrf-limit=1000"
})
@ActiveProfiles("admin-mfa")
class AdministratorMfaIT extends PostgresIntegrationTest {
    private static final String PASSWORD = "Synthetic administrator passkey password!";
    private static final String MFA = "/admin-mfa";

    @Value("${local.server.port}") int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder passwords;
    @Autowired SessionRepository<? extends Session> repository;
    @MockitoBean TransactionalEmailDelivery email;

    private final HttpClient http = HttpClient.newHttpClient();

    record Account(UUID id, String email) {}

    @Test
    void passwordStageKeepsCustomerScopeAndDeniesEveryRepresentativeAdminEntryPoint() throws Exception {
        var admin = account("ADMIN", "CUSTOMER");
        var staged = login(admin);
        var current = body(staged.send("GET", "/users/me", null), 200);
        assertThat(current.get("administratorMfaPending").asBoolean()).isTrue();
        assertThat(current.get("roles").toString()).contains("CUSTOMER").doesNotContain("ADMIN");
        for (String route : new String[]{"/admin/users", "/admin/orders", "/admin/drivers", "/admin/audit-log",
                "/admin/restaurant-applications", "/admin/restaurants"}) {
            body(staged.send("GET", route, null), 403);
        }
        body(staged.send("POST", "/admin/orders/" + UUID.randomUUID() + "/cancel",
                Map.of("orderVersion", 0, "reason", "Synthetic check")), 403);
        body(staged.send("GET", "/cart", null), 204);
        body(staged.send("GET", MFA + "/keys", null), 403);
        body(staged.send("POST", MFA + "/session/options", null), 403);
        assertThat(body(staged.send("GET", MFA + "/status", null), 200).get("staged").asBoolean()).isTrue();

        var customer = login(account("CUSTOMER"));
        body(customer.send("GET", MFA + "/status", null), 403);
        body(customer.send("POST", MFA + "/enrollment/email", Map.of("authorization", "x".repeat(43))), 403);
    }

    @Test
    void operatorAuthorizationAndVerifiedMailboxPrecedeSessionBoundSingleUseRegistration() throws Exception {
        var admin = account("ADMIN");
        var browser = login(admin);
        var otherSession = login(admin);
        body(browser.send("POST", MFA + "/keys/registration-options", null), 403);
        body(browser.send("POST", MFA + "/enrollment/email", Map.of("authorization", "x".repeat(43))), 403);

        UUID grant = UUID.randomUUID();
        String authorization = "A".repeat(43);
        jdbc.update("""
                INSERT INTO administrator_mfa_grants(id,account_id,purpose,token_hash,expires_at)
                VALUES (?,?,'BOOTSTRAP',?,now()+interval '30 minutes')
                """, grant, admin.id(), AdministratorPasskeys.digest(authorization));
        var proof = new AtomicReference<String>();
        when(email.send(any(UUID.class), eq(admin.email()), anyString(), anyString())).thenAnswer(invocation -> {
            String text = invocation.getArgument(3);
            proof.set(text.substring(text.lastIndexOf('\n') + 1));
            return TransactionalEmailDelivery.Outcome.SIMULATED;
        });
        body(browser.send("POST", MFA + "/enrollment/email", Map.of("authorization", authorization)), 204);
        assertThat(proof.get()).matches("[A-Za-z0-9_-]{32}");
        body(otherSession.send("POST", MFA + "/enrollment/email/verification", Map.of("code", proof.get())), 403);
        body(browser.send("POST", MFA + "/keys/registration-options", null), 403);
        body(browser.send("POST", MFA + "/enrollment/email/verification", Map.of("code", proof.get())), 204);
        body(browser.send("POST", MFA + "/enrollment/email/verification", Map.of("code", proof.get())), 403);
        assertThat(body(browser.send("GET", "/users/me", null), 200).get("emailVerified").asBoolean()).isTrue();

        var options = body(browser.send("POST", MFA + "/keys/registration-options", null), 200);
        var challenge = UUID.fromString(options.get("challengeId").asText());
        assertThat(options.get("options").get("authenticatorSelection").get("userVerification").asText()).isEqualTo("required");
        var assertion = Map.of("challengeId", challenge, "credential", Map.of(), "label", "Synthetic");
        assertThat(otherSession.send("POST", MFA + "/keys", assertion).statusCode()).isIn(401, 403);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM administrator_mfa_challenges WHERE id=?", Integer.class, challenge)).isEqualTo(1);
        assertThat(browser.send("POST", MFA + "/keys", assertion).statusCode()).isIn(400, 401, 403);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM administrator_mfa_challenges WHERE id=?", Integer.class, challenge)).isZero();
        assertThat(browser.send("POST", MFA + "/keys", assertion).statusCode()).isIn(401, 403);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_credentials", Integer.class)).isZero();
        body(browser.send("POST", MFA + "/session/options", null), 403);
        assertThat(body(browser.send("GET", "/users/me", null), 200).get("administratorMfaPending").asBoolean()).isTrue();
    }

    @Test
    void offlineRecoveryProcedureIsUnavailableToApplicationDatabaseRole() {
        assertThat(jdbc.queryForObject("""
                SELECT has_function_privilege(current_user,'issue_offline_administrator_recovery(uuid,text,character)','EXECUTE')
                """, Boolean.class)).isFalse();
        assertThat(jdbc.queryForObject("""
                SELECT has_table_privilege(current_user,'administrator_mfa_offline_material',
                                           'SELECT,INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER')
                """, Boolean.class)).isFalse();

    }

    @Test
    void recoveryCodeGrantsOnlyRestrictedRecoveryAndRequiresTwoIndependentFreshApprovals() throws Exception {
        var owner = account(UUID.fromString("00000000-0000-4000-8000-000000002001"), "ADMIN");
        var security = account(UUID.fromString("00000000-0000-4000-8000-000000002002"), "ADMIN");
        var target = account("ADMIN");
        jdbc.update("INSERT INTO administrator_mfa_accounts VALUES (?,now())", target.id());
        jdbc.update("UPDATE users SET email_verified_at=now() WHERE id=?", target.id());
        String code = "B".repeat(24);
        jdbc.update("INSERT INTO administrator_mfa_recovery_codes(account_id,code_hash,created_at) VALUES (?,?,now())",
                target.id(), AdministratorPasskeys.digest(code));
        var mail = new AtomicReference<String>();
        when(email.send(any(UUID.class), eq(target.email()), anyString(), anyString())).thenAnswer(invocation -> {
            mail.set(invocation.getArgument(3));
            return TransactionalEmailDelivery.Outcome.SIMULATED;
        });

        var targetPasswordSession = login(target);
        var recovery = body(targetPasswordSession.send("POST", MFA + "/recovery", Map.of("recoveryCode", code)), 202);
        UUID request = UUID.fromString(recovery.get("id").asText());
        body(targetPasswordSession.send("GET", "/admin/users", null), 403);
        body(targetPasswordSession.send("POST", MFA + "/recovery", Map.of("recoveryCode", code)), 403);
        String approve = MFA + "/recovery/" + request + "/approval";
        var reason = Map.of("identityVerificationReason", "Synthetic independent identity verification");
        body(login(owner).send("POST", approve, reason), 403);
        body(verifiedSession(security, Instant.now().minusSeconds(900)).send("POST", approve, reason), 403);

        var ownerSession = verifiedSession(owner, Instant.now());
        var securitySession = verifiedSession(security, Instant.now());
        var unrelatedSession = verifiedSession(account("ADMIN"), Instant.now());
        body(unrelatedSession.send("GET", MFA + "/recovery", null), 403);
        body(unrelatedSession.send("POST", approve, reason), 403);
        body(ownerSession.send("GET", MFA + "/recovery", null), 200);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM administrator_mfa_recovery_approvals WHERE recovery_id=?",
                Integer.class, request)).isZero();
        body(ownerSession.send("POST", approve, reason), 204);
        body(ownerSession.send("POST", approve, reason), 403);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM administrator_mfa_grants WHERE account_id=?", Integer.class, target.id()))
                .isZero();
        body(securitySession.send("POST", approve, reason), 204);
        body(securitySession.send("POST", approve, reason), 403);
        String delivered = mail.get();
        assertThat(delivered).contains("/admin-auth#grant=");
        String authorization = delivered.substring(delivered.indexOf("#grant=") + 7);
        assertThat(jdbc.queryForObject("SELECT token_hash FROM administrator_mfa_grants WHERE account_id=?",
                String.class, target.id())).isEqualTo(AdministratorPasskeys.digest(authorization));
        assertThat(jdbc.queryForList("SELECT responsibility FROM administrator_mfa_recovery_approvals WHERE recovery_id=?",
                String.class, request)).containsExactlyInAnyOrder("OWNER", "SECURITY");
        body(targetPasswordSession.send("GET", "/admin/users", null), 403);
    }

    @Test
    void unfinishedRecoveryKeysAreExcludedFromOrdinarySignInAndMinimumKeyCount() throws Exception {
        var admin = account("ADMIN");
        jdbc.update("INSERT INTO administrator_mfa_accounts VALUES (?,now())", admin.id());
        String holder = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(admin.id().toString().getBytes(StandardCharsets.US_ASCII));
        jdbc.update("INSERT INTO user_entities(id,name,display_name) VALUES (?,?,?)", holder, admin.id().toString(), "Synthetic MFA account");
        var credentialIds = new java.util.ArrayList<String>();
        for (int index = 0; index < 3; index++) {
            String id = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString((holder + "-" + index).getBytes(StandardCharsets.US_ASCII));
            credentialIds.add(id);
            jdbc.update("""
                    INSERT INTO user_credentials(credential_id,user_entity_user_id,public_key,signature_count,
                        uv_initialized,backup_eligible,authenticator_transports,public_key_credential_type,
                        backup_state,attestation_object,created,last_used,label)
                    VALUES (?,?,?,0,true,false,'usb','public-key',false,?,now(),now(),?)
                    """, id, holder, (holder + "/key/" + index).getBytes(StandardCharsets.US_ASCII),
                    new byte[]{1}, "Synthetic credential " + index);
        }

        var grant = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO administrator_mfa_grants(id,account_id,purpose,token_hash,expires_at)
                VALUES (?,?,'RECOVERY',?,now()+interval '30 minutes')
                """, grant, admin.id(), AdministratorPasskeys.digest(grant.toString()));
        jdbc.update("INSERT INTO administrator_mfa_enrollment_keys VALUES (?,?)", grant, credentialIds.get(2));

        var session = login(admin);
        var options = body(session.send("POST", MFA + "/session/options", null), 200).get("options");
        var ids = new java.util.ArrayList<String>();
        options.get("allowCredentials").forEach(node -> ids.add(node.get("id").asText()));
        assertThat(ids).containsExactlyInAnyOrder(credentialIds.get(0), credentialIds.get(1));
        assertThat(body(session.send("GET", MFA + "/status", null), 200).get("keyCount").asInt()).isEqualTo(2);

        jdbc.update("INSERT INTO administrator_mfa_enrollment_keys VALUES (?,?)", grant, credentialIds.get(1));
        body(session.send("POST", MFA + "/session/options", null), 403);
        body(session.send("GET", "/admin/users", null), 403);
    }

    private Browser verifiedSession(Account admin, Instant when) throws Exception {
        var browser = new Browser();
        browser.cookie = "SESSION=" + Base64.getEncoder().encodeToString(
                verifiedSessionId(repository, admin, when).getBytes(StandardCharsets.UTF_8));
        browser.csrf();
        return browser;
    }

    private <S extends Session> String verifiedSessionId(SessionRepository<S> sessions, Account admin, Instant when) {
        long version = jdbc.queryForObject("SELECT auth_version FROM users WHERE id=?", Long.class, admin.id());
        var principal = new SessionPrincipal(admin.id(), Set.of(Role.ADMIN), version, when,
                new SessionPrincipal.AdministratorProof(when, when, "synthetic-fixture-credential"));
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(IdentityAuthenticationManager.authentication(principal));
        var session = sessions.createSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        sessions.save(session);
        return session.getId();
    }

    private Account account(String... roles) {
        return account(UUID.randomUUID(), roles);
    }

    private Account account(UUID id, String... roles) {
        String address = id + "@example.test";
        jdbc.update("""
                INSERT INTO users(id,full_name,email,password_hash,status,created_at,updated_at)
                VALUES (?,'Synthetic MFA account',?,?,'ACTIVE',now(),now())
                """, id, address, passwords.encode(PASSWORD));
        for (String role : roles) jdbc.update("INSERT INTO user_roles(user_id,role_name) VALUES (?,?)", id, role);
        return new Account(id, address);
    }

    private Browser login(Account account) throws Exception {
        var browser = new Browser();
        browser.csrf();
        body(browser.send("POST", "/auth/session", Map.of("email", account.email(), "password", PASSWORD)), 204);
        browser.csrf();
        return browser;
    }

    private JsonNode body(HttpResponse<String> reply, int status) {
        assertThat(reply.statusCode()).as(reply.body()).isEqualTo(status);
        return reply.body().isBlank() ? null : json.readTree(reply.body());
    }

    private final class Browser {
        private String cookie;
        private String csrf;

        HttpResponse<String> send(String method, String route, Object body) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + route))
                    .timeout(Duration.ofSeconds(20));
            if (cookie != null) request.header("Cookie", cookie);
            if (csrf != null) request.header("X-CSRF-TOKEN", csrf);
            if (body != null) request.header("Content-Type", "application/json");
            var response = http.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),
                    HttpResponse.BodyHandlers.ofString());
            for (String value : response.headers().allValues("Set-Cookie"))
                if (value.startsWith("SESSION=")) cookie = value.substring(0, value.indexOf(';'));
            return response;
        }

        void csrf() throws Exception {
            csrf = body(send("GET", "/auth/csrf", null), 200).get("token").asText();
        }
    }
}
