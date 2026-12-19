package com.tayyar.auth.mfa;

import com.tayyar.auth.SessionPrincipal;
import com.webauthn4j.converter.util.ObjectConverter;
import com.webauthn4j.data.attestation.AttestationObject;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.webauthn.api.*;
import org.springframework.security.web.webauthn.jackson.WebauthnJacksonModule;
import org.springframework.security.web.webauthn.management.*;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Uses Spring Security for ceremony validation and persists the authoritative challenge until one response arrives. */
final class AdministratorPasskeys {
    enum Purpose { REGISTER, SIGN_IN, FRESH, RECOVER }

    record Challenge(UUID challengeId, JsonNode options) {}
    record VerifiedKey(String credentialId) {}
    record Key(String credentialId, String label, Instant created, Instant lastUsed) {}

    private static final Duration CHALLENGE_LIFETIME = Duration.ofMinutes(3);

    private static final List<PublicKeyCredentialParameters> ALGORITHMS = List.of(
            PublicKeyCredentialParameters.EdDSA, PublicKeyCredentialParameters.ES256, PublicKeyCredentialParameters.RS256);
    private static final AuthenticatorSelectionCriteria SELECTION = AuthenticatorSelectionCriteria.builder()
            .residentKey(ResidentKeyRequirement.REQUIRED).userVerification(UserVerificationRequirement.REQUIRED).build();

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().addModule(new WebauthnJacksonModule()).build();
    private final PublicKeyCredentialUserEntityRepository users;
    private final UserCredentialRepository credentials;
    private final Webauthn4JRelyingPartyOperations ceremony;
    private final PublicKeyCredentialRpEntity rp;
    private final ObjectConverter converter = new ObjectConverter();

    AdministratorPasskeys(JdbcTemplate jdbc, TransactionTemplate transactions, Clock clock, URI origin) {
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(transactions.getTransactionManager());
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
        this.users = new JdbcPublicKeyCredentialUserEntityRepository(jdbc);
        this.credentials = new JdbcUserCredentialRepository(jdbc);
        this.rp = PublicKeyCredentialRpEntity.builder().name("Tayyar Administrator").id(origin.getHost()).build();
        this.ceremony = new Webauthn4JRelyingPartyOperations(users, credentials, rp, Set.of(origin.toString()));
        ceremony.setCustomizeCreationOptions(options -> options.timeout(CHALLENGE_LIFETIME)
                .authenticatorSelection(SELECTION).pubKeyCredParams(ALGORITHMS));
        ceremony.setCustomizeRequestOptions(options -> options.timeout(CHALLENGE_LIFETIME)
                .userVerification(UserVerificationRequirement.REQUIRED));
    }

    Challenge begin(SessionPrincipal account, String sessionId, Authentication passwordProof, Purpose purpose,
                    Set<String> permittedCredentials) {
        if (!account.id().toString().equals(passwordProof.getName())) throw rejected();
        Object options = purpose == Purpose.REGISTER
                ? ceremony.createPublicKeyCredentialCreationOptions(() -> passwordProof)
                : assertionOptions(passwordProof, permittedCredentials);
        var id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO administrator_mfa_challenges(id,user_id,auth_version,session_hash,purpose,options,expires_at)
                VALUES (?,?,?,?,?,?,?)
                """, id, account.id(), account.authVersion(), digest(sessionId), purpose.name(),
                json.writeValueAsString(options), Timestamp.from(clock.instant().plus(CHALLENGE_LIFETIME)));
        return new Challenge(id, json.valueToTree(options));
    }

    private PublicKeyCredentialRequestOptions assertionOptions(Authentication passwordProof,
                                                               Set<String> permittedCredentials) {
        var request = ceremony.createCredentialRequestOptions(() -> passwordProof);
        var permitted = request.getAllowCredentials().stream()
                .filter(key -> permittedCredentials.contains(key.getId().toBase64UrlString())).toList();
        if (permitted.isEmpty()) throw rejected();
        return PublicKeyCredentialRequestOptions.builder().rpId(request.getRpId()).challenge(request.getChallenge())
                .timeout(request.getTimeout()).allowCredentials(permitted).userVerification(UserVerificationRequirement.REQUIRED)
                .build();
    }

    String consume(SessionPrincipal account, String sessionId, UUID challenge, Purpose purpose) {
        var options = transactions.execute(status -> jdbc.queryForList("""
                DELETE FROM administrator_mfa_challenges
                WHERE id=? AND user_id=? AND auth_version=? AND session_hash=? AND purpose=? AND expires_at>?
                RETURNING options
                """, String.class, challenge, account.id(), account.authVersion(), digest(sessionId), purpose.name(),
                Timestamp.from(clock.instant())).stream().findFirst().orElse(null));
        if (options == null) throw rejected();
        return options;
    }

    VerifiedKey register(SessionPrincipal account, String options, JsonNode credential, String label) {
        var user = users.findByUsername(account.id().toString());
        if (user == null) throw rejected();
        try {
            var stored = json.readTree(options);
            if (!rp.getId().equals(stored.path("rp").path("id").asText())
                    || !user.getId().equals(Bytes.fromBase64(stored.path("user").path("id").asText()))) throw rejected();
            var creation = PublicKeyCredentialCreationOptions.builder().rp(rp).user(user)
                    .challenge(Bytes.fromBase64(stored.path("challenge").asText()))
                    .pubKeyCredParams(ALGORITHMS).authenticatorSelection(SELECTION)
                    .attestation(AttestationConveyancePreference.NONE).build();
            var type = json.getTypeFactory().constructParametricType(PublicKeyCredential.class,
                    AuthenticatorAttestationResponse.class);
            PublicKeyCredential<AuthenticatorAttestationResponse> response = json.treeToValue(credential, type);
            var cbor = converter.getCborConverter();
            var attestation = cbor.readValue(response.getResponse().getAttestationObject().getBytes(), AttestationObject.class);
            var data = attestation.getAuthenticatorData().getAttestedCredentialData();
            if (data == null || !MessageDigest.isEqual(data.getCredentialId(), response.getRawId().getBytes()))
                throw rejected();
            var registered = ceremony.registerCredential(new ImmutableRelyingPartyRegistrationRequest(
                    creation, new RelyingPartyPublicKey(response, label)));
            return new VerifiedKey(registered.getCredentialId().toBase64UrlString());
        } catch (RuntimeException invalid) {
            throw rejected();
        }
    }

    VerifiedKey verify(SessionPrincipal account, String options, JsonNode credential) {
        var user = users.findByUsername(account.id().toString());
        if (user == null) throw rejected();
        try {
            var stored = json.readTree(options);
            if (!rp.getId().equals(stored.path("rpId").asText())) throw rejected();
            var descriptors = new java.util.ArrayList<PublicKeyCredentialDescriptor>();
            for (var allowed : stored.path("allowCredentials")) {
                descriptors.add(PublicKeyCredentialDescriptor.builder().type(PublicKeyCredentialType.PUBLIC_KEY)
                        .id(Bytes.fromBase64(allowed.path("id").asText())).build());
            }
            if (descriptors.isEmpty()) throw rejected();
            var request = PublicKeyCredentialRequestOptions.builder().rpId(rp.getId())
                    .challenge(Bytes.fromBase64(stored.path("challenge").asText())).allowCredentials(descriptors)
                    .userVerification(UserVerificationRequirement.REQUIRED).build();
            var type = json.getTypeFactory().constructParametricType(PublicKeyCredential.class,
                    AuthenticatorAssertionResponse.class);
            PublicKeyCredential<AuthenticatorAssertionResponse> response = json.treeToValue(credential, type);
            var key = credentials.findByCredentialId(response.getRawId());
            var handle = response.getResponse().getUserHandle();
            if (key == null || !key.getUserEntityUserId().equals(user.getId())
                    || (handle != null && !handle.equals(user.getId()))) throw rejected();
            var authenticated = ceremony.authenticate(new RelyingPartyAuthenticationRequest(request, response));
            if (!authenticated.getName().equals(account.id().toString())) throw rejected();
            return new VerifiedKey(response.getRawId().toBase64UrlString());
        } catch (RuntimeException invalid) {
            throw rejected();
        }
    }

    List<Key> list(UUID account) {
        var user = users.findByUsername(account.toString());
        if (user == null) return List.of();
        return credentials.findByUserId(user.getId()).stream().map(record ->
                new Key(record.getCredentialId().toBase64UrlString(), record.getLabel(), record.getCreated(),
                        record.getLastUsed())).toList();
    }

    void revoke(UUID account, String credentialId) {
        var user = users.findByUsername(account.toString());
        if (user == null) throw rejected();
        var id = Bytes.fromBase64(credentialId);
        var credential = credentials.findByCredentialId(id);
        if (credential == null || !credential.getUserEntityUserId().equals(user.getId())) throw rejected();
        credentials.delete(id);
    }

    static String digest(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static org.springframework.security.authentication.BadCredentialsException rejected() {
        return new org.springframework.security.authentication.BadCredentialsException("Passkey verification failed");
    }
}
