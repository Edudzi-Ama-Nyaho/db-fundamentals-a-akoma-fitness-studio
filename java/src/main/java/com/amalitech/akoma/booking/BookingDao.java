package com.amalitech.akoma.booking;

import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DataAccessException;
import com.amalitech.akoma.database.SqlRefusals;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

/**
 * Books, reads, reinstates and cancels bookings, writing a booking_audit row in the same
 * transaction. Bookings are never physically deleted (the brief: history is never lost), so
 * cancelling is this entity's delete and reinstating is its update. A cancellation hands the
 * freed seat to the first member on the session's waitlist in the same transaction, and
 * fillFreeSeats does the same for every seat a capacity increase opens.
 */
public class BookingDao {

    // The SQL picks the lowest free seat, or capacity + 1 when none is free, and the database's
    // seat_within_capacity rule then refuses the booking. The Java code never decides whether a
    // class is full: the database does.
    private static final String INSERT_BOOKING = """
            INSERT INTO booking (member_id, session_id, session_capacity, seat_no)
            SELECT ?, cs.session_id, cs.capacity,
                   COALESCE((SELECT min(seat) FROM generate_series(1, cs.capacity) AS seat
                             WHERE NOT EXISTS (SELECT 1 FROM booking taken
                                               WHERE taken.session_id = cs.session_id
                                                 AND taken.status = 'booked'
                                                 AND taken.seat_no = seat)),
                            cs.capacity + 1)
            FROM class_session cs WHERE cs.session_id = ?
            RETURNING booking_id, member_id, session_id, seat_no, booked_at, status""";
    private static final String REINSTATE_BOOKING = """
            UPDATE booking SET status = 'booked',
                   seat_no = COALESCE(
                       (SELECT min(seat) FROM generate_series(1, booking.session_capacity) AS seat
                        WHERE NOT EXISTS (SELECT 1 FROM booking taken
                                          WHERE taken.session_id = booking.session_id
                                            AND taken.status = 'booked'
                                            AND taken.seat_no = seat)),
                       booking.session_capacity + 1)
            WHERE booking_id = ? AND status = 'cancelled'
            RETURNING booking_id, member_id, session_id, seat_no, booked_at, status""";
    private static final String CANCEL_BOOKING = """
            UPDATE booking SET status = 'cancelled', seat_no = NULL
            WHERE booking_id = ? AND status = 'booked'
            RETURNING booking_id, member_id, session_id, seat_no, booked_at, status""";
    // The first member still waiting for this session who doesn't already hold a seat in it.
    // FOR UPDATE locks that entry, so two hand-overs at once can't give it two seats; SKIP LOCKED
    // lets the other hand-over move on to the next member instead of waiting.
    private static final String FIRST_WAITING = """
            SELECT w.entry_id, w.member_id
            FROM waitlist_entry w
            WHERE w.session_id = ? AND w.status = 'waiting'
              AND NOT EXISTS (SELECT 1 FROM booking b
                              WHERE b.member_id = w.member_id
                                AND b.session_id = w.session_id
                                AND b.status = 'booked')
            ORDER BY w.joined_at, w.entry_id
            LIMIT 1
            FOR UPDATE SKIP LOCKED""";
    private static final String MARK_ENTRY_BOOKED = """
            UPDATE waitlist_entry SET status = 'booked', booking_id = ?
            WHERE entry_id = ?""";
    private static final String INSERT_AUDIT = """
            INSERT INTO booking_audit (booking_id, operation, old_status, new_status, changed_by)
            VALUES (?, ?, ?, ?, ?)""";
    private static final String SELECT_BY_ID = """
            SELECT booking_id, member_id, session_id, seat_no, booked_at, status
            FROM booking WHERE booking_id = ?""";
    private static final String SELECT_BY_MEMBER = """
            SELECT booking_id, member_id, session_id, seat_no, booked_at, status
            FROM booking WHERE member_id = ? ORDER BY booked_at, booking_id""";

    private final DataSource dataSource;

    public BookingDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Booking book(BookingRequest request) throws BusinessRuleException {
        String attempt = "Booking member " + request.memberId() + " into session "
                + request.sessionId();
        return inTransaction(attempt, connection -> {
            Booking booking = changeOne(connection, INSERT_BOOKING, attempt, statement -> {
                statement.setLong(1, request.memberId());
                statement.setLong(2, request.sessionId());
            });
            writeAudit(connection, booking.bookingId(), "created", null, BookingStatus.BOOKED,
                    request.staffId());
            return booking;
        });
    }

    /** Cancels the booking and gives the freed seat to the first member waiting, if any. */
    public Booking cancel(long bookingId, long staffId) throws BusinessRuleException {
        String attempt = "Cancelling booking " + bookingId;
        return inTransaction(attempt, connection -> {
            Booking booking = changeOne(connection, CANCEL_BOOKING, attempt,
                    statement -> statement.setLong(1, bookingId));
            writeAudit(connection, bookingId, "cancelled", BookingStatus.BOOKED,
                    BookingStatus.CANCELLED, staffId);
            bookFirstWaiting(connection, booking.sessionId(), staffId);
            return booking;
        });
    }

    /**
     * Gives free seats to the members waiting, first come first served, until nobody is waiting
     * or no seat is left. Run it after raising a session's capacity. Returns how many were booked.
     */
    public int fillFreeSeats(long sessionId, long staffId) throws BusinessRuleException {
        return inTransaction("Filling free seats in session " + sessionId, connection -> {
            int booked = 0;
            while (bookFirstWaiting(connection, sessionId, staffId)) {
                booked++;
            }
            return booked;
        });
    }

    /** Gives a cancelled booking a seat again, if the class still has one free. */
    public Booking reinstate(long bookingId, long staffId) throws BusinessRuleException {
        String attempt = "Reinstating booking " + bookingId;
        return inTransaction(attempt, connection -> {
            Booking booking = changeOne(connection, REINSTATE_BOOKING, attempt,
                    statement -> statement.setLong(1, bookingId));
            writeAudit(connection, bookingId, "changed", BookingStatus.CANCELLED,
                    BookingStatus.BOOKED, staffId);
            return booking;
        });
    }

    public Optional<Booking> findById(long bookingId) {
        List<Booking> found = query(SELECT_BY_ID, "Reading booking " + bookingId,
                statement -> statement.setLong(1, bookingId));
        return found.stream().findFirst();
    }

    public List<Booking> findByMember(long memberId) {
        return query(SELECT_BY_MEMBER, "Reading the bookings of member " + memberId,
                statement -> statement.setLong(1, memberId));
    }

    private <T> T inTransaction(String attempt, Work<T> work) throws BusinessRuleException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | BusinessRuleException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        } catch (SQLException failure) {
            throw SqlRefusals.asRuleBroken(failure, attempt).orElseThrow(
                    () -> new DataAccessException(attempt + " failed: " + failure.getMessage(),
                            failure));
        }
    }

    /**
     * Books the first member waiting into a free seat. The booking goes through the same INSERT,
     * so the database still decides whether a seat is free. If it refuses because none is, the
     * savepoint undoes only this hand-over and the caller's work stands. Returns false when
     * nobody is waiting or no seat is free.
     */
    private static boolean bookFirstWaiting(Connection connection, long sessionId, long staffId)
            throws SQLException, BusinessRuleException {
        long entryId;
        long memberId;
        try (PreparedStatement first = connection.prepareStatement(FIRST_WAITING)) {
            first.setLong(1, sessionId);
            try (ResultSet waiting = first.executeQuery()) {
                if (!waiting.next()) {
                    return false;
                }
                entryId = waiting.getLong("entry_id");
                memberId = waiting.getLong("member_id");
            }
        }
        Savepoint beforeHandOver = connection.setSavepoint();
        Booking given;
        try {
            given = changeOne(connection, INSERT_BOOKING, "Giving a seat to member " + memberId,
                    statement -> {
                        statement.setLong(1, memberId);
                        statement.setLong(2, sessionId);
                    });
        } catch (SQLException refused) {
            if (!SqlRefusals.isNoSeatLeft(refused)) {
                throw refused;
            }
            connection.rollback(beforeHandOver);
            return false;
        }
        try (PreparedStatement markBooked = connection.prepareStatement(MARK_ENTRY_BOOKED)) {
            markBooked.setLong(1, given.bookingId());
            markBooked.setLong(2, entryId);
            markBooked.executeUpdate();
        }
        writeAudit(connection, given.bookingId(), "created", null, BookingStatus.BOOKED, staffId);
        connection.releaseSavepoint(beforeHandOver);
        return true;
    }

    /** Runs one change that must hit exactly one row, and returns that row. */
    private static Booking changeOne(Connection connection, String sql, String attempt,
            Parameters parameters) throws SQLException, BusinessRuleException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            parameters.bind(statement);
            try (ResultSet changed = statement.executeQuery()) {
                if (!changed.next()) {
                    throw new BusinessRuleException(attempt
                            + " was refused: no such session or booking in the right state");
                }
                return toBooking(changed);
            }
        }
    }

    private static void writeAudit(Connection connection, long bookingId, String operation,
            BookingStatus oldStatus, BookingStatus newStatus, long staffId) throws SQLException {
        try (PreparedStatement audit = connection.prepareStatement(INSERT_AUDIT)) {
            audit.setLong(1, bookingId);
            audit.setString(2, operation);
            audit.setString(3, oldStatus == null ? null : oldStatus.databaseValue());
            audit.setString(4, newStatus.databaseValue());
            audit.setLong(5, staffId);
            audit.executeUpdate();
        }
    }

    private List<Booking> query(String sql, String attempt, Parameters parameters) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parameters.bind(statement);
            List<Booking> bookings = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    bookings.add(toBooking(rows));
                }
            }
            return List.copyOf(bookings);
        } catch (SQLException failure) {
            throw new DataAccessException(attempt + " failed: " + failure.getMessage(), failure);
        }
    }

    private static Booking toBooking(ResultSet row) throws SQLException {
        int seat = row.getInt("seat_no");
        Integer seatNo = row.wasNull() ? null : seat;
        return new Booking(row.getLong("booking_id"), row.getLong("member_id"),
                row.getLong("session_id"), seatNo,
                row.getTimestamp("booked_at").toLocalDateTime(),
                BookingStatus.fromDatabase(row.getString("status")));
    }

    /** One transaction's work; it may refuse with a business rule or fail with SQL. */
    @FunctionalInterface
    private interface Work<T> {
        T run(Connection connection) throws SQLException, BusinessRuleException;
    }

    /** Sets a statement's parameters, so every query here is parameterised. */
    @FunctionalInterface
    private interface Parameters {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
