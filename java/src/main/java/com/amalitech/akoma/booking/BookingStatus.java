package com.amalitech.akoma.booking;

/** Whether a booking holds a seat; matches the values the booking table allows. */
public enum BookingStatus {
    BOOKED("booked"),
    CANCELLED("cancelled");

    private final String databaseValue;

    BookingStatus(String databaseValue) {
        this.databaseValue = databaseValue;
    }

    String databaseValue() {
        return databaseValue;
    }

    static BookingStatus fromDatabase(String value) {
        for (BookingStatus status : values()) {
            if (status.databaseValue.equals(value)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown booking status in the database: " + value);
    }
}
