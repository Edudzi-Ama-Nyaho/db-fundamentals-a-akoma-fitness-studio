package com.amalitech.akoma.member;

import java.time.LocalDate;

/** A studio member as stored in the database. */
public record Member(long memberId, String fullName, String email, String phone,
        LocalDate joinedOn) {

    public Member {
        NewMember.requireText(fullName, "full name");
        NewMember.requireText(email, "email");
    }
}
