package com.tayyar.admin;

import static com.tayyar.admin.AdminDtos.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Repository
class AdminAuditWriter {
    private final JdbcTemplate jdbc;

    AdminAuditWriter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void record(UUID actor, AdminAction action, AdminTarget targetType, UUID target, String reason,
            String before, String after, Instant now) {
        jdbc.update("""
                INSERT INTO admin_audit_log(id,actor_id,action_type,target_entity_type,target_entity_id,
                    reason,before_state,after_state,occurred_at) VALUES (?,?,?,?,?,?,?,?,?)
                """, UUID.randomUUID(), actor, action.name(), targetType.name(), target, reason,
                before, after, Timestamp.from(now));
    }

    boolean previouslyCancelled(UUID order, UUID actor, String reason) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM admin_audit_log
                    WHERE action_type='ORDER_CANCELLED' AND target_entity_type='ORDER'
                    AND target_entity_id=? AND actor_id=? AND reason=?)
                """, Boolean.class, order, actor, reason));
    }
}
