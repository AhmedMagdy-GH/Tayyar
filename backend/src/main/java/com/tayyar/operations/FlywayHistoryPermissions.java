package com.tayyar.operations;

import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.sql.SQLException;

@Component
@ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "true")
class FlywayHistoryPermissions implements Callback {
    private static final String WRITE_PRIVILEGES = "INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER";
    private final String runtimeRole;

    FlywayHistoryPermissions(@Value("${spring.datasource.username}") String runtimeRole) {
        this.runtimeRole = runtimeRole;
    }

    @Override
    public boolean supports(Event event, Context context) {
        return event == Event.AFTER_MIGRATE;
    }

    @Override
    public boolean canHandleInTransaction(Event event, Context context) {
        return true;
    }

    @Override
    public String getCallbackName() {
        return "restrict-application-flyway-history";
    }

    @Override
    public void handle(Event event, Context context) {
        var connection = context.getConnection();
        try (var ddl = connection.createStatement()) {
            var schema = context.getConfiguration().getDefaultSchema();
            if (schema == null) schema = connection.getSchema();
            String history = ddl.enquoteIdentifier(schema, true) + "."
                    + ddl.enquoteIdentifier(context.getConfiguration().getTable(), true);

            try (var check = connection.prepareStatement("SELECT pg_has_role(?, current_user, 'MEMBER')")) {
                check.setString(1, runtimeRole);
                try (var row = check.executeQuery()) {
                    if (row.next() && row.getBoolean(1))
                        throw new FlywayException("The application runtime role must be separate from the Flyway owner");
                }
            }

            ddl.execute("REVOKE " + WRITE_PRIVILEGES + " ON TABLE " + history
                    + " FROM " + ddl.enquoteIdentifier(runtimeRole, true));
            try (var check = connection.prepareStatement("SELECT has_table_privilege(?, ?, ?)")) {
                check.setString(1, runtimeRole);
                check.setString(2, history);
                check.setString(3, WRITE_PRIVILEGES);
                try (var row = check.executeQuery()) {
                    if (!row.next() || row.getBoolean(1))
                        throw new FlywayException("The application runtime role still inherits Flyway history write privileges");
                }
            }
        } catch (SQLException error) {
            throw new FlywayException("Could not verify Flyway history permissions", error);
        }
    }
}
