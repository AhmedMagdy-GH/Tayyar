package com.tayyar.auth.mfa;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@Profile({"production", "admin-mfa"})
final class AdministratorMfaStore {
    record Grant(UUID id, UUID accountId, String purpose, String boundSessionHash, String email,
                 String emailCodeHash, Instant codeExpires, Instant emailVerified) {}

    record Recovery(UUID id, UUID accountId, Instant expiresAt, Instant issuedAt, boolean recoveryCodePresented) {}
    record Approval(UUID actor, String responsibility) {}
    record PendingRecovery(UUID id, UUID accountId, Instant expiresAt, boolean recoveryCodePresented,
                           boolean ownerApproved, boolean securityApproved) {}

    private final JdbcTemplate jdbc;

    AdministratorMfaStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void lockAccount(UUID id) {
        jdbc.queryForList("SELECT id FROM users WHERE id=? FOR UPDATE", UUID.class, id);
    }

    boolean enabled(UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM administrator_mfa_accounts WHERE account_id=?)",
                Boolean.class, id));
    }

    Grant lockGrant(String digest, UUID account, Instant now) {
        return jdbc.query("""
                SELECT * FROM administrator_mfa_grants
                WHERE token_hash=? AND account_id=? AND completed_at IS NULL AND revoked_at IS NULL AND expires_at>?
                FOR UPDATE
                """, this::grant, digest, account, Timestamp.from(now)).stream().findFirst().orElse(null);
    }

    Grant activeGrant(UUID account, String session, Instant now) {
        return jdbc.query("""
                SELECT * FROM administrator_mfa_grants
                WHERE account_id=? AND bound_session_hash=? AND completed_at IS NULL AND revoked_at IS NULL AND expires_at>?
                ORDER BY expires_at DESC,id DESC LIMIT 1 FOR UPDATE
                """, this::grant, account, session, Timestamp.from(now)).stream().findFirst().orElse(null);
    }

    void bindGrant(Grant grant, String session, String email, String digest, Instant codeExpires) {
        jdbc.update("""
                UPDATE administrator_mfa_grants
                SET bound_session_hash=?,email=?,email_code_hash=?,email_code_expires_at=?,email_verified_at=NULL
                WHERE id=?
                """, session, email, digest, Timestamp.from(codeExpires), grant.id());
    }

    void verifyMailbox(Grant grant, Instant time) {
        jdbc.update("""
                UPDATE administrator_mfa_grants SET email_verified_at=?,email_code_hash=NULL,email_code_expires_at=NULL
                WHERE id=?
                """, Timestamp.from(time), grant.id());
        jdbc.update("UPDATE users SET email_verified_at=? WHERE id=?", Timestamp.from(time), grant.accountId());
    }

    void enrolledKey(Grant grant, String id) {
        jdbc.update("INSERT INTO administrator_mfa_enrollment_keys(grant_id,credential_id) VALUES (?,?)",
                grant.id(), id);
    }

    List<String> enrolledKeys(Grant grant) {
        return jdbc.queryForList("SELECT credential_id FROM administrator_mfa_enrollment_keys WHERE grant_id=?",
                String.class, grant.id());
    }

    List<String> pendingKeyIds(UUID account) {
        return jdbc.queryForList("""
                SELECT k.credential_id FROM administrator_mfa_enrollment_keys k
                JOIN administrator_mfa_grants g ON g.id=k.grant_id
                WHERE g.account_id=? AND g.completed_at IS NULL
                """, String.class, account);
    }

    List<String> closedEnrollmentKeyIds(UUID account, Instant now) {
        return jdbc.queryForList("""
                SELECT k.credential_id FROM administrator_mfa_enrollment_keys k
                JOIN administrator_mfa_grants g ON g.id=k.grant_id
                JOIN user_credentials c ON c.credential_id=k.credential_id
                WHERE g.account_id=? AND g.completed_at IS NULL
                AND (g.revoked_at IS NOT NULL OR g.expires_at<=?)
                """, String.class, account, Timestamp.from(now));
    }

    void complete(Grant grant, Instant time) {
        jdbc.update("UPDATE administrator_mfa_grants SET completed_at=? WHERE id=?", Timestamp.from(time), grant.id());
        jdbc.update("""
                UPDATE administrator_mfa_grants SET revoked_at=?
                WHERE account_id=? AND id<>? AND revoked_at IS NULL AND completed_at IS NULL
                """, Timestamp.from(time), grant.accountId(), grant.id());
        jdbc.update("""
                INSERT INTO administrator_mfa_accounts(account_id,enabled_at) VALUES (?,?)
                ON CONFLICT (account_id) DO UPDATE SET enabled_at=EXCLUDED.enabled_at
                """, grant.accountId(), Timestamp.from(time));
    }

    void invalidateSessions(UUID account) {
        jdbc.update("UPDATE users SET auth_version=auth_version+1 WHERE id=?", account);
    }

    void resetRecoveryCodes(UUID account, List<String> hashes, Instant now) {
        jdbc.update("UPDATE administrator_mfa_recovery_codes SET used_at=? WHERE account_id=? AND used_at IS NULL",
                Timestamp.from(now), account);
        jdbc.batchUpdate("""
                INSERT INTO administrator_mfa_recovery_codes(account_id,code_hash,created_at) VALUES (?,?,?)
                """, hashes.stream().map(hash -> new Object[]{account, hash, Timestamp.from(now)}).toList());
    }

    boolean useRecoveryCode(UUID account, String digest, Instant now) {
        return jdbc.update("""
                UPDATE administrator_mfa_recovery_codes SET used_at=?
                WHERE account_id=? AND code_hash=? AND used_at IS NULL
                """, Timestamp.from(now), account, digest) == 1;
    }

    UUID requestRecovery(UUID account, boolean codeUsed, Instant now, Instant expiresAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO administrator_mfa_recoveries(id,account_id,recovery_code_presented,created_at,expires_at)
                VALUES (?,?,?,?,?)
                """, id, account, codeUsed, Timestamp.from(now), Timestamp.from(expiresAt));
        return id;
    }

    Recovery lockRecovery(UUID request) {
        return jdbc.query("SELECT * FROM administrator_mfa_recoveries WHERE id=? FOR UPDATE", (row, index) -> new Recovery(
                row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                row.getTimestamp("expires_at").toInstant(), instant(row, "issued_at"),
                row.getBoolean("recovery_code_presented")), request).stream().findFirst().orElse(null);
    }

    List<PendingRecovery> pendingRecoveries(Instant now) {
        return jdbc.query("""
                SELECT r.id,r.account_id,r.expires_at,r.recovery_code_presented,
                    bool_or(a.responsibility='OWNER') AS owner_approved,
                    bool_or(a.responsibility='SECURITY') AS security_approved
                FROM administrator_mfa_recoveries r
                LEFT JOIN administrator_mfa_recovery_approvals a ON a.recovery_id=r.id
                WHERE r.issued_at IS NULL AND r.expires_at>?
                GROUP BY r.id ORDER BY r.created_at DESC,r.id LIMIT 100
                """, (row, index) -> new PendingRecovery(row.getObject("id", UUID.class),
                row.getObject("account_id", UUID.class), row.getTimestamp("expires_at").toInstant(),
                row.getBoolean("recovery_code_presented"), row.getBoolean("owner_approved"),
                row.getBoolean("security_approved")), Timestamp.from(now));
    }

    int approve(UUID request, UUID actor, String kind, String reason, Instant now) {
        return jdbc.update("""
                INSERT INTO administrator_mfa_recovery_approvals(recovery_id,actor_id,responsibility,reason,approved_at)
                VALUES (?,?,?,?,?) ON CONFLICT DO NOTHING
                """, request, actor, kind, reason, Timestamp.from(now));
    }

    List<Approval> activeApprovals(UUID recovery) {
        return jdbc.query("""
                SELECT a.actor_id,a.responsibility FROM administrator_mfa_recovery_approvals a
                JOIN users u ON u.id=a.actor_id
                JOIN user_roles r ON r.user_id=a.actor_id AND r.role_name='ADMIN'
                WHERE a.recovery_id=? AND u.status='ACTIVE'
                ORDER BY a.actor_id FOR SHARE OF u
                """, (row, index) -> new Approval(row.getObject("actor_id", UUID.class),
                row.getString("responsibility")), recovery);
    }

    void issueRecovery(Recovery recovery, String digest, Instant now, Instant expiresAt) {
        jdbc.update("UPDATE administrator_mfa_recoveries SET issued_at=? WHERE id=?",
                Timestamp.from(now), recovery.id());
        jdbc.update("""
                UPDATE administrator_mfa_grants SET revoked_at=?
                WHERE account_id=? AND completed_at IS NULL AND revoked_at IS NULL
                """, Timestamp.from(now), recovery.accountId());
        jdbc.update("""
                INSERT INTO administrator_mfa_grants(id,account_id,purpose,token_hash,expires_at)
                VALUES (?,?,'RECOVERY',?,?)
                """, UUID.randomUUID(), recovery.accountId(), digest, Timestamp.from(expiresAt));
    }

    void audit(UUID account, UUID actor, String event, Instant now) {
        jdbc.update("""
                INSERT INTO administrator_mfa_audit(id,account_id,actor_id,event,occurred_at)
                VALUES (?,?,?,?,?)
                """, UUID.randomUUID(), account, actor, event, Timestamp.from(now));
    }

    void expireChallenges(Instant now) {
        jdbc.update("DELETE FROM administrator_mfa_challenges WHERE expires_at<=?", Timestamp.from(now));
    }

    private Grant grant(ResultSet row, int index) throws SQLException {
        return new Grant(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                row.getString("purpose"), row.getString("bound_session_hash"), row.getString("email"),
                row.getString("email_code_hash"), instant(row, "email_code_expires_at"),
                instant(row, "email_verified_at"));
    }

    private static Instant instant(ResultSet row, String label) throws SQLException {
        var time = row.getTimestamp(label);
        return time == null ? null : time.toInstant();
    }
}
