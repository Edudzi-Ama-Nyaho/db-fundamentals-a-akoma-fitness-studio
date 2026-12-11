package com.amalitech.akoma.waitlist;

import com.amalitech.akoma.booking.BookingRequest;
import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DataAccessException;
import com.amalitech.akoma.database.SqlRefusals;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

/**
 * Puts members on a full session's waitlist and lets staff withdraw them or record that they
 * were told about a seat. Giving the seat itself happens when a booking is cancelled
 * (BookingDao.cancel), in the same transaction as the cancellation.
 */
public class WaitlistDao {

    // Adds the entry only while the session is full, in the same statement that checks it, so a
    // member is never left waiting for a class that has a free seat.
    private static final String INSERT_ENTRY = """
            INSERT INTO waitlist_entry (member_id, session_id, added_by)
            SELECT ?, cs.session_id, ?
            FROM class_session cs
            WHERE cs.session_id = ?
              AND (SELECT count(*) FROM booking b
                   WHERE b.session_id = cs.session_id AND b.status = 'booked') >= cs.capacity
            RETURNING entry_id, member_id, session_id, joined_at, status, booking_id,
                      informed_at""";
    private static final String WITHDRAW_ENTRY = """
            UPDATE waitlist_entry SET status = 'withdrawn'
            WHERE entry_id = ? AND status = 'waiting'
            RETURNING entry_id, member_id, session_id, joined_at, status, booking_id,
                      informed_at""";
    private static final String MARK_INFORMED = """
            UPDATE waitlist_entry SET informed_at = localtimestamp
            WHERE entry_id = ? AND status = 'booked' AND informed_at IS NULL
            RETURNING entry_id, member_id, session_id, joined_at, status, booking_id,
                      informed_at""";
    private static final String SELECT_TO_INFORM = """
            SELECT entry_id, member_id, session_id, joined_at, status, booking_id, informed_at
            FROM waitlist_entry
            WHERE status = 'booked' AND informed_at IS NULL
            ORDER BY joined_at, entry_id""";

    private static final String NOT_IN_STATE = "no such waitlist entry in the right state";

    private final DataSource dataSource;

    public WaitlistDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * Only for a full session: with a free seat the member should book it instead. The staff
     * member in the request is recorded as the one who added the member.
     */
    public WaitlistEntry join(BookingRequest request) throws BusinessRuleException {
        String attempt = "Putting member " + request.memberId() + " on the waitlist for session "
                + request.sessionId();
        return changeOne(INSERT_ENTRY, attempt, "the session has a free seat to book instead,"
                + " or doesn't exist", statement -> {
                    statement.setLong(1, request.memberId());
                    statement.setLong(2, request.staffId());
                    statement.setLong(3, request.sessionId());
                });
    }

    public WaitlistEntry withdraw(long entryId) throws BusinessRuleException {
        return changeOne(WITHDRAW_ENTRY, "Withdrawing waitlist entry " + entryId, NOT_IN_STATE,
                statement -> statement.setLong(1, entryId));
    }

    /** Records that staff told the member about the seat they were given. */
    public WaitlistEntry markInformed(long entryId) throws BusinessRuleException {
        return changeOne(MARK_INFORMED, "Marking waitlist entry " + entryId + " as informed",
                NOT_IN_STATE, statement -> statement.setLong(1, entryId));
    }

    /**
     * The front desk's list across the whole studio: members given a seat from any waitlist whom
     * staff haven't told yet, oldest first.
     */
    public List<WaitlistEntry> findToInform() {
        String attempt = "Reading the members to inform";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(SELECT_TO_INFORM);
                ResultSet rows = statement.executeQuery()) {
            List<WaitlistEntry> entries = new ArrayList<>();
            while (rows.next()) {
                entries.add(toEntry(rows));
            }
            return List.copyOf(entries);
        } catch (SQLException failure) {
            throw new DataAccessException(attempt + " failed: " + failure.getMessage(), failure);
        }
    }

    private WaitlistEntry changeOne(String sql, String attempt, String whyNothingChanged,
            Parameters parameters) throws BusinessRuleException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parameters.bind(statement);
            try (ResultSet changed = statement.executeQuery()) {
                if (!changed.next()) {
                    throw new BusinessRuleException(attempt + " was refused: "
                            + whyNothingChanged);
                }
                return toEntry(changed);
            }
        } catch (SQLException failure) {
            throw SqlRefusals.asRuleBroken(failure, attempt).orElseThrow(
                    () -> new DataAccessException(attempt + " failed: " + failure.getMessage(),
                            failure));
        }
    }

    private static WaitlistEntry toEntry(ResultSet row) throws SQLException {
        long booking = row.getLong("booking_id");
        Long bookingId = row.wasNull() ? null : booking;
        Timestamp informed = row.getTimestamp("informed_at");
        return new WaitlistEntry(row.getLong("entry_id"), row.getLong("member_id"),
                row.getLong("session_id"), row.getTimestamp("joined_at").toLocalDateTime(),
                WaitlistStatus.fromDatabase(row.getString("status")), bookingId,
                informed == null ? null : informed.toLocalDateTime());
    }

    /** Sets a statement's parameters, so every query here is parameterised. */
    @FunctionalInterface
    private interface Parameters {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
