package com.amalitech.akoma.database;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;

/** Checks how database refusals are named; needs no database. */
class SqlRefusalsTest {

    private static final String UNIQUE_VIOLATION = "23505";

    @Test
    void seatTakenAtTheSameMomentAsksTheMemberToTryAgain() {
        SQLException seatTaken = new SQLException("ERROR: duplicate key value violates unique"
                + " constraint \"one_active_booking_per_seat\"", UNIQUE_VIOLATION);

        BusinessRuleException refusal = SqlRefusals.asRuleBroken(seatTaken, "Booking")
                .orElseThrow();

        assertTrue(refusal.getMessage().contains("try again"), refusal.getMessage());
    }

    @Test
    void aFailureThatBreaksNoKnownRuleIsNotTreatedAsARefusal() {
        SQLException connectionLost = new SQLException("connection lost", "08006");

        assertTrue(SqlRefusals.asRuleBroken(connectionLost, "Booking").isEmpty());
    }
}
