-- Tries to break each business rule and expects the database to refuse.
-- Each block expects one specific error. If the database ACCEPTS the bad row, the block raises
-- "RULE NOT ENFORCED" and the script stops, so a missing constraint can't pass unnoticed.
-- A refused statement changes nothing; the last check proves the data is unchanged.
-- Run after 01-schema.sql and 02-seed.sql. Each refusal prints a NOTICE with PostgreSQL's message.
--
-- For the live review, the plain version of the first check (expect: violates check constraint):
--   INSERT INTO akoma.booking (member_id, session_id, session_capacity, seat_no)
--   SELECT m.member_id, cs.session_id, cs.capacity, 9
--   FROM akoma.member m, akoma.class_session cs
--   WHERE m.email = 'esi.q@example.com' AND cs.starts_at = '2025-02-07 12:00';
SET search_path TO akoma;

-- 1. Capacity: booking 94 from the export, a 9th seat in the full 8-place Strength class.
DO $$
BEGIN
    INSERT INTO booking (member_id, session_id, session_capacity, seat_no)
    SELECT m.member_id, cs.session_id, cs.capacity, 9
    FROM member m, class_session cs
    WHERE m.email = 'esi.q@example.com' AND cs.starts_at = '2025-02-07 12:00';
    RAISE EXCEPTION 'RULE NOT ENFORCED: a 9th booking in an 8-place class was accepted';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'Refused, capacity (seat 9 of 8): %', SQLERRM;
END $$;

-- 2. Capacity: the same booking on a seat that is already taken.
DO $$
BEGIN
    INSERT INTO booking (member_id, session_id, session_capacity, seat_no)
    SELECT m.member_id, cs.session_id, cs.capacity, 8
    FROM member m, class_session cs
    WHERE m.email = 'esi.q@example.com' AND cs.starts_at = '2025-02-07 12:00';
    RAISE EXCEPTION 'RULE NOT ENFORCED: two active bookings on one seat were accepted';
EXCEPTION WHEN unique_violation THEN
    RAISE NOTICE 'Refused, capacity (seat already taken): %', SQLERRM;
END $$;

-- 3. Capacity: cutting a full session's capacity below the seats already taken.
DO $$
BEGIN
    UPDATE class_session SET capacity = 7 WHERE starts_at = '2025-02-07 12:00';
    RAISE EXCEPTION 'RULE NOT ENFORCED: capacity was cut below the bookings held';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'Refused, capacity (cut below seats taken): %', SQLERRM;
END $$;

-- 4. One active booking per member per session (MODEL.md A6): Kwame's duplicate booking 95.
DO $$
BEGIN
    INSERT INTO booking (member_id, session_id, session_capacity, seat_no)
    SELECT m.member_id, cs.session_id, cs.capacity,
           (SELECT max(b.seat_no) + 1 FROM booking b WHERE b.session_id = cs.session_id)
    FROM member m, class_session cs
    WHERE m.email = 'kwame.o@example.com' AND cs.starts_at = '2025-02-04 12:00';
    RAISE EXCEPTION 'RULE NOT ENFORCED: a second active booking for one member was accepted';
EXCEPTION WHEN unique_violation THEN
    RAISE NOTICE 'Refused, one booking per member per session: %', SQLERRM;
END $$;

-- 5. A trainer can't lead two sessions starting at the same time (MODEL.md A1).
DO $$
BEGIN
    INSERT INTO class_session (class_type_id, trainer_id, starts_at, capacity)
    SELECT ct.class_type_id, s.staff_id, TIMESTAMP '2025-02-04 12:00', 10
    FROM class_type ct, staff s
    WHERE ct.name = 'Yoga' AND s.full_name = 'Comfort A.';
    RAISE EXCEPTION 'RULE NOT ENFORCED: a trainer was double-booked';
EXCEPTION WHEN unique_violation THEN
    RAISE NOTICE 'Refused, trainer double-booked: %', SQLERRM;
END $$;

-- 6. Two members can't share an email, whatever the capitals (MODEL.md A4).
DO $$
BEGIN
    INSERT INTO member (full_name, email, joined_on)
    VALUES ('Kwame Owusu', 'KWAME.O@example.com', DATE '2025-02-28');
    RAISE EXCEPTION 'RULE NOT ENFORCED: a duplicate email in capitals was accepted';
EXCEPTION WHEN unique_violation THEN
    RAISE NOTICE 'Refused, duplicate email: %', SQLERRM;
END $$;

-- 7. History is never lost: a member with bookings can't be deleted (ON DELETE RESTRICT).
DO $$
BEGIN
    DELETE FROM member WHERE email = 'kwame.o@example.com';
    RAISE EXCEPTION 'RULE NOT ENFORCED: a member with booking history was deleted';
EXCEPTION WHEN restrict_violation OR foreign_key_violation THEN
    -- PostgreSQL 18 reports ON DELETE RESTRICT as restrict_violation; older versions as
    -- foreign_key_violation. Both mean the same refusal.
    RAISE NOTICE 'Refused, member has history: %', SQLERRM;
END $$;

-- 8. One price version per plan per date (chapter 8 versioning).
DO $$
BEGIN
    INSERT INTO plan_price (plan_id, price_ghs, valid_from, set_by, set_at)
    SELECT p.plan_id, 210.00, DATE '2025-01-01', s.staff_id, localtimestamp
    FROM plan p, staff s
    WHERE p.plan_code = 'MONTHLY' AND s.full_name = 'Owner';
    RAISE EXCEPTION 'RULE NOT ENFORCED: two prices starting on one date were accepted';
EXCEPTION WHEN unique_violation THEN
    RAISE NOTICE 'Refused, two prices from one date: %', SQLERRM;
END $$;

-- 9. Nothing changed: still 93 bookings, and the Strength class still holds exactly 8.
DO $$
DECLARE
    total_bookings  bigint;
    strength_held   bigint;
BEGIN
    SELECT count(*) INTO total_bookings FROM booking;
    SELECT count(*) INTO strength_held
    FROM booking b JOIN class_session cs ON cs.session_id = b.session_id
    WHERE cs.starts_at = '2025-02-07 12:00' AND b.status = 'booked';
    IF total_bookings <> 93 OR strength_held <> 8 THEN
        RAISE EXCEPTION 'DATA CHANGED: % bookings (expected 93), Strength holds % (expected 8)',
            total_bookings, strength_held;
    END IF;
    RAISE NOTICE 'Unchanged: % bookings; the Strength class holds % of 8', total_bookings,
        strength_held;
END $$;
