package com.amalitech.akoma.member;

import java.time.LocalDate;
import java.util.Objects;

/** The details needed to sign up a member, before the database gives them an ID. */
public record NewMember(String fullName, String email, String phone, LocalDate joinedOn) {

    public NewMember {
        requireText(fullName, "full name");
        requireText(email, "email");
        Objects.requireNonNull(joinedOn, "joined-on date is required");
    }

    static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("A member's " + field + " can't be blank");
        }
    }
}
