package com.amalitech.akoma.booking;

import java.time.LocalDateTime;

/** One member's booking for one class session; the seat is empty once cancelled. */
public record Booking(long bookingId, long memberId, long sessionId, Integer seatNo,
        LocalDateTime bookedAt, BookingStatus status) {
}
