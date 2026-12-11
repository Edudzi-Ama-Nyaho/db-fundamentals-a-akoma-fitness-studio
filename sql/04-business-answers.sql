-- Answers to the five questions in BUSINESS_QUESTIONS.md. Run after 01-schema.sql and 02-seed.sql.
-- "Today" is 2025-02-28 and "last month" is February 2025 (BUSINESS_QUESTIONS.md). Only active
-- bookings count as activity: a cancelled booking means the member didn't come (MODEL.md A10).
SET search_path TO akoma;

-- Q1. How full was each February session: bookings against capacity, including empty sessions.
-- LEFT JOIN keeps sessions with no bookings; the status test sits in ON, not WHERE, because in
-- WHERE it would throw away the empty sessions' rows (their status is NULL).
SELECT ct.name                                                   AS class_type,
       cs.starts_at,
       trainer.full_name                                         AS trainer,
       cs.capacity,
       count(b.booking_id)                                       AS booked,
       round(100.0 * count(b.booking_id) / cs.capacity, 1)       AS percent_full
FROM class_session cs
JOIN class_type ct ON ct.class_type_id = cs.class_type_id
JOIN staff trainer ON trainer.staff_id = cs.trainer_id
LEFT JOIN booking b ON b.session_id = cs.session_id AND b.status = 'booked'
WHERE cs.starts_at >= DATE '2025-02-01' AND cs.starts_at < DATE '2025-03-01'
GROUP BY cs.session_id, ct.name, cs.starts_at, trainer.full_name, cs.capacity
ORDER BY cs.starts_at;

-- Q2. Trainers ranked by bookings in February, keeping any trainer with none.
-- One chain of joins (trainer to session to booking), so each booking is counted once.
SELECT RANK() OVER (ORDER BY count(b.booking_id) DESC)          AS booking_rank,
       trainer.full_name                                         AS trainer,
       count(b.booking_id)                                       AS february_bookings
FROM staff trainer
LEFT JOIN class_session cs
       ON cs.trainer_id = trainer.staff_id
      AND cs.starts_at >= DATE '2025-02-01' AND cs.starts_at < DATE '2025-03-01'
LEFT JOIN booking b ON b.session_id = cs.session_id AND b.status = 'booked'
WHERE trainer.role = 'trainer'
GROUP BY trainer.staff_id, trainer.full_name
ORDER BY booking_rank, trainer.full_name;

-- Q3. Members who have quietly stopped coming: no booking for a session in the last 30 days
-- (2025-01-29 to 2025-02-28, MODEL.md A10), including members who never booked. Members who joined
-- inside the window haven't had 30 days yet, so they don't count as stopped (MODEL.md A5).
-- The LEFT JOIN finds a booking in the window; WHERE keeps the members who have none.
SELECT m.full_name,
       m.email,
       m.joined_on,
       (SELECT max(cs_any.starts_at)
        FROM booking b_any
        JOIN class_session cs_any ON cs_any.session_id = b_any.session_id
        WHERE b_any.member_id = m.member_id AND b_any.status = 'booked') AS last_session
FROM member m
LEFT JOIN (booking b
           JOIN class_session cs ON cs.session_id = b.session_id)
       ON b.member_id = m.member_id
      AND b.status = 'booked'
      AND cs.starts_at >= DATE '2025-02-28' - 30
      AND cs.starts_at < DATE '2025-02-28' + 1
WHERE b.booking_id IS NULL
  AND m.joined_on <= DATE '2025-02-28' - 30
ORDER BY last_session NULLS FIRST, m.full_name;

-- Q4. Every booking Kwame Owusu has made, with the class, the time and the plan he was on when he
-- made it: the latest membership starting on or before the booking date (chapter 8, MODEL.md A9).
SELECT b.booking_id,
       ct.name           AS class_type,
       cs.starts_at,
       b.booked_at,
       b.status,
       plan_then.plan_code AS plan_when_booked
FROM member m
JOIN booking b ON b.member_id = m.member_id
JOIN class_session cs ON cs.session_id = b.session_id
JOIN class_type ct ON ct.class_type_id = cs.class_type_id
CROSS JOIN LATERAL (
    SELECT p.plan_code
    FROM membership ms
    JOIN plan p ON p.plan_id = ms.plan_id
    WHERE ms.member_id = m.member_id AND ms.valid_from <= b.booked_at::date
    ORDER BY ms.valid_from DESC
    LIMIT 1
) AS plan_then
WHERE lower(m.email) = 'kwame.o@example.com'
ORDER BY cs.starts_at;

-- Q5. Which plan was Yaa Boateng on, on 2025-02-01: her latest membership starting on or
-- before that date (chapter 8's version lookup).
SELECT m.full_name, p.plan_code, ms.valid_from
FROM member m
JOIN membership ms ON ms.member_id = m.member_id
JOIN plan p ON p.plan_id = ms.plan_id
WHERE lower(m.email) = 'yaa.b@example.com'
  AND ms.valid_from <= DATE '2025-02-01'
ORDER BY ms.valid_from DESC
LIMIT 1;
