package com.tayyar.retention;

import com.tayyar.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RetentionDesignIT extends PostgresIntegrationTest {
    private static final String WORKER = "retention_fixture_worker";
    private static final String HOLDS = "retention_fixture_holds";
    private static final String RESTORE = "retention_fixture_restore";
    private static final String PUBLISHER = "retention_fixture_publisher";
    private static final String MONITOR = "retention_fixture_monitor";

    private final DriverManagerDataSource database = new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    private final JdbcTemplate fixture = new JdbcTemplate(database);
    private final String schema = "retention_test_" + UUID.randomUUID().toString().replace("-", "");

    @BeforeAll
    static void createFixtureRoles() {
        var admin = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        for (String role : List.of("retention_fixture_owner", WORKER, HOLDS, RESTORE, PUBLISHER, MONITOR)) {
            admin.execute("CREATE ROLE " + role + " NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT");
        }
    }

    @BeforeEach
    void installIsolatedModel() throws Exception {
        var resource = new ClassPathResource("retention/retention-design.sql");
        String script = resource.getContentAsString(StandardCharsets.UTF_8);
        try (var connection = database.getConnection(); var statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            statement.execute(sql(script));
            connection.commit();
        }
        policy(1, 180, 2, "-1 day");
    }

    @Test
    void dryRunPaginatesTiedDatesAndExcludesHeldYoungAndOpenRecords() {
        var first = address(1, 250);
        var second = address(2, 250);
        address(3, 250);
        address(4, 45);
        address(5, null);
        hold(UUID.randomUUID(), first, "LEGAL", false);
        var overlapping = UUID.randomUUID();
        hold(overlapping, first, "OPERATIONAL", false);
        hold(overlapping, first, null, true);
        var operational = UUID.randomUUID();
        hold(operational, second, "OPERATIONAL", false);
        hold(operational, second, null, true);

        var run = run("DRY_RUN", 1);
        assertThat(batch(run, 1)).containsEntry("scanned", 2).containsEntry("held", 1)
                .containsEntry("eligible", 1).containsEntry("eligible_under_90_days_past_cutoff", 1)
                .containsEntry("finished", false);
        var last = batch(run, 2);
        assertThat(last).containsEntry("scanned", 1).containsEntry("eligible", 1)
                .containsEntry("archived", 0).containsEntry("redacted", 0).containsEntry("finished", true);
        assertThat(batch(run, 2)).isEqualTo(last);
        assertThatThrownBy(() -> batch(run, 3)).hasMessageContaining("batch is out of sequence");
        assertThat(count("order_address WHERE private_detail IS NOT NULL")).isEqualTo(5);
        assertThat(count("archive_copy")).isZero();
        assertThat(count("suppression")).isZero();
        assertThat(last.keySet()).doesNotContain("after_id", "private_detail", "order_id");
        assertThat(count("hold WHERE released_at IS NOT NULL AND release_case_id IS NOT NULL")).isEqualTo(2);
    }

    @Test
    void flagsAndIndependentDatabaseRolesDenyOperationsByDefault() {
        address(1, 250);
        var archive = run("ARCHIVE_COPY", 1);
        var redaction = run("REDACT", 1);
        assertThatThrownBy(() -> batch(archive, 1)).hasMessageContaining("retention action is disabled");
        assertThatThrownBy(() -> batch(redaction, 1)).hasMessageContaining("retention action is disabled");
        assertThatThrownBy(() -> replayRestore(1)).hasMessageContaining("restore suppression is disabled");
        assertThat(restoreReady()).isFalse();

        denied(WORKER, "SELECT private_detail FROM retention_fixture.order_address");
        denied(WORKER, "UPDATE retention_fixture.controls SET redaction_enabled = true");
        denied(WORKER, "UPDATE retention_fixture.policy SET keep_days = 1");
        denied(WORKER, "SELECT retention_fixture.publish_policy(2, now(), 1, 1)");
        denied(WORKER, "DELETE FROM retention_fixture.suppression");
        denied(WORKER, "SELECT retention_fixture.set_hold(gen_random_uuid(), gen_random_uuid(), 'LEGAL', gen_random_uuid(), false)");
        denied(WORKER, "SELECT retention_fixture.restore_ready()");
        denied(HOLDS, "SELECT retention_fixture.process_batch(gen_random_uuid(), 1)");
        denied(RESTORE, "UPDATE retention_fixture.restore_checkpoint SET receipt_ledger_verified = true");
        denied(MONITOR, "SELECT private_detail FROM retention_fixture.order_address");
        denied("tayyar_app", "SELECT retention_fixture.restore_ready()");
    }

    @Test
    void policyChangesKeepExistingDryRunPinnedAndStopPendingMutations() {
        address(1, 350);
        address(2, 220);
        address(3, 45);
        var preview = run("DRY_RUN", 1);
        var mutation = run("ARCHIVE_COPY", 1);
        enable("archive_enabled");
        policy(2, 30, 1, "1 day");
        assertThatThrownBy(() -> run("DRY_RUN", 2)).hasMessageContaining("policy version is not current");
        policy(3, 30, 1, "-1 hour");

        assertThat(batch(preview, 1)).containsEntry("scanned", 2).containsEntry("finished", true)
                .containsEntry("eligible_90_days_or_more_past_cutoff", 1);
        assertThatThrownBy(() -> batch(mutation, 1)).hasMessageContaining("policy changed");
        var newPreview = run("DRY_RUN", 3);
        assertThat(batch(newPreview, 1)).containsEntry("scanned", 1).containsEntry("finished", false);
        assertThat(batch(newPreview, 2)).containsEntry("scanned", 1).containsEntry("finished", false);
        assertThat(batch(newPreview, 3)).containsEntry("scanned", 1).containsEntry("finished", true);
    }

    @Test
    void policyPublicationCannotOverlapAWriteBatchAndGateClosurePreservesProgress() throws Exception {
        address(1, 250);
        address(2, 250);
        address(3, 250);
        enable("archive_enabled");
        var run = run("ARCHIVE_COPY", 1);
        try (var connection = connectAs(WORKER)) {
            connection.setAutoCommit(false);
            var result = jdbc(connection).queryForMap(sql("SELECT * FROM retention_fixture.process_batch(?, 1)"), run);
            assertThat(result).containsEntry("archived", 2).containsEntry("finished", false);
            assertThatThrownBy(() -> policy(2, 90, 1, "-1 hour")).isInstanceOfSatisfying(DataAccessException.class,
                    error -> assertThat(((SQLException) error.getMostSpecificCause()).getSQLState()).isEqualTo("55P03"));
            connection.commit();
        }
        execute("UPDATE retention_fixture.controls SET archive_enabled=false");
        assertThatThrownBy(() -> batch(run, 2)).hasMessageContaining("retention action is disabled");
        assertThat(count("archive_copy")).isEqualTo(2);
        enable("archive_enabled");
        assertThat(batch(run, 2)).containsEntry("archived", 1).containsEntry("finished", true);
        assertThat(count("archive_copy")).isEqualTo(3);
    }

    @Test
    void archiveCorruptionRollsBackRedactionAndAuditedRetryIsExactlyOnce() {
        address(1, 250);
        var second = address(2, 250);
        enable("archive_enabled");
        enable("redaction_enabled");
        assertThat(batch(run("ARCHIVE_COPY", 1), 1)).containsEntry("archived", 2);
        assertThat(count("archive_copy WHERE convert_from(payload, 'UTF8') LIKE '%sensitive%' ")).isZero();
        var run = run("REDACT", 1);
        byte[] payload = fixture.queryForObject(sql("SELECT payload FROM retention_fixture.archive_copy WHERE order_id=?"),
                byte[].class, second);
        execute("UPDATE retention_fixture.archive_copy SET payload=convert_to('wrong', 'UTF8') WHERE order_id=?", second);
        assertThatThrownBy(() -> batch(run, 1)).hasMessageContaining("archive verification failed");
        assertThat(count("suppression")).isZero();
        assertThat(count("batch_result JOIN retention_fixture.run ON run_id=id WHERE action='REDACT'")).isZero();
        assertThat(count("order_address WHERE private_detail IS NOT NULL")).isEqualTo(2);

        as(WORKER, jdbc -> jdbc.queryForList(sql("SELECT retention_fixture.record_failure(?, 1, 'INTEGRITY')"), run));
        execute("UPDATE retention_fixture.archive_copy SET payload=? WHERE order_id=?", payload, second);
        var result = batch(run, 1);
        assertThat(result).containsEntry("redacted", 2).containsEntry("actor", WORKER);
        assertThat(batch(run, 1)).isEqualTo(result);
        assertThat(count("order_address WHERE private_detail IS NULL AND locality='Synthetic locality'" )).isEqualTo(2);
        assertThat(count("suppression WHERE actor='retention_fixture_worker' AND policy_version=1 AND sequence IN (1,2)" )).isEqualTo(2);
        assertThat(count("batch_failure WHERE reason='INTEGRITY' AND actor='retention_fixture_worker'" )).isEqualTo(1);
        var progress = as(MONITOR, jdbc -> jdbc.queryForMap(sql("SELECT * FROM retention_fixture.run_monitor WHERE run_id=?"), run));
        assertThat(progress).containsEntry("finished", true).containsEntry("redacted", 2L).containsEntry("failures", 1L);
    }

    @Test
    void concurrentHoldBlocksWorkerAndFreshRunAfterReleaseRechecksEligibility() throws Exception {
        var order = address(1, 250);
        enable("archive_enabled");
        enable("redaction_enabled");
        batch(run("ARCHIVE_COPY", 1), 1);
        var run = run("REDACT", 1);
        var holdId = UUID.randomUUID();
        try (var connection = connectAs(HOLDS)) {
            connection.setAutoCommit(false);
            queryHold(jdbc(connection), holdId, order, "LEGAL", false);
            assertThatThrownBy(() -> batch(run, 1)).isInstanceOfSatisfying(DataAccessException.class, error ->
                    assertThat(((SQLException) error.getMostSpecificCause()).getSQLState()).isEqualTo("55P03"));
            connection.commit();
        }
        assertThat(batch(run, 1)).containsEntry("held", 1).containsEntry("redacted", 0);
        hold(holdId, order, null, true);
        assertThat(batch(run("REDACT", 1), 1)).containsEntry("redacted", 1);
        assertThat(count("hold WHERE released_by='retention_fixture_holds' AND release_case_id IS NOT NULL")).isEqualTo(1);
    }

    @Test
    void restoreRemainsIsolatedThroughGapsHoldsAndCheckoutLedgerVerification() {
        var first = address(1, 250);
        var second = address(2, 250);
        execute("INSERT INTO retention_fixture.restored_address SELECT id, locality, private_detail FROM retention_fixture.order_address");
        enable("archive_enabled");
        enable("redaction_enabled");
        batch(run("ARCHIVE_COPY", 1), 1);
        batch(run("REDACT", 1), 1);

        execute("INSERT INTO retention_fixture.restore_checkpoint (required_through) VALUES (2)");
        enable("restore_enabled");
        assertThatThrownBy(() -> replayRestore(1)).hasMessageContaining("control snapshot is unverified");
        execute("UPDATE retention_fixture.restore_checkpoint SET control_snapshot_verified=true");
        importRestoreEvent(1);
        assertThatThrownBy(() -> replayRestore(2)).hasMessageContaining("restore ledger has a gap");
        assertThat(count("restored_address WHERE private_detail IS NOT NULL")).isEqualTo(2);
        assertThat(replayRestore(1)).isEqualTo(1);
        assertThat(restoreReady()).isFalse();

        importRestoreEvent(2);
        var holdId = UUID.randomUUID();
        hold(holdId, second, "OPERATIONAL", false);
        assertThatThrownBy(() -> replayRestore(1)).hasMessageContaining("conflicts with an active hold");
        assertThat(count("restored_address WHERE id='" + first + "' AND private_detail IS NULL")).isEqualTo(1);
        hold(holdId, second, null, true);
        assertThat(replayRestore(1)).isEqualTo(1);
        assertThat(restoreReady()).isFalse();
        execute("UPDATE retention_fixture.restore_checkpoint SET receipt_ledger_verified=true");
        assertThat(restoreReady()).isTrue();
        assertThat(replayRestore(1)).isZero();
        assertThat(count("restored_address WHERE private_detail IS NULL AND locality='Synthetic locality'")).isEqualTo(2);
        assertThat(count("restore_result WHERE actor='retention_fixture_restore'")).isEqualTo(2);
    }

    private void policy(int version, int days, int size, String offset) {
        as(PUBLISHER, jdbc -> jdbc.queryForList(sql("SELECT retention_fixture.publish_policy(?, statement_timestamp() + ?::interval, ?, ?)"),
                version, offset, days, size));
    }

    private UUID address(int suffix, Integer days) {
        var key = new UUID(0, suffix);
        execute("INSERT INTO retention_fixture.order_address (id, closed_at, locality, private_detail) "
                        + "VALUES (?, date_trunc('day', statement_timestamp()) - make_interval(days => ?), "
                        + "'Synthetic locality', '{\"street\":\"sensitive fixture\"}')", key, days);
        return key;
    }

    private void enable(String column) {
        execute("UPDATE retention_fixture.controls SET " + column + "=true");
    }

    private UUID run(String action, int version) {
        var id = UUID.randomUUID();
        as(WORKER, jdbc -> jdbc.queryForList(sql("SELECT retention_fixture.begin_run(?, ?, ?)"), id, action, version));
        return id;
    }

    private Map<String, Object> batch(UUID run, int number) {
        return as(WORKER, jdbc -> jdbc.queryForMap(sql("SELECT * FROM retention_fixture.process_batch(?, ?)"), run, number));
    }

    private void hold(UUID id, UUID order, String kind, boolean release) {
        as(HOLDS, jdbc -> queryHold(jdbc, id, order, kind, release));
    }

    private List<Map<String, Object>> queryHold(JdbcTemplate jdbc, UUID id, UUID order, String kind, boolean release) {
        return jdbc.queryForList(sql("SELECT retention_fixture.set_hold(?, ?, ?, ?, ?)"),
                id, order, kind, UUID.randomUUID(), release);
    }

    private void importRestoreEvent(int position) {
        execute("INSERT INTO retention_fixture.restore_event SELECT sequence, order_id FROM retention_fixture.suppression WHERE sequence=?",
                position);
    }

    private int replayRestore(int limit) {
        return as(RESTORE, jdbc -> jdbc.queryForObject(sql("SELECT retention_fixture.replay_restore(?)"), Integer.class, limit));
    }

    private boolean restoreReady() {
        return as(RESTORE, jdbc -> jdbc.queryForObject(sql("SELECT retention_fixture.restore_ready()"), Boolean.class));
    }

    private void denied(String role, String statement) {
        assertThatThrownBy(() -> as(role, jdbc -> { jdbc.execute(sql(statement)); return null; }))
                .isInstanceOfSatisfying(DataAccessException.class, error ->
                        assertThat(((SQLException) error.getMostSpecificCause()).getSQLState()).isEqualTo("42501"));
    }

    private void execute(String statement, Object... parameters) {
        fixture.update(sql(statement), parameters);
    }

    private int count(String tableAndPredicate) {
        return fixture.queryForObject(sql("SELECT count(*) FROM retention_fixture." + tableAndPredicate), Integer.class);
    }

    private String sql(String statement) {
        return statement.replace("retention_fixture.", schema + ".")
                .replace("SCHEMA retention_fixture ", "SCHEMA " + schema + " ");
    }

    private <T> T as(String role, Function<JdbcTemplate, T> query) {
        try (var connection = connectAs(role)) {
            return query.apply(jdbc(connection));
        } catch (SQLException error) {
            throw new IllegalStateException(error);
        }
    }

    private Connection connectAs(String role) throws SQLException {
        var connection = database.getConnection();
        try (var statement = connection.createStatement()) {
            statement.execute("SET SESSION AUTHORIZATION " + role);
            statement.execute("SET lock_timeout = '2s'; SET statement_timeout = '15s'");
            return connection;
        } catch (SQLException error) {
            connection.close();
            throw error;
        }
    }

    private JdbcTemplate jdbc(Connection connection) {
        return new JdbcTemplate(new SingleConnectionDataSource(connection, true));
    }
}
