package com.amalitech.akoma.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DatabaseSettings;
import com.amalitech.akoma.database.StudioLookup;
import com.amalitech.akoma.member.Member;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs against the real studio database; needs AKOMA_DB_PASSWORD and the seeded schema. */
class BookingDaoTest {

    private BookingDao bookings;
    private StudioTestData testData;
    private long frontDesk;

    @BeforeEach
    void connect() {
        DataSource dataSource = DatabaseSettings.fromEnvironment();
        bookings = new BookingDao(dataSource);
        testData = new StudioTestData(dataSource);
        frontDesk = new StudioLookup(dataSource).staffId("Esi (front desk)");
    }

    @Test
    void bookingPastCapacityIsRefusedAndNothingIsStored()
            throws BusinessRuleException, SQLException {
        long session = testData.newSession(1);
        Member first = testData.newMember("First Booker");
        Member second = testData.newMember("Second Booker");
        bookings.book(new BookingRequest(first.memberId(), session, frontDesk));

        BusinessRuleException refusal = assertThrows(BusinessRuleException.class,
                () -> bookings.book(new BookingRequest(second.memberId(), session, frontDesk)));

        assertTrue(refusal.getMessage().contains("the class is full"), refusal.getMessage());
        assertEquals(0, bookings.findByMember(second.memberId()).size());
    }

    @Test
    void cancellingGivesTheSeatToTheNextMember() throws BusinessRuleException, SQLException {
        long session = testData.newSession(1);
        Member first = testData.newMember("First Booker");
        Member second = testData.newMember("Second Booker");
        Booking firstBooking = bookings.book(
                new BookingRequest(first.memberId(), session, frontDesk));
        bookings.cancel(firstBooking.bookingId(), frontDesk);

        Booking secondBooking = bookings.book(
                new BookingRequest(second.memberId(), session, frontDesk));

        assertEquals(1, secondBooking.seatNo().intValue());
    }

    @Test
    void cancellingRecordsWhoCancelledInTheAudit() throws BusinessRuleException, SQLException {
        long session = testData.newSession(1);
        Member member = testData.newMember("Audited Member");
        Booking booking = bookings.book(new BookingRequest(member.memberId(), session, frontDesk));

        bookings.cancel(booking.bookingId(), frontDesk);

        assertEquals(1, testData.auditRows(booking.bookingId(), "cancelled", frontDesk));
    }
}
