package com.amalitech.akoma.waitlist;

import java.time.LocalDateTime;

/** One member waiting for a seat in one session; the booking is set once they are given one. */
public record WaitlistEntry(long entryId, long memberId, long sessionId, LocalDateTime joinedAt,
        WaitlistStatus status, Long bookingId, LocalDateTime informedAt) {
}
