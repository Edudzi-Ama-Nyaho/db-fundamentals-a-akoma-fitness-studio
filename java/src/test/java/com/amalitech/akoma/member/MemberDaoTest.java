package com.amalitech.akoma.member;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DatabaseSettings;
import com.amalitech.akoma.testsupport.StudioTestData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs against the real studio database; needs AKOMA_DB_PASSWORD and the seeded schema. */
class MemberDaoTest {

    private MemberDao members;
    private StudioTestData testData;

    @BeforeEach
    void connect() {
        DataSource dataSource = DatabaseSettings.fromEnvironment();
        members = new MemberDao(dataSource);
        testData = new StudioTestData(dataSource);
    }

    @AfterEach
    void removeTestRows() throws SQLException {
        testData.deleteEverythingCreated();
    }

    @Test
    void nameWithQuoteAndSqlIsStoredAndReadBackUnchanged() throws BusinessRuleException {
        String hostileName = "Kofi O'Brien'; DROP TABLE member; --";
        String email = "test." + UUID.randomUUID() + "@example.com";

        Member created = members.create(new NewMember(hostileName, email, null, LocalDate.now()));
        testData.deleteAfterTest(created);

        assertEquals(hostileName, members.findById(created.memberId()).orElseThrow().fullName());
    }
}
