package com.amalitech.akoma.booking;

import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DataAccessException;
import com.amalitech.akoma.database.SqlRefusals;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

/**
 * Books, reads, reinstates and cancels bookings, writing a booking_audit row in the same
 * transaction. Bookings are never physically deleted (the brief: history is never lost), so
 * cancelling is this entity's delete and reinstating is its update.
 */
public class BookingDao {

    // Each change picks the lowest free seat, or capacity + 1 when none is free, so the
    // database's own seat_within_capacity rule refuses the booking. Java never counts seats.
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

    public Booking cancel(long bookingId, long staffId) throws BusinessRuleException {
        String attempt = "Cancelling booking " + bookingId;
        return inTransaction(attempt, connection -> {
            Booking booking = changeOne(connection, CANCEL_BOOKING, attempt,
                    statement -> statement.setLong(1, bookingId));
            writeAudit(connection, bookingId, "cancelled", BookingStatus.BOOKED,
                    BookingStatus.CANCELLED, staffId);
            return booking;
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
