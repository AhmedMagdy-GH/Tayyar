-- Executable design fixture for RetentionDesignIT. This is not a Flyway migration.
CREATE SCHEMA retention_fixture AUTHORIZATION retention_fixture_owner;
SET LOCAL ROLE retention_fixture_owner;

CREATE TABLE retention_fixture.policy (
    version integer PRIMARY KEY CHECK (version > 0),
    effective_at timestamptz NOT NULL,
    approved_by text NOT NULL CHECK (btrim(approved_by) <> ''),
    keep_days integer NOT NULL CHECK (keep_days > 0),
    batch_size integer NOT NULL CHECK (batch_size BETWEEN 1 AND 250)
);

CREATE TABLE retention_fixture.controls (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    archive_enabled boolean NOT NULL DEFAULT false,
    redaction_enabled boolean NOT NULL DEFAULT false,
    restore_enabled boolean NOT NULL DEFAULT false
);
INSERT INTO retention_fixture.controls DEFAULT VALUES;

CREATE TABLE retention_fixture.order_address (
    id uuid PRIMARY KEY,
    closed_at timestamptz,
    locality text NOT NULL,
    private_detail jsonb,
    redacted_at timestamptz,
    CHECK ((private_detail IS NULL) = (redacted_at IS NOT NULL))
);
CREATE INDEX order_address_scan ON retention_fixture.order_address (closed_at, id) WHERE closed_at IS NOT NULL;

CREATE TABLE retention_fixture.hold (
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL REFERENCES retention_fixture.order_address(id),
    kind text NOT NULL CHECK (kind IN ('LEGAL', 'OPERATIONAL')),
    case_id uuid NOT NULL,
    placed_by name NOT NULL,
    placed_at timestamptz NOT NULL,
    released_by name,
    released_at timestamptz,
    release_case_id uuid,
    CHECK (num_nonnulls(released_by, released_at, release_case_id) IN (0, 3))
);
CREATE INDEX active_hold ON retention_fixture.hold (order_id) WHERE released_at IS NULL;

CREATE TABLE retention_fixture.archive_copy (
    order_id uuid PRIMARY KEY REFERENCES retention_fixture.order_address(id),
    format_version integer NOT NULL CHECK (format_version = 1),
    row_count integer NOT NULL CHECK (row_count = 1),
    payload bytea NOT NULL,
    expected_digest bytea NOT NULL CHECK (octet_length(expected_digest) = 32),
    verified_at timestamptz NOT NULL
);

CREATE TABLE retention_fixture.suppression (
    sequence bigint PRIMARY KEY CHECK (sequence > 0),
    order_id uuid NOT NULL UNIQUE REFERENCES retention_fixture.order_address(id),
    policy_version integer NOT NULL REFERENCES retention_fixture.policy(version),
    actor name NOT NULL,
    run_id uuid NOT NULL,
    recorded_at timestamptz NOT NULL
);
CREATE TABLE retention_fixture.suppression_tail (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    last_sequence bigint NOT NULL DEFAULT 0 CHECK (last_sequence >= 0)
);
INSERT INTO retention_fixture.suppression_tail DEFAULT VALUES;

CREATE TABLE retention_fixture.run (
    id uuid PRIMARY KEY,
    action text NOT NULL CHECK (action IN ('DRY_RUN', 'ARCHIVE_COPY', 'REDACT')),
    policy_version integer NOT NULL REFERENCES retention_fixture.policy(version),
    started_at timestamptz NOT NULL,
    actor name NOT NULL,
    next_batch integer NOT NULL DEFAULT 1,
    after_closed_at timestamptz,
    after_id uuid,
    finished boolean NOT NULL DEFAULT false
);
ALTER TABLE retention_fixture.suppression ADD FOREIGN KEY (run_id) REFERENCES retention_fixture.run(id);

CREATE TABLE retention_fixture.batch_result (
    run_id uuid REFERENCES retention_fixture.run(id),
    batch integer,
    actor name NOT NULL,
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    scanned integer NOT NULL DEFAULT 0,
    eligible integer NOT NULL DEFAULT 0,
    eligible_under_90_days_past_cutoff integer NOT NULL DEFAULT 0,
    eligible_90_days_or_more_past_cutoff integer NOT NULL DEFAULT 0,
    held integer NOT NULL DEFAULT 0,
    already_redacted integer NOT NULL DEFAULT 0,
    archived integer NOT NULL DEFAULT 0,
    redacted integer NOT NULL DEFAULT 0,
    finished boolean NOT NULL DEFAULT false,
    PRIMARY KEY (run_id, batch)
);

CREATE TABLE retention_fixture.batch_failure (
    run_id uuid NOT NULL REFERENCES retention_fixture.run(id),
    batch integer NOT NULL,
    actor name NOT NULL,
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    reason text NOT NULL CHECK (reason IN ('INTEGRITY', 'LOCK_TIMEOUT', 'STATEMENT_TIMEOUT', 'GATE_CLOSED', 'UNKNOWN'))
);

CREATE FUNCTION retention_fixture.publish_policy(p_version integer, p_effective timestamptz, p_keep_days integer, p_batch_size integer)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    -- Serialize policy publication with active write batches.
    PERFORM 1 FROM retention_fixture.controls FOR UPDATE NOWAIT;
    IF p_version <= COALESCE((SELECT max(version) FROM retention_fixture.policy), 0) THEN
        RAISE EXCEPTION 'policy versions must increase';
    END IF;
    INSERT INTO retention_fixture.policy VALUES (p_version, p_effective, session_user, p_keep_days, p_batch_size);
END
$$;

CREATE FUNCTION retention_fixture.set_hold(p_id uuid, p_order uuid, p_kind text, p_case uuid, p_release boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    IF p_release IS NULL THEN RAISE EXCEPTION 'hold action required'; END IF;
    PERFORM 1 FROM retention_fixture.order_address WHERE id = p_order FOR UPDATE NOWAIT;
    IF NOT FOUND THEN RAISE EXCEPTION 'order address missing'; END IF;
    IF p_release THEN
        UPDATE retention_fixture.hold SET released_at = clock_timestamp(), released_by = session_user,
            release_case_id = p_case
        WHERE id = p_id AND order_id = p_order AND released_at IS NULL;
        IF NOT FOUND THEN RAISE EXCEPTION 'active hold missing'; END IF;
    ELSE
        INSERT INTO retention_fixture.hold (id, order_id, kind, case_id, placed_by, placed_at)
        VALUES (p_id, p_order, p_kind, p_case, session_user, clock_timestamp());
    END IF;
END
$$;

CREATE FUNCTION retention_fixture.begin_run(p_id uuid, p_action text, p_version integer)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    INSERT INTO retention_fixture.run (id, action, policy_version, started_at, actor)
    SELECT p_id, p_action, version, statement_timestamp(), session_user
    FROM retention_fixture.policy
    WHERE version = (SELECT max(version) FROM retention_fixture.policy WHERE effective_at <= statement_timestamp())
        AND version = p_version;
    IF NOT FOUND THEN RAISE EXCEPTION 'policy version is not current'; END IF;
END
$$;

CREATE FUNCTION retention_fixture.verify_copy(p_id uuid, p_expected bytea)
RETURNS boolean LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp AS $$
    SELECT EXISTS (SELECT 1 FROM retention_fixture.archive_copy
        WHERE order_id = p_id AND format_version = 1 AND row_count = 1
          AND verified_at IS NOT NULL AND expected_digest = sha256(p_expected)
          AND octet_length(payload) = octet_length(p_expected) AND sha256(payload) = expected_digest)
$$;

CREATE FUNCTION retention_fixture.process_batch(p_run uuid, p_batch integer)
RETURNS retention_fixture.batch_result LANGUAGE plpgsql SECURITY DEFINER
SET search_path = pg_catalog, pg_temp SET timezone = 'UTC' AS $$
DECLARE
    job retention_fixture.run;
    settings retention_fixture.controls;
    policy retention_fixture.policy;
    item retention_fixture.order_address;
    result retention_fixture.batch_result;
    payload bytea;
BEGIN
    SELECT * INTO STRICT job FROM retention_fixture.run WHERE id = p_run FOR UPDATE NOWAIT;
    IF job.actor <> session_user THEN RAISE EXCEPTION 'run belongs to another operator'; END IF;
    SELECT * INTO result FROM retention_fixture.batch_result WHERE run_id = p_run AND batch = p_batch;
    IF FOUND THEN RETURN result; END IF;
    IF p_batch IS DISTINCT FROM job.next_batch OR job.finished THEN RAISE EXCEPTION 'batch is out of sequence'; END IF;

    SELECT * INTO STRICT settings FROM retention_fixture.controls FOR SHARE NOWAIT;
    IF (job.action = 'ARCHIVE_COPY' AND NOT settings.archive_enabled)
        OR (job.action = 'REDACT' AND NOT settings.redaction_enabled) THEN
        RAISE EXCEPTION 'retention action is disabled';
    END IF;
    IF job.action <> 'DRY_RUN' AND current_setting('transaction_isolation') <> 'read committed' THEN
        RAISE EXCEPTION 'retention writes require read committed isolation';
    END IF;
    SELECT * INTO STRICT policy FROM retention_fixture.policy WHERE version = job.policy_version;
    IF job.action <> 'DRY_RUN' AND policy.version <> (SELECT max(version) FROM retention_fixture.policy
        WHERE effective_at <= statement_timestamp()) THEN RAISE EXCEPTION 'policy changed'; END IF;

    INSERT INTO retention_fixture.batch_result (run_id, batch, actor) VALUES (p_run, p_batch, session_user)
    RETURNING * INTO result;
    result.finished := true;
    FOR item IN SELECT source.* FROM retention_fixture.order_address source
        WHERE source.closed_at <= job.started_at - make_interval(days => policy.keep_days)
          AND (job.after_id IS NULL OR (source.closed_at, source.id) > (job.after_closed_at, job.after_id))
        ORDER BY source.closed_at, source.id LIMIT policy.batch_size + 1
    LOOP
        IF result.scanned = policy.batch_size THEN result.finished := false; EXIT; END IF;
        result.scanned := result.scanned + 1;
        job.after_closed_at := item.closed_at;
        job.after_id := item.id;

        IF job.action <> 'DRY_RUN' THEN
            SELECT * INTO STRICT item FROM retention_fixture.order_address WHERE id = item.id FOR UPDATE NOWAIT;
            IF item.closed_at IS NULL OR item.closed_at > job.started_at - make_interval(days => policy.keep_days) THEN
                RAISE EXCEPTION 'candidate eligibility changed';
            END IF;
        END IF;
        IF EXISTS (SELECT 1 FROM retention_fixture.hold WHERE order_id = item.id AND released_at IS NULL) THEN
            result.held := result.held + 1;
            CONTINUE;
        END IF;
        IF item.redacted_at IS NOT NULL THEN
            result.already_redacted := result.already_redacted + 1;
            CONTINUE;
        END IF;
        result.eligible := result.eligible + 1;
        IF item.closed_at <= job.started_at - make_interval(days => policy.keep_days) - interval '90 days' THEN
            result.eligible_90_days_or_more_past_cutoff := result.eligible_90_days_or_more_past_cutoff + 1;
        ELSE
            result.eligible_under_90_days_past_cutoff := result.eligible_under_90_days_past_cutoff + 1;
        END IF;
        IF job.action = 'DRY_RUN' THEN CONTINUE; END IF;

        -- The simulated archive contains only minimized facts. It never receives private_detail.
        payload := convert_to(jsonb_build_object('id', item.id, 'closed_at', item.closed_at,
            'locality', item.locality)::text, 'UTF8');
        IF job.action = 'ARCHIVE_COPY' THEN
            INSERT INTO retention_fixture.archive_copy (order_id, format_version, row_count, payload,
                expected_digest, verified_at) VALUES (item.id, 1, 1, payload, sha256(payload), clock_timestamp())
            ON CONFLICT (order_id) DO NOTHING;
            IF FOUND THEN result.archived := result.archived + 1; END IF;
        END IF;
        IF NOT retention_fixture.verify_copy(item.id, payload) THEN
            RAISE EXCEPTION 'archive verification failed';
        END IF;
        IF job.action = 'REDACT' THEN
            UPDATE retention_fixture.order_address SET private_detail = NULL, redacted_at = clock_timestamp()
            WHERE id = item.id;
            -- The restore feed uses contiguous positions. Reserve them transactionally, not with a sequence.
            PERFORM 1 FROM retention_fixture.suppression_tail FOR UPDATE NOWAIT;
            WITH position AS (UPDATE retention_fixture.suppression_tail SET last_sequence = last_sequence + 1
                RETURNING last_sequence)
            INSERT INTO retention_fixture.suppression (sequence, order_id, policy_version, actor, run_id, recorded_at)
            SELECT last_sequence, item.id, policy.version, session_user, p_run, clock_timestamp() FROM position;
            result.redacted := result.redacted + 1;
        END IF;
    END LOOP;
    UPDATE retention_fixture.run SET after_closed_at = job.after_closed_at, after_id = job.after_id,
        next_batch = p_batch + 1, finished = result.finished WHERE id = p_run;
    UPDATE retention_fixture.batch_result SET scanned = result.scanned, eligible = result.eligible, held = result.held,
        eligible_under_90_days_past_cutoff = result.eligible_under_90_days_past_cutoff,
        eligible_90_days_or_more_past_cutoff = result.eligible_90_days_or_more_past_cutoff,
        already_redacted = result.already_redacted, archived = result.archived, redacted = result.redacted,
        finished = result.finished WHERE run_id = p_run AND batch = p_batch;
    RETURN result;
END
$$;

CREATE VIEW retention_fixture.run_monitor AS
SELECT r.id AS run_id, r.action, r.policy_version, r.started_at, r.finished, r.next_batch,
       COALESCE(metrics.scanned, 0) AS scanned, COALESCE(metrics.held, 0) AS held,
       COALESCE(metrics.archived, 0) AS archived, COALESCE(metrics.redacted, 0) AS redacted,
       (SELECT count(*) FROM retention_fixture.batch_failure f WHERE f.run_id = r.id) AS failures
FROM retention_fixture.run r
LEFT JOIN LATERAL (SELECT sum(b.scanned) AS scanned, sum(b.held) AS held,
    sum(b.archived) AS archived, sum(b.redacted) AS redacted
    FROM retention_fixture.batch_result b WHERE b.run_id = r.id) metrics ON true;

CREATE FUNCTION retention_fixture.record_failure(p_run uuid, p_batch integer, p_reason text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    INSERT INTO retention_fixture.batch_failure (run_id, batch, actor, reason)
    SELECT id, p_batch, session_user, p_reason FROM retention_fixture.run
    WHERE id = p_run AND actor = session_user AND next_batch = p_batch AND NOT finished FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'no pending batch to report'; END IF;
END
$$;

-- Inputs here simulate a snapshot and separately authenticated post-backup control records.
CREATE TABLE retention_fixture.restored_address (
    id uuid PRIMARY KEY,
    locality text NOT NULL,
    private_detail jsonb
);
CREATE TABLE retention_fixture.restore_event (sequence bigint PRIMARY KEY CHECK (sequence > 0), order_id uuid NOT NULL UNIQUE);
CREATE TABLE retention_fixture.restore_checkpoint (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    required_through bigint NOT NULL CHECK (required_through >= 0),
    applied_through bigint NOT NULL DEFAULT 0 CHECK (applied_through BETWEEN 0 AND required_through),
    control_snapshot_verified boolean NOT NULL DEFAULT false,
    receipt_ledger_verified boolean NOT NULL DEFAULT false
);
CREATE TABLE retention_fixture.restore_result (
    first_event bigint PRIMARY KEY,
    last_event bigint NOT NULL,
    actor name NOT NULL,
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE FUNCTION retention_fixture.restore_ready() RETURNS boolean
LANGUAGE sql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
    SELECT COALESCE((SELECT control_snapshot_verified AND receipt_ledger_verified AND required_through = applied_through
        FROM retention_fixture.restore_checkpoint), false)
$$;

CREATE FUNCTION retention_fixture.replay_restore(p_limit integer) RETURNS integer
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
DECLARE checkpoint retention_fixture.restore_checkpoint;
DECLARE event retention_fixture.restore_event;
DECLARE first_event bigint;
DECLARE replayed integer := 0;
BEGIN
    IF p_limit IS NULL OR p_limit NOT BETWEEN 1 AND 250 THEN RAISE EXCEPTION 'invalid restore batch size'; END IF;
    IF NOT (SELECT restore_enabled FROM retention_fixture.controls FOR SHARE NOWAIT) THEN
        RAISE EXCEPTION 'restore suppression is disabled';
    END IF;
    IF current_setting('transaction_isolation') <> 'read committed' THEN RAISE EXCEPTION 'restore requires read committed'; END IF;
    SELECT * INTO STRICT checkpoint FROM retention_fixture.restore_checkpoint FOR UPDATE NOWAIT;
    IF NOT checkpoint.control_snapshot_verified THEN RAISE EXCEPTION 'restore control snapshot is unverified'; END IF;
    first_event := checkpoint.applied_through + 1;
    FOR event IN SELECT * FROM retention_fixture.restore_event
        WHERE sequence BETWEEN first_event AND checkpoint.required_through ORDER BY sequence LIMIT p_limit
    LOOP
        IF event.sequence <> checkpoint.applied_through + 1 THEN RAISE EXCEPTION 'restore ledger has a gap'; END IF;
        PERFORM 1 FROM retention_fixture.order_address WHERE id = event.order_id FOR UPDATE NOWAIT;
        IF NOT FOUND THEN RAISE EXCEPTION 'current restore control record missing'; END IF;
        IF EXISTS (SELECT 1 FROM retention_fixture.hold WHERE order_id = event.order_id AND released_at IS NULL) THEN
            RAISE EXCEPTION 'restore suppression conflicts with an active hold';
        END IF;
        UPDATE retention_fixture.restored_address SET private_detail = NULL WHERE id = event.order_id;
        checkpoint.applied_through := event.sequence;
        replayed := replayed + 1;
    END LOOP;
    IF replayed < p_limit AND checkpoint.applied_through <> checkpoint.required_through THEN
        RAISE EXCEPTION 'restore ledger has a gap';
    END IF;
    IF replayed > 0 THEN
        UPDATE retention_fixture.restore_checkpoint SET applied_through = checkpoint.applied_through;
        INSERT INTO retention_fixture.restore_result (first_event, last_event, actor)
        VALUES (first_event, checkpoint.applied_through, session_user);
    END IF;
    RETURN replayed;
END
$$;

REVOKE ALL ON SCHEMA retention_fixture FROM PUBLIC;
REVOKE ALL ON ALL FUNCTIONS IN SCHEMA retention_fixture FROM PUBLIC;
GRANT USAGE ON SCHEMA retention_fixture TO retention_fixture_worker, retention_fixture_holds, retention_fixture_restore,
    retention_fixture_publisher, retention_fixture_monitor;
GRANT EXECUTE ON FUNCTION retention_fixture.begin_run(uuid, text, integer),
    retention_fixture.process_batch(uuid, integer), retention_fixture.record_failure(uuid, integer, text)
    TO retention_fixture_worker;
GRANT EXECUTE ON FUNCTION retention_fixture.set_hold(uuid, uuid, text, uuid, boolean) TO retention_fixture_holds;
GRANT EXECUTE ON FUNCTION retention_fixture.replay_restore(integer), retention_fixture.restore_ready() TO retention_fixture_restore;
GRANT EXECUTE ON FUNCTION retention_fixture.publish_policy(integer, timestamptz, integer, integer) TO retention_fixture_publisher;
GRANT SELECT ON retention_fixture.run_monitor TO retention_fixture_monitor;
