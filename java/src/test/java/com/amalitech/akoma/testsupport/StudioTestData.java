package com.amalitech.akoma.testsupport;

import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.member.Member;
import com.amalitech.akoma.member.MemberDao;
import com.amalitech.akoma.member.NewMember;
import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

/**
 * Creates the members and sessions a test needs, and deletes everything it created afterwards,
 * so every test starts from the seeded data and leaves it unchanged.
 */
public final class StudioTestData {

    /** Test sessions sit in 2030, far from the February 2025 data the five answers use. */
    private static final LocalDateTime FIRST_TEST_SESSION = LocalDateTime.of(2030, 1, 1, 6, 0);
    private static final String LATEST_TEST_SESSION_START =
            "SELECT max(starts_at) FROM class_session WHERE starts_at >= ?";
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
    private static final String DELETE_AUDIT = """
            DELETE FROM booking_audit WHERE booking_id IN (
                SELECT booking_id FROM booking
                WHERE session_id = ANY (?) OR member_id = ANY (?))""";
    private static final String DELETE_WAITLIST =
            "DELETE FROM waitlist_entry WHERE session_id = ANY (?) OR member_id = ANY (?)";
    private static final String DELETE_BOOKINGS =
            "DELETE FROM booking WHERE session_id = ANY (?) OR member_id = ANY (?)";
    private static final String DELETE_SESSIONS =
            "DELETE FROM class_session WHERE session_id = ANY (?)";
    private static final String DELETE_MEMBERS = "DELETE FROM member WHERE member_id = ANY (?)";

    private final DataSource dataSource;
    private final MemberDao members;
    private final List<Long> createdMembers = new ArrayList<>();
    private final List<Long> createdSessions = new ArrayList<>();

    public StudioTestData(DataSource dataSource) {
        this.dataSource = dataSource;
        this.members = new MemberDao(dataSource);
    }

    public Member newMember(String fullName) throws BusinessRuleException {
        String uniqueEmail = "test." + UUID.randomUUID() + "@example.com";
        Member member = members.create(new NewMember(fullName, uniqueEmail, null,
                LocalDate.now()));
        deleteAfterTest(member);
        return member;
    }

    /** For a member a test creates itself, so it is still removed afterwards. */
    public void deleteAfterTest(Member member) {
        createdMembers.add(member.memberId());
    }

    public long newSession(int capacity) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement insert = connection.prepareStatement(INSERT_SESSION)) {
            insert.setTimestamp(1, Timestamp.valueOf(nextTestSessionStart(connection)));
            insert.setInt(2, capacity);
            try (ResultSet created = insert.executeQuery()) {
                created.next();
                long sessionId = created.getLong(1);
                createdSessions.add(sessionId);
                return sessionId;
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

    /**
     * Removes every row the test created, children before parents so no foreign key points at a
     * deleted row, in one transaction, leaving the seeded data untouched.
     */
    public void deleteEverythingCreated() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            Array sessions = connection.createArrayOf("bigint", createdSessions.toArray());
            Array testMembers = connection.createArrayOf("bigint", createdMembers.toArray());
            try {
                delete(connection, DELETE_AUDIT, sessions, testMembers);
                delete(connection, DELETE_WAITLIST, sessions, testMembers);
                delete(connection, DELETE_BOOKINGS, sessions, testMembers);
                delete(connection, DELETE_SESSIONS, sessions);
                delete(connection, DELETE_MEMBERS, testMembers);
                connection.commit();
            } catch (SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private static void delete(Connection connection, String sql, Array... ids)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int position = 0; position < ids.length; position++) {
                statement.setArray(position + 1, ids[position]);
            }
            statement.executeUpdate();
        }
    }

    /**
     * One minute after the latest test session, or the first test slot when there is none, so
     * the trainer is never double-booked and the time doesn't depend on the clock.
     */
    private static LocalDateTime nextTestSessionStart(Connection connection)
            throws SQLException {
        try (PreparedStatement latest = connection.prepareStatement(LATEST_TEST_SESSION_START)) {
            latest.setTimestamp(1, Timestamp.valueOf(FIRST_TEST_SESSION));
            try (ResultSet result = latest.executeQuery()) {
                result.next();
                Timestamp latestStart = result.getTimestamp(1);
                return latestStart == null ? FIRST_TEST_SESSION
                        : latestStart.toLocalDateTime().plusMinutes(1);
            }
        }
    }
}
