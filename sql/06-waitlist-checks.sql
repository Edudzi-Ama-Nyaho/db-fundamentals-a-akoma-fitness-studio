-- Tries to break each waitlist rule and expects the database to refuse, in the same way as
-- 03-rule-checks.sql. Run after 05-waitlist.sql. A refused block saves nothing, so these checks
-- leave the waitlist empty.
SET search_path TO akoma;

-- 1. A member can't wait twice for the same session.
DO $$
BEGIN
    INSERT INTO waitlist_entry (member_id, session_id, added_by)
    SELECT m.member_id, cs.session_id, s.staff_id
    FROM member m, class_session cs, staff s
    WHERE m.email = 'esi.q@example.com' AND cs.starts_at = '2025-02-07 12:00'
      AND s.full_name = 'Esi (front desk)';
    INSERT INTO waitlist_entry (member_id, session_id, added_by)
    SELECT m.member_id, cs.session_id, s.staff_id
    FROM member m, class_session cs, staff s
    WHERE m.email = 'esi.q@example.com' AND cs.starts_at = '2025-02-07 12:00'
      AND s.full_name = 'Esi (front desk)';
    RAISE EXCEPTION 'RULE NOT ENFORCED: a member was put on the same waitlist twice';
EXCEPTION WHEN unique_violation THEN
    RAISE NOTICE 'Refused, waiting twice for one session: %', SQLERRM;
END $$;

-- 2. An entry can't be marked booked without the booking it was given.
DO $$
BEGIN
    INSERT INTO waitlist_entry (member_id, session_id, added_by, status)
    SELECT m.member_id, cs.session_id, s.staff_id, 'booked'
    FROM member m, class_session cs, staff s
    WHERE m.email = 'esi.q@example.com' AND cs.starts_at = '2025-02-07 12:00'
      AND s.full_name = 'Esi (front desk)';
    RAISE EXCEPTION 'RULE NOT ENFORCED: a booked entry without a booking was accepted';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'Refused, booked without a booking: %', SQLERRM;
END $$;

-- 3. A member can't be marked informed about a seat they were never given.
DO $$
BEGIN
    INSERT INTO waitlist_entry (member_id, session_id, added_by, informed_at)
    SELECT m.member_id, cs.session_id, s.staff_id, localtimestamp
    FROM member m, class_session cs, staff s
    WHERE m.email = 'esi.q@example.com' AND cs.starts_at = '2025-02-07 12:00'
      AND s.full_name = 'Esi (front desk)';
    RAISE EXCEPTION 'RULE NOT ENFORCED: a waiting member was marked informed';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'Refused, informed while still waiting: %', SQLERRM;
END $$;

-- 4. Nothing was saved by the refused attempts.
DO $$
DECLARE
    entries bigint;
BEGIN
    SELECT count(*) INTO entries FROM waitlist_entry;
    IF entries <> 0 THEN
        RAISE EXCEPTION 'DATA CHANGED: % waitlist entries (expected 0)', entries;
    END IF;
    RAISE NOTICE 'Unchanged: the waitlist is still empty';
END $$;
