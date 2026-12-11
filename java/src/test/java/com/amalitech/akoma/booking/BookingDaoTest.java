package com.amalitech.akoma.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.akoma.StudioLookup;
import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DatabaseSettings;
import com.amalitech.akoma.member.Member;
import com.amalitech.akoma.testsupport.StudioTestData;
import com.amalitech.akoma.waitlist.WaitlistDao;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs against the real studio database; needs AKOMA_DB_PASSWORD and 01, 02 and 05 loaded. */
class BookingDaoTest {

    private BookingDao bookings;
    private WaitlistDao waitlist;
    private StudioTestData testData;
    private long frontDesk;

    @BeforeEach
    void connect() {
        DataSource dataSource = DatabaseSettings.fromEnvironment();
        bookings = new BookingDao(dataSource);
        waitlist = new WaitlistDao(dataSource);
        testData = new StudioTestData(dataSource);
        frontDesk = new StudioLookup(dataSource).staffId("Esi (front desk)");
    }

    @AfterEach
    void removeTestRows() throws SQLException {
        testData.deleteEverythingCreated();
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

    @Test
    void cancellingBooksTheFirstMemberWaitingIntoTheFreedSeat()
            throws BusinessRuleException, SQLException {
        long session = testData.newSession(1);
        Member booker = testData.newMember("Seat Holder");
        Member waiting = testData.newMember("First In Line");
        Booking held = bookings.book(new BookingRequest(booker.memberId(), session, frontDesk));
        waitlist.join(new BookingRequest(waiting.memberId(), session, frontDesk));

        bookings.cancel(held.bookingId(), frontDesk);

        Booking given = bookings.findByMember(waiting.memberId()).get(0);
        assertEquals(BookingStatus.BOOKED, given.status());
    }

    @Test
    void fillingFreeSeatsBooksTheMembersWaitingAfterCapacityIsRaised()
            throws BusinessRuleException, SQLException {
        long session = testData.newSession(1);
        Member booker = testData.newMember("Seat Holder");
        Member first = testData.newMember("First In Line");
        Member second = testData.newMember("Second In Line");
        bookings.book(new BookingRequest(booker.memberId(), session, frontDesk));
        waitlist.join(new BookingRequest(first.memberId(), session, frontDesk));
        waitlist.join(new BookingRequest(second.memberId(), session, frontDesk));
        testData.raiseCapacity(session, 3);

        int booked = bookings.fillFreeSeats(session, frontDesk);

        assertEquals(2, booked);
    }
}
