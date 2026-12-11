package com.amalitech.akoma;

import com.amalitech.akoma.booking.Booking;
import com.amalitech.akoma.booking.BookingDao;
import com.amalitech.akoma.booking.BookingRequest;
import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DatabaseSettings;
import com.amalitech.akoma.database.StudioLookup;
import com.amalitech.akoma.member.Member;
import com.amalitech.akoma.member.MemberDao;
import com.amalitech.akoma.member.NewMember;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javax.sql.DataSource;

/** Walks through the member and booking operations against the studio database. */
public final class AkomaDemo {

    private static final String FRONT_DESK = "Esi (front desk)";
    private static final LocalDateTime FULL_STRENGTH_CLASS = LocalDateTime.of(2025, 2, 7, 12, 0);
    private static final LocalDateTime EMPTY_PILATES_CLASS = LocalDateTime.of(2025, 2, 26, 12, 0);
    private static final String KWAME_EMAIL = "kwame.o@example.com";
    private static final String ESI_QUAYE_EMAIL = "esi.q@example.com";

    private AkomaDemo() {
    }

    public static void main(String[] args) {
        try {
            DataSource dataSource = DatabaseSettings.fromEnvironment();
            new Walkthrough(new MemberDao(dataSource), new BookingDao(dataSource),
                    new StudioLookup(dataSource)).run();
        } catch (BusinessRuleException | RuntimeException failure) {
            System.err.println("Demo stopped: " + failure.getMessage());
            System.exit(1);
        }
    }

    /** The demo's steps, each printing what it did and what the database decided. */
    private record Walkthrough(MemberDao members, BookingDao bookings, StudioLookup lookup) {

        void run() throws BusinessRuleException {
            long frontDesk = lookup.staffId(FRONT_DESK);
            Member kofi = signUpMemberWithQuoteInName();
            updatePhone(kofi);
            refuseDuplicateEmail();
            refuseOverbooking(frontDesk);
            bookCancelAndReinstate(kofi, frontDesk);
            refuseDeletingHistory(kofi);
            deleteMemberWithNoHistory();
        }

        private Member signUpMemberWithQuoteInName() throws BusinessRuleException {
            String uniqueEmail = "kofi.obrien." + Instant.now().getEpochSecond() + "@example.com";
            Member kofi = members.create(new NewMember("Kofi O'Brien'; DROP TABLE member; --",
                    uniqueEmail, "0240000001", LocalDate.now()));
            Member readBack = members.findById(kofi.memberId()).orElseThrow();
            System.out.println("1. Created member " + kofi.memberId() + ", name read back as: "
                    + readBack.fullName());
            System.out.println("   The quote and the SQL inside the name were stored as text;"
                    + " the member table is still there.");
            return kofi;
        }

        private void updatePhone(Member kofi) throws BusinessRuleException {
            Member changed = new Member(kofi.memberId(), kofi.fullName(), kofi.email(),
                    "0249999999", kofi.joinedOn());
            boolean updated = members.update(changed);
            System.out.println("2. Updated phone: " + updated + ", now "
                    + members.findById(kofi.memberId()).orElseThrow().phone());
        }

        private void refuseDuplicateEmail() {
            try {
                members.create(new NewMember("Kwame Owusu", KWAME_EMAIL.toUpperCase(), null,
                        LocalDate.now()));
                System.out.println("3. UNEXPECTED: a duplicate email was accepted");
            } catch (BusinessRuleException refusal) {
                System.out.println("3. " + refusal.getMessage());
            }
        }

        private void refuseOverbooking(long frontDesk) {
            long esiQuaye = members.findByEmail(ESI_QUAYE_EMAIL).orElseThrow().memberId();
            long strength = lookup.sessionId("Strength", FULL_STRENGTH_CLASS);
            try {
                bookings.book(new BookingRequest(esiQuaye, strength, frontDesk));
                System.out.println("4. UNEXPECTED: a 9th booking in an 8-place class was accepted");
            } catch (BusinessRuleException refusal) {
                System.out.println("4. " + refusal.getMessage());
            }
        }

        private void bookCancelAndReinstate(Member kofi, long frontDesk)
                throws BusinessRuleException {
            long pilates = lookup.sessionId("Pilates", EMPTY_PILATES_CLASS);
            Booking booked = bookings.book(new BookingRequest(kofi.memberId(), pilates, frontDesk));
            System.out.println("5. Booked: booking " + booked.bookingId() + ", seat "
                    + booked.seatNo());
            bookings.cancel(booked.bookingId(), frontDesk);
            Booking storedAfterCancel = bookings.findById(booked.bookingId()).orElseThrow();
            System.out.println("6. Cancelled, read back by ID: status "
                    + storedAfterCancel.status() + ", seat " + storedAfterCancel.seatNo()
                    + " given back");
            Booking reinstated = bookings.reinstate(booked.bookingId(), frontDesk);
            System.out.println("7. Reinstated: status " + reinstated.status() + ", seat "
                    + reinstated.seatNo() + "; Kofi's bookings: "
                    + bookings.findByMember(kofi.memberId()).size());
        }

        private void refuseDeletingHistory(Member kofi) {
            try {
                members.delete(kofi.memberId());
                System.out.println("8. UNEXPECTED: a member with bookings was deleted");
            } catch (BusinessRuleException refusal) {
                System.out.println("8. " + refusal.getMessage());
            }
        }

        private void deleteMemberWithNoHistory() throws BusinessRuleException {
            String uniqueEmail = "trial.visitor." + Instant.now().getEpochSecond()
                    + "@example.com";
            Member visitor = members.create(new NewMember("Trial Visitor", uniqueEmail, null,
                    LocalDate.now()));
            boolean deleted = members.delete(visitor.memberId());
            System.out.println("9. Deleted member " + visitor.memberId()
                    + " (no bookings or plan history): " + deleted);
        }
    }
}