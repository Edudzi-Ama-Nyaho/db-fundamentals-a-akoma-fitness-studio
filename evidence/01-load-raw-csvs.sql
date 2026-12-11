-- Raw load of the lab's CSV exports, for investigation only (not the design schema).
-- Imported with pgAdmin Import/Export: csv, header on, delimiter comma,
-- quote and escape double-quote.
CREATE SCHEMA scratch;

CREATE TABLE scratch.class_bookings (
    booking_id      text,
    member_name     text,
    member_email    text,
    member_phone    text,
    current_plan    text,
    class_name      text,
    trainer         text,
    class_capacity  text,
    class_datetime  text,
    member_notes    text
);

CREATE TABLE scratch.plans (
    plan       text,
    price_ghs  text,
    billing    text
);

CREATE TABLE scratch.plan_changes (
    member_email  text,
    old_plan      text,
    new_plan      text,
    changed_on    text,
    changed_by    text
);

-- Check every CSV row loaded (expected: 95, 3, 3)
SELECT 'class_bookings' AS raw_table, count(*) AS row_count FROM scratch.class_bookings
UNION ALL SELECT 'plans', count(*) FROM scratch.plans
UNION ALL SELECT 'plan_changes', count(*) FROM scratch.plan_changes;
