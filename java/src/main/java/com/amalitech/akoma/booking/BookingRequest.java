package com.amalitech.akoma.booking;

/** Who wants which session, and which member of staff is making the booking. */
public record BookingRequest(long memberId, long sessionId, long staffId) {
}
