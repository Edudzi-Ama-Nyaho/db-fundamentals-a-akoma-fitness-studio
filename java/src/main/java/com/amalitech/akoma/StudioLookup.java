package com.amalitech.akoma;

import com.amalitech.akoma.database.DataAccessException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import javax.sql.DataSource;

/** Finds staff and session IDs by name and start time, so the demo has no hard-coded IDs. */
public class StudioLookup {

    private static final String STAFF_BY_NAME =
            "SELECT staff_id FROM staff WHERE full_name = ?";
    private static final String SESSION_BY_TYPE_AND_START = """
            SELECT cs.session_id
            FROM class_session cs
            JOIN class_type ct ON ct.class_type_id = cs.class_type_id
            WHERE ct.name = ? AND cs.starts_at = ?""";

    private final DataSource dataSource;

    public StudioLookup(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public long staffId(String fullName) {
        return findId(STAFF_BY_NAME, "Finding staff member " + fullName,
                statement -> statement.setString(1, fullName));
    }

    public long sessionId(String classType, LocalDateTime startsAt) {
        return findId(SESSION_BY_TYPE_AND_START,
                "Finding the " + classType + " session at " + startsAt, statement -> {
                    statement.setString(1, classType);
                    statement.setTimestamp(2, Timestamp.valueOf(startsAt));
                });
    }

    private long findId(String sql, String attempt, Parameters parameters) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parameters.bind(statement);
            try (ResultSet found = statement.executeQuery()) {
                if (!found.next()) {
                    throw new IllegalStateException(attempt
                            + " found nothing; load sql/02-seed.sql first");
                }
                return found.getLong(1);
            }
        } catch (SQLException failure) {
            throw new DataAccessException(attempt + " failed: " + failure.getMessage(), failure);
        }
    }

    /** Sets a statement's parameters, so every query here is parameterised. */
    @FunctionalInterface
    private interface Parameters {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
