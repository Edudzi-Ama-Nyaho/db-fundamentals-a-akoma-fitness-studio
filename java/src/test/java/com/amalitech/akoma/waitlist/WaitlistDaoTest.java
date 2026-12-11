package com.amalitech.akoma.waitlist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.amalitech.akoma.StudioLookup;
import com.amalitech.akoma.booking.BookingDao;
import com.amalitech.akoma.booking.BookingRequest;
import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DatabaseSettings;
import com.amalitech.akoma.member.Member;
import com.amalitech.akoma.testsupport.StudioTestData;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs against the real studio database; needs AKOMA_DB_PASSWORD and 01, 02 and 05 loaded. */
class WaitlistDaoTest {

    private WaitlistDao waitlist;
    private BookingDao bookings;
    private StudioTestData testData;
    private long frontDesk;

    @BeforeEach
    void connect() {
        DataSource dataSource = DatabaseSettings.fromEnvironment();
        waitlist = new WaitlistDao(dataSource);
        bookings = new BookingDao(dataSource);
        testData = new StudioTestData(dataSource);
        frontDesk = new StudioLookup(dataSource).staffId("Esi (front desk)");
    }

    @AfterEach
    void removeTestRows() throws SQLException {
        testData.deleteEverythingCreated();
    }

    @Test
    void joiningTheWaitlistOfAClassWithAFreeSeatIsRefused() throws BusinessRuleException,
            SQLException {
        long session = testData.newSession(2);
        Member member = testData.newMember("Could Book Now");

        assertThrows(BusinessRuleException.class,
                () -> waitlist.join(new BookingRequest(member.memberId(), session, frontDesk)));
    }

    @Test
    void withdrawingAWaitingMemberMarksTheEntryWithdrawn() throws BusinessRuleException,
            SQLException {
        WaitlistEntry entry = memberWaitingForAFullClass();

        WaitlistEntry withdrawn = waitlist.withdraw(entry.entryId());

        assertEquals(WaitlistStatus.WITHDRAWN, withdrawn.status());
    }

    @Test
    void markingAMemberStillWaitingAsInformedIsRefused() throws BusinessRuleException,
            SQLException {
        WaitlistEntry entry = memberWaitingForAFullClass();

        assertThrows(BusinessRuleException.class, () -> waitlist.markInformed(entry.entryId()));
    }

    private WaitlistEntry memberWaitingForAFullClass() throws BusinessRuleException,
            SQLException {
        long session = testData.newSession(1);
        Member booker = testData.newMember("Seat Holder");
        Member waiting = testData.newMember("Waiting Member");
        bookings.book(new BookingRequest(booker.memberId(), session, frontDesk));
        return waitlist.join(new BookingRequest(waiting.memberId(), session, frontDesk));
    }
}
