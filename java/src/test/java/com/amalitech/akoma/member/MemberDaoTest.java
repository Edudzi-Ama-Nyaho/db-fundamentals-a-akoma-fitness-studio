package com.amalitech.akoma.member;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DatabaseSettings;
import java.time.LocalDate;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs against the real studio database; needs AKOMA_DB_PASSWORD and the seeded schema. */
class MemberDaoTest {

    private MemberDao members;

    @BeforeEach
    void connect() {
        DataSource dataSource = DatabaseSettings.fromEnvironment();
        members = new MemberDao(dataSource);
    }

    @Test
    void nameWithQuoteAndSqlIsStoredAndReadBackUnchanged() throws BusinessRuleException {
        String hostileName = "Kofi O'Brien'; DROP TABLE member; --";
        String email = "test." + UUID.randomUUID() + "@example.com";

        Member created = members.create(new NewMember(hostileName, email, null, LocalDate.now()));

        assertEquals(hostileName, members.findById(created.memberId()).orElseThrow().fullName());
    }
}
