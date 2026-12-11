package com.amalitech.akoma.booking;

import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.member.Member;
import com.amalitech.akoma.member.MemberDao;
import com.amalitech.akoma.member.NewMember;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;

/** Creates fresh members and far-future sessions so each test starts from a known state. */
public final class StudioTestData {

    private static final LocalDateTime FIRST_TEST_SESSION = LocalDateTime.of(2030, 1, 1, 6, 0);
    private static final AtomicInteger SESSIONS_CREATED = new AtomicInteger();
    private static final String INSERT_SESSION = """
            INSERT INTO class_session (class_type_id, trainer_id, starts_at, capacity)
            SELECT ct.class_type_id, s.staff_id, ?, ?
            FROM class_type ct, staff s
            WHERE ct.name = 'Yoga' AND s.full_name = 'Comfort A.'
            RETURNING session_id""";
    private static final String RAISE_CAPACITY =
            "UPDATE class_session SET capacity = ? WHERE session_id = ?";
    private static final String COUNT_AUDIT = """
            SELECT count(*) FROM booking_audit
            WHERE booking_id = ? AND operation = ? AND changed_by = ?""";

    private final DataSource dataSource;
    private final MemberDao members;

    public StudioTestData(DataSource dataSource) {
        this.dataSource = dataSource;
        this.members = new MemberDao(dataSource);
    }

    public Member newMember(String fullName) throws BusinessRuleException {
        String uniqueEmail = "test." + UUID.randomUUID() + "@example.com";
        return members.create(new NewMember(fullName, uniqueEmail, null, LocalDate.now()));
    }

    /** Each session starts a minute after the last, so the trainer is never double-booked. */
    public long newSession(int capacity) throws SQLException {
        LocalDateTime startsAt = FIRST_TEST_SESSION.plusMinutes(
                SESSIONS_CREATED.incrementAndGet() + System.currentTimeMillis() % 1_000_000);
        try (Connection connection = dataSource.getConnection();
                PreparedStatement insert = connection.prepareStatement(INSERT_SESSION)) {
            insert.setTimestamp(1, Timestamp.valueOf(startsAt));
            insert.setInt(2, capacity);
            try (ResultSet created = insert.executeQuery()) {
                created.next();
                return created.getLong(1);
            }
        }
    }

    /** What the owner does in the database when a class can take more people. */
    public void raiseCapacity(long sessionId, int newCapacity) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement update = connection.prepareStatement(RAISE_CAPACITY)) {
            update.setInt(1, newCapacity);
            update.setLong(2, sessionId);
            update.executeUpdate();
        }
    }

    public long auditRows(long bookingId, String operation, long staffId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement count = connection.prepareStatement(COUNT_AUDIT)) {
            count.setLong(1, bookingId);
            count.setString(2, operation);
            count.setLong(3, staffId);
            try (ResultSet result = count.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }
}
