package com.amalitech.akoma.waitlist;

import static org.junit.jupiter.api.Assertions.assertThrows;

import com.amalitech.akoma.booking.BookingRequest;
import com.amalitech.akoma.booking.StudioTestData;
import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DatabaseSettings;
import com.amalitech.akoma.database.StudioLookup;
import com.amalitech.akoma.member.Member;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs against the real studio database; needs AKOMA_DB_PASSWORD and 01, 02 and 05 loaded. */
class WaitlistDaoTest {

    private WaitlistDao waitlist;
    private StudioTestData testData;
    private long frontDesk;

    @BeforeEach
    void connect() {
        DataSource dataSource = DatabaseSettings.fromEnvironment();
        waitlist = new WaitlistDao(dataSource);
        testData = new StudioTestData(dataSource);
        frontDesk = new StudioLookup(dataSource).staffId("Esi (front desk)");
    }

    @Test
    void joiningTheWaitlistOfAClassWithAFreeSeatIsRefused() throws BusinessRuleException,
            SQLException {
        long session = testData.newSession(2);
        Member member = testData.newMember("Could Book Now");

        assertThrows(BusinessRuleException.class,
                () -> waitlist.join(new BookingRequest(member.memberId(), session, frontDesk)));
    }
}
