package com.amalitech.akoma.waitlist;

/** Where a waitlist entry stands; matches the values the waitlist_entry table allows. */
public enum WaitlistStatus {
    WAITING("waiting"),
    BOOKED("booked"),
    WITHDRAWN("withdrawn");

    private final String databaseValue;

    WaitlistStatus(String databaseValue) {
        this.databaseValue = databaseValue;
    }

    static WaitlistStatus fromDatabase(String value) {
        for (WaitlistStatus status : values()) {
            if (status.databaseValue.equals(value)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown waitlist status in the database: " + value);
    }
}
