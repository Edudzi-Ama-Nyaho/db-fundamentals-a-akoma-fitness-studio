package com.amalitech.akoma.database;

import java.sql.SQLException;
import java.util.Optional;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

/** Turns a database refusal into the business rule it protects, named in plain words. */
public final class SqlRefusals {

    private static final String CHECK_VIOLATION = "23514";
    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    // PostgreSQL 18 reports an ON DELETE RESTRICT refusal as 23001; older versions use 23503.
    private static final String RESTRICT_VIOLATION = "23001";

    private SqlRefusals() {
    }

    /** True when the database refused a booking because the class has no free seat left. */
    public static boolean isNoSeatLeft(SQLException failure) {
        String detail = violatedConstraint(failure);
        boolean classFull = CHECK_VIOLATION.equals(failure.getSQLState())
                && detail.contains("seat_within_capacity");
        boolean seatJustTaken = UNIQUE_VIOLATION.equals(failure.getSQLState())
                && detail.contains("one_active_booking_per_seat");
        return classFull || seatJustTaken;
    }

    /** Empty when the failure isn't a rule refusal, so the caller treats it as a real fault. */
    public static Optional<BusinessRuleException> asRuleBroken(SQLException failure,
            String attempt) {
        String state = failure.getSQLState();
        String detail = violatedConstraint(failure);
        String rule = null;
        if (CHECK_VIOLATION.equals(state) && detail.contains("seat_within_capacity")) {
            rule = "the class is full, so every seat is taken";
        } else if (UNIQUE_VIOLATION.equals(state)
                && detail.contains("one_active_booking_per_member")) {
            rule = "the member already holds an active booking for this session";
        } else if (UNIQUE_VIOLATION.equals(state)
                && detail.contains("one_active_booking_per_seat")) {
            rule = "another booking took the same seat at the same moment; try again";
        } else if (UNIQUE_VIOLATION.equals(state)
                && detail.contains("one_waiting_entry_per_member")) {
            rule = "the member is already waiting for this session";
        } else if (UNIQUE_VIOLATION.equals(state) && detail.contains("member_email_unique")) {
            rule = "another member already uses this email, whatever the capitals";
        } else if (RESTRICT_VIOLATION.equals(state)) {
            rule = "bookings or plan history still depend on it, and history is never lost";
        } else if (FOREIGN_KEY_VIOLATION.equals(state)) {
            rule = "it refers to a member, session or staff record that doesn't exist,"
                    + " or records still depend on it";
        }
        if (rule == null) {
            return Optional.empty();
        }
        return Optional.of(new BusinessRuleException(attempt + " was refused: " + rule, failure));
    }

    /**
     * The name of the constraint the database reports as broken. The PostgreSQL driver gives it
     * as its own field, which doesn't depend on the message's wording or language; the message
     * is only a fallback for a failure that doesn't carry that field.
     */
    private static String violatedConstraint(SQLException failure) {
        if (failure instanceof PSQLException postgresFailure) {
            ServerErrorMessage serverError = postgresFailure.getServerErrorMessage();
            if (serverError != null && serverError.getConstraint() != null) {
                return serverError.getConstraint();
            }
        }
        return failure.getMessage() == null ? "" : failure.getMessage();
    }
}
