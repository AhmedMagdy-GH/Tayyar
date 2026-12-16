package com.tayyar.restaurant;

import static com.tayyar.restaurant.StaffInvitationDtos.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
class StaffInvitationStore {
    enum Event {
        CREATED, RESENT, DELIVERY_ATTEMPT, DELIVERY_SENT, DELIVERY_FAILED, DELIVERY_SIMULATED,
        ACCEPTED, PERMISSION_ACTIVATED, PERMISSION_REMOVED, EXPIRED, REVOKED
    }

    record Invitation(View view, UUID invitedBy, UUID deliveryId, long generation,
                      UUID requiredMembershipUser, UUID acceptedBy) {}
    record Account(UUID id, String email, boolean active, long verificationEpoch) {}

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    StaffInvitationStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    Optional<Invitation> lockPending(UUID restaurant, String email) {
        return first("SELECT * FROM staff_invitations WHERE restaurant_id=? AND email=? AND state='PENDING' FOR UPDATE",
                restaurant, email);
    }

    Optional<Invitation> lock(UUID restaurant, UUID invitation) {
        return first("SELECT * FROM staff_invitations WHERE restaurant_id=? AND id=? FOR UPDATE", restaurant, invitation);
    }

    Optional<Invitation> lockToken(String digest) {
        return first("SELECT * FROM staff_invitations WHERE token_hash=? FOR UPDATE", digest);
    }

    View read(UUID invitation) {
        return first("SELECT * FROM staff_invitations WHERE id=?", invitation).orElseThrow().view();
    }

    RestaurantDtos.Page<View> list(UUID restaurant, RestaurantDtos.Window window) {
        long total = jdbc.queryForObject("SELECT count(*) FROM staff_invitations WHERE restaurant_id=?",
                Long.class, restaurant);
        var rows = jdbc.query("""
                SELECT * FROM staff_invitations WHERE restaurant_id=?
                ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?
                """, (row, index) -> map(row).view(), restaurant, window.size(), window.offset());
        return new RestaurantDtos.Page<>(rows, window.page(), window.size(), total);
    }

    void create(UUID id, UUID restaurant, UUID inviter, Create input, String digest, UUID deliveryId,
                Instant now, Instant expires, UUID requiredMembershipUser) {
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO staff_invitations(id,restaurant_id,email,invited_by,role,branch_ids,token_hash,
                        state,delivery_state,delivery_id,generation,created_at,expires_at,required_membership_user)
                    VALUES (?,?,?,?,?,?,?,'PENDING','PENDING',?,1,?,?,?)
                    """);
            statement.setObject(1, id);
            statement.setObject(2, restaurant);
            statement.setString(3, input.email());
            statement.setObject(4, inviter);
            statement.setString(5, input.role().name());
            statement.setArray(6, connection.createArrayOf("uuid", input.branchIds().stream().distinct().toArray()));
            statement.setString(7, digest);
            statement.setObject(8, deliveryId);
            statement.setTimestamp(9, Timestamp.from(now));
            statement.setTimestamp(10, Timestamp.from(expires));
            statement.setObject(11, requiredMembershipUser);
            return statement;
        });
    }

    void rotate(UUID id, UUID inviter, String digest, UUID deliveryId, Instant expires) {
        jdbc.update("""
                UPDATE staff_invitations SET invited_by=?,token_hash=?,delivery_id=?,expires_at=?,
                    state='PENDING',delivery_state='PENDING',generation=generation+1
                WHERE id=?
                """, inviter, digest, deliveryId, Timestamp.from(expires), id);
    }

    void updateState(UUID id, State state) {
        jdbc.update("UPDATE staff_invitations SET state=? WHERE id=?", state.name(), id);
    }

    void accepted(UUID invitation, UUID user, Instant now) {
        jdbc.update("UPDATE staff_invitations SET state='ACCEPTED',accepted_by=?,accepted_at=? WHERE id=?",
                user, Timestamp.from(now), invitation);
    }

    void recordDelivery(UUID invite, long generation, DeliveryState state) {
        jdbc.update("UPDATE staff_invitations SET delivery_state=? WHERE id=? AND generation=?",
                state.name(), invite, generation);
    }

    void audit(UUID restaurant, UUID invitation, Long generation, UUID actor, UUID user, Event event, Instant now) {
        jdbc.update("""
                INSERT INTO staff_invitation_audit(id,restaurant_id,invitation_id,generation,actor_id,
                    affected_user_id,event,occurred_at)
                VALUES (?,?,?,?,?,?,?,?)
                """, UUID.randomUUID(), restaurant, invitation, generation, actor, user, event.name(), Timestamp.from(now));
    }

    List<Invitation> lockExpiring(Instant now) {
        return jdbc.query("""
                SELECT * FROM staff_invitations WHERE state='PENDING' AND expires_at<=?
                ORDER BY expires_at,id LIMIT 100 FOR UPDATE SKIP LOCKED
                """, (row, index) -> map(row), Timestamp.from(now));
    }

    List<Account> lockAccounts(UUID recipient, UUID inviter) {
        return jdbc.query("""
                SELECT id,email,status,email_verification_epoch FROM users
                WHERE id IN (?,?) ORDER BY id FOR UPDATE
                """, (row, index) -> new Account(row.getObject("id", UUID.class), row.getString("email"),
                "ACTIVE".equals(row.getString("status")), row.getLong("email_verification_epoch")), recipient, inviter);
    }

    boolean canInvite(UUID restaurant, UUID inviter) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM users u WHERE u.id=? AND u.status='ACTIVE' AND (
                        EXISTS (SELECT 1 FROM user_roles a WHERE a.user_id=u.id AND a.role_name='ADMIN')
                        OR EXISTS (SELECT 1 FROM restaurant_memberships m JOIN user_roles r ON r.user_id=m.user_id
                                   WHERE m.user_id=u.id AND m.restaurant_id=? AND m.membership_type='OWNER'
                                     AND r.role_name='RESTAURANT_OWNER')
                    )
                )
                """, Boolean.class, inviter, restaurant));
    }

    boolean validScope(UUID restaurant, List<UUID> uniqueBranches) {
        if (uniqueBranches.isEmpty()) return true;
        var ids = named.queryForList("""
                SELECT id FROM branches WHERE restaurant_id=:restaurant AND id IN (:branches) ORDER BY id
                """, Map.of("restaurant", restaurant, "branches", uniqueBranches), UUID.class);
        return ids.size() == uniqueBranches.size();
    }

    Optional<UUID> existingStaff(UUID restaurant, String email) {
        return jdbc.queryForList("""
                SELECT m.user_id FROM restaurant_memberships m JOIN users u ON u.id=m.user_id
                WHERE m.restaurant_id=? AND m.membership_type='STAFF' AND u.email=?
                """, UUID.class, restaurant, email).stream().findFirst();
    }

    Optional<String> lockMembership(UUID restaurant, UUID user) {
        return jdbc.queryForList("""
                SELECT membership_type FROM restaurant_memberships WHERE restaurant_id=? AND user_id=? FOR UPDATE
                """, String.class, restaurant, user).stream().findFirst();
    }

    void activateStaff(UUID restaurant, UUID user, long epoch, Instant now) {
        int changed = jdbc.update("""
                INSERT INTO restaurant_memberships(restaurant_id,user_id,membership_type,created_at,staff_verification_epoch)
                VALUES (?,?,'STAFF',?,?)
                ON CONFLICT (restaurant_id,user_id) DO UPDATE SET staff_verification_epoch=EXCLUDED.staff_verification_epoch
                WHERE restaurant_memberships.membership_type='STAFF'
                """, restaurant, user, Timestamp.from(now), epoch);
        if (changed != 1) throw RestaurantException.conflict();
    }

    void assignBranch(UUID restaurant, UUID branch, UUID user, UUID inviter, Instant now) {
        jdbc.update("""
                INSERT INTO branch_staff_assignments(branch_id,restaurant_id,user_id,assigned_by,created_at)
                VALUES (?,?,?,?,?) ON CONFLICT (branch_id,user_id) DO NOTHING
                """, branch, restaurant, user, inviter, Timestamp.from(now));
    }

    boolean verifiedStaff(UUID restaurant, UUID user) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM verified_restaurant_staff WHERE restaurant_id=? AND user_id=?)
                """, Boolean.class, restaurant, user));
    }

    boolean hasVerifiedStaffAccess(UUID user) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM verified_restaurant_staff WHERE user_id=?)
                """, Boolean.class, user));
    }

    void invalidateSessions(UUID user) {
        jdbc.update("UPDATE users SET auth_version=auth_version+1 WHERE id=?", user);
    }

    void verifyEmail(UUID user, Instant now, boolean invalidate) {
        jdbc.update("""
                UPDATE users SET email_verified_at=COALESCE(email_verified_at, ?),auth_version=auth_version+?
                WHERE id=?
                """, Timestamp.from(now), invalidate ? 1 : 0, user);
    }

    private Optional<Invitation> first(String sql, Object... values) {
        return jdbc.query(sql, (row, index) -> map(row), values).stream().findFirst();
    }

    private Invitation map(ResultSet row) throws SQLException {
        var array = row.getArray("branch_ids");
        try {
            var branches = Arrays.stream((Object[]) array.getArray()).map(value -> UUID.fromString(value.toString())).toList();
            var view = new View(row.getObject("id", UUID.class), row.getObject("restaurant_id", UUID.class),
                    row.getString("email"), Role.valueOf(row.getString("role")), branches,
                    State.valueOf(row.getString("state")), DeliveryState.valueOf(row.getString("delivery_state")),
                    row.getTimestamp("created_at").toInstant(), row.getTimestamp("expires_at").toInstant());
            return new Invitation(view, row.getObject("invited_by", UUID.class), row.getObject("delivery_id", UUID.class),
                    row.getLong("generation"), row.getObject("required_membership_user", UUID.class),
                    row.getObject("accepted_by", UUID.class));
        } finally {
            array.free();
        }
    }
}
