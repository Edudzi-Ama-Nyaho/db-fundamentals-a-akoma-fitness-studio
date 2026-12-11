-- Sessions with more bookings than their capacity (one row per class session)
SELECT class_name,
       class_datetime,
       trainer,
       MIN(class_capacity::int) AS capacity,
       MAX(class_capacity::int) AS capacity_check,
       COUNT(*)                 AS bookings
FROM scratch.class_bookings
GROUP BY class_name, class_datetime, trainer
HAVING COUNT(*) > MIN(class_capacity::int);

-- Every booking for the overbooked session, in booking-id order
SELECT booking_id::int AS booking_id, member_name, member_email, class_datetime
FROM scratch.class_bookings
WHERE (class_name, class_datetime, trainer) IN (
    SELECT class_name, class_datetime, trainer
    FROM scratch.class_bookings
    GROUP BY class_name, class_datetime, trainer
    HAVING COUNT(*) > MIN(class_capacity::int)
)
ORDER BY booking_id::int;
