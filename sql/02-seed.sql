-- Seed data for the Akoma schema, generated from the CSV exports in data/. Cleaning applied (see
-- MODEL.md): Kwame Owusu's two email spellings are one member (MODEL.md A4); his duplicate booking
-- 95 is dropped (MODEL.md A6); booking 94 is left out because it overfills the Strength session on
-- 2025-02-07 (sql/03-rule-checks.sql shows the database refusing it). Imported records with no
-- named author link to the "Spreadsheet import" staff row (MODEL.md A14). Imported members join,
-- and plan prices start, on 2025-01-01, before the earliest record (MODEL.md A5). Imported bookings
-- keep their export IDs; booked_at is the session start, as the export has no booking time
-- (MODEL.md A3). Rows marked "edge case" are added so questions 1 and 3 have cases to show.
SET search_path TO akoma;

INSERT INTO staff (full_name, role) VALUES
    ('Spreadsheet import', 'system'),
    ('Owner', 'owner'),
    ('Esi (front desk)', 'front_desk'),
    ('Comfort A.', 'trainer'),
    ('Daniel K.', 'trainer'),
    ('Priscilla O.', 'trainer');

-- Edge cases for question 3: Adwoa Badu joined over 30 days ago and never booked;
-- Kwesi Appiah joined 8 days ago and has not booked yet (MODEL.md A5).
INSERT INTO member (full_name, email, phone, joined_on) VALUES
    ('Ama Darko', 'ama.d@example.com', '0244332211', DATE '2025-01-01'),
    ('Kwame Owusu', 'kwame.o@example.com', '0201234567', DATE '2025-01-01'),
    ('Akosua Mensah', 'akosua.m@example.com', '0244000111', DATE '2025-01-01'),
    ('Esi Quaye', 'esi.q@example.com', '0244880007', DATE '2025-01-01'),
    ('Yaw Antwi', 'yaw.a@example.com', '0208765432', DATE '2025-01-01'),
    ('Efua Sarpong', 'efua.s@example.com', '0246677889', DATE '2025-01-01'),
    ('Nana Asante', 'nana.a@example.com', '0277001122', DATE '2025-01-01'),
    ('Yaa Boateng', 'yaa.b@example.com', '0209988776', DATE '2025-01-01'),
    ('Kofi Adjei', 'kofi.a@example.com', '0559911223', DATE '2025-01-01'),
    ('Kojo Anane', 'kojo.a@example.com', '0201110002', DATE '2025-01-01'),
    ('Abena Osei', 'abena.o@example.com', '0209990003', DATE '2025-01-01'),
    ('Adwoa Badu', 'adwoa.b@example.com', '0240001234', DATE '2025-01-05'),
    ('Kwesi Appiah', 'kwesi.a@example.com', '0240005678', DATE '2025-02-20');

INSERT INTO plan (plan_code, billing_basis) VALUES
    ('MONTHLY', 'per month'),
    ('CLASS_PACK', 'per 10 classes'),
    ('PAY_AS_YOU_GO', 'per class');

INSERT INTO plan_price (plan_id, price_ghs, valid_from, set_by, set_at)
SELECT p.plan_id, v.price_ghs, DATE '2025-01-01', s.staff_id, TIMESTAMP '2025-01-01 00:00'
FROM (VALUES
    ('MONTHLY', 200.00),
    ('CLASS_PACK', 180.00),
    ('PAY_AS_YOU_GO', 25.00)
) AS v (plan_code, price_ghs)
JOIN plan p ON p.plan_code = v.plan_code
JOIN staff s ON s.full_name = 'Spreadsheet import';

-- Starting plans: the old plan for members with a logged change, otherwise the current plan.
INSERT INTO membership (member_id, plan_id, valid_from, recorded_by, recorded_at)
SELECT m.member_id, p.plan_id, m.joined_on, s.staff_id, TIMESTAMP '2025-01-01 00:00'
FROM (VALUES
    ('ama.d@example.com', 'MONTHLY'),
    ('kwame.o@example.com', 'PAY_AS_YOU_GO'),
    ('akosua.m@example.com', 'CLASS_PACK'),
    ('esi.q@example.com', 'CLASS_PACK'),
    ('yaw.a@example.com', 'CLASS_PACK'),
    ('efua.s@example.com', 'MONTHLY'),
    ('nana.a@example.com', 'PAY_AS_YOU_GO'),
    ('yaa.b@example.com', 'MONTHLY'),
    ('kofi.a@example.com', 'CLASS_PACK'),
    ('kojo.a@example.com', 'PAY_AS_YOU_GO'),
    ('abena.o@example.com', 'MONTHLY'),
    ('adwoa.b@example.com', 'MONTHLY'),
    ('kwesi.a@example.com', 'PAY_AS_YOU_GO')
) AS v (email, plan_code)
JOIN member m ON lower(m.email) = v.email
JOIN plan p ON p.plan_code = v.plan_code
JOIN staff s ON s.full_name = 'Spreadsheet import';

-- The front desk's logged plan changes, credited to who made them.
INSERT INTO membership (member_id, plan_id, valid_from, recorded_by, recorded_at)
SELECT m.member_id, p.plan_id, v.changed_on, s.staff_id, v.changed_on
FROM (VALUES
    ('kwame.o@example.com', 'MONTHLY', DATE '2025-02-10', 'Esi (front desk)'),
    ('yaa.b@example.com', 'CLASS_PACK', DATE '2025-02-14', 'Owner'),
    ('akosua.m@example.com', 'MONTHLY', DATE '2025-01-25', 'Esi (front desk)')
) AS v (email, plan_code, changed_on, staff_name)
JOIN member m ON lower(m.email) = v.email
JOIN plan p ON p.plan_code = v.plan_code
JOIN staff s ON s.full_name = v.staff_name;

INSERT INTO member_note (member_id, note_text, written_by, written_at)
SELECT m.member_id, v.note_text, s.staff_id, TIMESTAMP '2025-01-01 00:00'
FROM (VALUES
    ('akosua.m@example.com', 'Knee injury, avoid high-impact moves'),
    ('esi.q@example.com', 'Asthma, keep inhaler nearby'),
    ('yaw.a@example.com', 'Wants to lose 5 kg'),
    ('nana.a@example.com', 'Pregnant, cleared by doctor for gentle classes'),
    ('yaa.b@example.com', 'Training for a 10k in April'),
    ('kofi.a@example.com', 'Prefers morning classes')
) AS v (email, note_text)
JOIN member m ON lower(m.email) = v.email
JOIN staff s ON s.full_name = 'Spreadsheet import';

INSERT INTO class_type (name) VALUES
    ('HIIT'),
    ('Pilates'),
    ('Spin'),
    ('Strength'),
    ('Yoga');

-- Edge case for question 1: the Pilates session on 2025-02-26 at 12:00 has no bookings.
INSERT INTO class_session (class_type_id, trainer_id, starts_at, capacity)
SELECT ct.class_type_id, s.staff_id, v.starts_at, v.capacity
FROM (VALUES
    ('Yoga', 'Comfort A.', TIMESTAMP '2025-01-20 07:00', 12),
    ('HIIT', 'Daniel K.', TIMESTAMP '2025-02-03 07:00', 10),
    ('Pilates', 'Comfort A.', TIMESTAMP '2025-02-04 12:00', 8),
    ('Yoga', 'Comfort A.', TIMESTAMP '2025-02-05 18:00', 12),
    ('Spin', 'Daniel K.', TIMESTAMP '2025-02-06 07:00', 10),
    ('Strength', 'Priscilla O.', TIMESTAMP '2025-02-07 12:00', 8),
    ('Yoga', 'Comfort A.', TIMESTAMP '2025-02-10 12:00', 12),
    ('Spin', 'Daniel K.', TIMESTAMP '2025-02-11 18:00', 10),
    ('Strength', 'Priscilla O.', TIMESTAMP '2025-02-12 07:00', 8),
    ('HIIT', 'Daniel K.', TIMESTAMP '2025-02-13 12:00', 10),
    ('Pilates', 'Comfort A.', TIMESTAMP '2025-02-14 18:00', 8),
    ('Strength', 'Priscilla O.', TIMESTAMP '2025-02-17 18:00', 8),
    ('HIIT', 'Daniel K.', TIMESTAMP '2025-02-18 07:00', 10),
    ('Pilates', 'Comfort A.', TIMESTAMP '2025-02-19 12:00', 8),
    ('Yoga', 'Comfort A.', TIMESTAMP '2025-02-20 18:00', 12),
    ('Spin', 'Daniel K.', TIMESTAMP '2025-02-21 07:00', 10),
    ('Pilates', 'Comfort A.', TIMESTAMP '2025-02-24 07:00', 8),
    ('Yoga', 'Comfort A.', TIMESTAMP '2025-02-25 12:00', 12),
    ('Spin', 'Daniel K.', TIMESTAMP '2025-02-26 18:00', 10),
    ('Strength', 'Priscilla O.', TIMESTAMP '2025-02-27 07:00', 8),
    ('Pilates', 'Comfort A.', TIMESTAMP '2025-02-26 12:00', 8)
) AS v (class_type, trainer, starts_at, capacity)
JOIN class_type ct ON ct.name = v.class_type
JOIN staff s ON s.full_name = v.trainer;

-- Seats are numbered per session in export order (MODEL.md A15).
INSERT INTO booking (booking_id, member_id, session_id, session_capacity, seat_no, booked_at,
                     status)
OVERRIDING SYSTEM VALUE
SELECT v.booking_id, m.member_id, cs.session_id, cs.capacity,
       row_number() OVER (PARTITION BY cs.session_id ORDER BY v.booking_id), cs.starts_at,
       'booked'
FROM (VALUES
    (1, 'ama.d@example.com', 'HIIT', TIMESTAMP '2025-02-03 07:00'),
    (2, 'kwame.o@example.com', 'HIIT', TIMESTAMP '2025-02-03 07:00'),
    (3, 'akosua.m@example.com', 'HIIT', TIMESTAMP '2025-02-03 07:00'),
    (4, 'esi.q@example.com', 'HIIT', TIMESTAMP '2025-02-03 07:00'),
    (5, 'yaw.a@example.com', 'HIIT', TIMESTAMP '2025-02-03 07:00'),
    (6, 'kwame.o@example.com', 'Pilates', TIMESTAMP '2025-02-04 12:00'),
    (7, 'ama.d@example.com', 'Pilates', TIMESTAMP '2025-02-04 12:00'),
    (8, 'akosua.m@example.com', 'Pilates', TIMESTAMP '2025-02-04 12:00'),
    (9, 'efua.s@example.com', 'Pilates', TIMESTAMP '2025-02-04 12:00'),
    (10, 'yaw.a@example.com', 'Pilates', TIMESTAMP '2025-02-04 12:00'),
    (11, 'esi.q@example.com', 'Yoga', TIMESTAMP '2025-02-05 18:00'),
    (12, 'kwame.o@example.com', 'Yoga', TIMESTAMP '2025-02-05 18:00'),
    (13, 'ama.d@example.com', 'Yoga', TIMESTAMP '2025-02-05 18:00'),
    (14, 'yaw.a@example.com', 'Yoga', TIMESTAMP '2025-02-05 18:00'),
    (15, 'nana.a@example.com', 'Yoga', TIMESTAMP '2025-02-05 18:00'),
    (16, 'akosua.m@example.com', 'Yoga', TIMESTAMP '2025-02-05 18:00'),
    (17, 'yaa.b@example.com', 'Yoga', TIMESTAMP '2025-02-05 18:00'),
    (18, 'kofi.a@example.com', 'Yoga', TIMESTAMP '2025-02-05 18:00'),
    (19, 'efua.s@example.com', 'Yoga', TIMESTAMP '2025-02-05 18:00'),
    (20, 'nana.a@example.com', 'Spin', TIMESTAMP '2025-02-06 07:00'),
    (21, 'akosua.m@example.com', 'Spin', TIMESTAMP '2025-02-06 07:00'),
    (22, 'efua.s@example.com', 'Spin', TIMESTAMP '2025-02-06 07:00'),
    (23, 'yaw.a@example.com', 'Spin', TIMESTAMP '2025-02-06 07:00'),
    (24, 'ama.d@example.com', 'Spin', TIMESTAMP '2025-02-06 07:00'),
    (25, 'kofi.a@example.com', 'Yoga', TIMESTAMP '2025-02-10 12:00'),
    (26, 'kwame.o@example.com', 'Yoga', TIMESTAMP '2025-02-10 12:00'),
    (27, 'yaw.a@example.com', 'Yoga', TIMESTAMP '2025-02-10 12:00'),
    (28, 'efua.s@example.com', 'Yoga', TIMESTAMP '2025-02-10 12:00'),
    (29, 'akosua.m@example.com', 'Yoga', TIMESTAMP '2025-02-10 12:00'),
    (30, 'yaa.b@example.com', 'Spin', TIMESTAMP '2025-02-11 18:00'),
    (31, 'nana.a@example.com', 'Spin', TIMESTAMP '2025-02-11 18:00'),
    (32, 'yaw.a@example.com', 'Strength', TIMESTAMP '2025-02-12 07:00'),
    (33, 'efua.s@example.com', 'Strength', TIMESTAMP '2025-02-12 07:00'),
    (34, 'yaa.b@example.com', 'HIIT', TIMESTAMP '2025-02-13 12:00'),
    (35, 'nana.a@example.com', 'HIIT', TIMESTAMP '2025-02-13 12:00'),
    (36, 'efua.s@example.com', 'HIIT', TIMESTAMP '2025-02-13 12:00'),
    (37, 'kofi.a@example.com', 'HIIT', TIMESTAMP '2025-02-13 12:00'),
    (38, 'ama.d@example.com', 'HIIT', TIMESTAMP '2025-02-13 12:00'),
    (39, 'ama.d@example.com', 'Pilates', TIMESTAMP '2025-02-14 18:00'),
    (40, 'kwame.o@example.com', 'Pilates', TIMESTAMP '2025-02-14 18:00'),
    (41, 'esi.q@example.com', 'Pilates', TIMESTAMP '2025-02-14 18:00'),
    (42, 'nana.a@example.com', 'Pilates', TIMESTAMP '2025-02-14 18:00'),
    (43, 'efua.s@example.com', 'Pilates', TIMESTAMP '2025-02-14 18:00'),
    (44, 'akosua.m@example.com', 'Strength', TIMESTAMP '2025-02-17 18:00'),
    (45, 'nana.a@example.com', 'Strength', TIMESTAMP '2025-02-17 18:00'),
    (46, 'ama.d@example.com', 'Strength', TIMESTAMP '2025-02-17 18:00'),
    (47, 'efua.s@example.com', 'Strength', TIMESTAMP '2025-02-17 18:00'),
    (48, 'kwame.o@example.com', 'Strength', TIMESTAMP '2025-02-17 18:00'),
    (49, 'kofi.a@example.com', 'HIIT', TIMESTAMP '2025-02-18 07:00'),
    (50, 'efua.s@example.com', 'HIIT', TIMESTAMP '2025-02-18 07:00'),
    (51, 'kwame.o@example.com', 'HIIT', TIMESTAMP '2025-02-18 07:00'),
    (52, 'yaa.b@example.com', 'HIIT', TIMESTAMP '2025-02-18 07:00'),
    (53, 'efua.s@example.com', 'Pilates', TIMESTAMP '2025-02-19 12:00'),
    (54, 'nana.a@example.com', 'Pilates', TIMESTAMP '2025-02-19 12:00'),
    (55, 'akosua.m@example.com', 'Pilates', TIMESTAMP '2025-02-19 12:00'),
    (56, 'esi.q@example.com', 'Pilates', TIMESTAMP '2025-02-19 12:00'),
    (57, 'efua.s@example.com', 'Yoga', TIMESTAMP '2025-02-20 18:00'),
    (58, 'esi.q@example.com', 'Yoga', TIMESTAMP '2025-02-20 18:00'),
    (59, 'yaw.a@example.com', 'Yoga', TIMESTAMP '2025-02-20 18:00'),
    (60, 'nana.a@example.com', 'Yoga', TIMESTAMP '2025-02-20 18:00'),
    (61, 'akosua.m@example.com', 'Spin', TIMESTAMP '2025-02-21 07:00'),
    (62, 'nana.a@example.com', 'Spin', TIMESTAMP '2025-02-21 07:00'),
    (63, 'yaw.a@example.com', 'Spin', TIMESTAMP '2025-02-21 07:00'),
    (64, 'esi.q@example.com', 'Pilates', TIMESTAMP '2025-02-24 07:00'),
    (65, 'yaa.b@example.com', 'Pilates', TIMESTAMP '2025-02-24 07:00'),
    (66, 'efua.s@example.com', 'Pilates', TIMESTAMP '2025-02-24 07:00'),
    (67, 'kofi.a@example.com', 'Pilates', TIMESTAMP '2025-02-24 07:00'),
    (68, 'yaw.a@example.com', 'Pilates', TIMESTAMP '2025-02-24 07:00'),
    (69, 'kwame.o@example.com', 'Pilates', TIMESTAMP '2025-02-24 07:00'),
    (70, 'akosua.m@example.com', 'Yoga', TIMESTAMP '2025-02-25 12:00'),
    (71, 'ama.d@example.com', 'Yoga', TIMESTAMP '2025-02-25 12:00'),
    (72, 'nana.a@example.com', 'Yoga', TIMESTAMP '2025-02-25 12:00'),
    (73, 'esi.q@example.com', 'Yoga', TIMESTAMP '2025-02-25 12:00'),
    (74, 'kwame.o@example.com', 'Yoga', TIMESTAMP '2025-02-25 12:00'),
    (75, 'efua.s@example.com', 'Yoga', TIMESTAMP '2025-02-25 12:00'),
    (76, 'kofi.a@example.com', 'Spin', TIMESTAMP '2025-02-26 18:00'),
    (77, 'yaa.b@example.com', 'Spin', TIMESTAMP '2025-02-26 18:00'),
    (78, 'nana.a@example.com', 'Spin', TIMESTAMP '2025-02-26 18:00'),
    (79, 'yaa.b@example.com', 'Strength', TIMESTAMP '2025-02-27 07:00'),
    (80, 'efua.s@example.com', 'Strength', TIMESTAMP '2025-02-27 07:00'),
    (81, 'yaw.a@example.com', 'Strength', TIMESTAMP '2025-02-27 07:00'),
    (82, 'akosua.m@example.com', 'Strength', TIMESTAMP '2025-02-27 07:00'),
    (83, 'nana.a@example.com', 'Strength', TIMESTAMP '2025-02-27 07:00'),
    (84, 'kojo.a@example.com', 'Yoga', TIMESTAMP '2025-01-20 07:00'),
    (85, 'abena.o@example.com', 'Yoga', TIMESTAMP '2025-01-20 07:00'),
    (86, 'akosua.m@example.com', 'Strength', TIMESTAMP '2025-02-07 12:00'),
    (87, 'kwame.o@example.com', 'Strength', TIMESTAMP '2025-02-07 12:00'),
    (88, 'yaa.b@example.com', 'Strength', TIMESTAMP '2025-02-07 12:00'),
    (89, 'kofi.a@example.com', 'Strength', TIMESTAMP '2025-02-07 12:00'),
    (90, 'efua.s@example.com', 'Strength', TIMESTAMP '2025-02-07 12:00'),
    (91, 'nana.a@example.com', 'Strength', TIMESTAMP '2025-02-07 12:00'),
    (92, 'ama.d@example.com', 'Strength', TIMESTAMP '2025-02-07 12:00'),
    (93, 'yaw.a@example.com', 'Strength', TIMESTAMP '2025-02-07 12:00')
) AS v (booking_id, email, class_type, starts_at)
JOIN member m ON lower(m.email) = v.email
JOIN class_type ct ON ct.name = v.class_type
JOIN class_session cs ON cs.class_type_id = ct.class_type_id AND cs.starts_at = v.starts_at;

-- Kept export IDs bypass the identity counter, so move it past every export ID (including the
-- two left out) so a new booking never reuses an ID the evidence refers to.
SELECT setval(pg_get_serial_sequence('booking', 'booking_id'), 95);
