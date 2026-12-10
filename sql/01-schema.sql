-- Akoma Fitness Studio: physical schema (3NF), built from the logical ERD in MODEL.md.
-- Rebuilds from scratch: dropping the akoma schema removes every table in it, and nothing else.
DROP SCHEMA IF EXISTS akoma CASCADE;
CREATE SCHEMA akoma;
SET search_path TO akoma;

-- Everyone who leads a class or changes a record. One person is one row, whatever their job (A8).
CREATE TABLE staff (
    staff_id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name  text NOT NULL CHECK (btrim(full_name) <> ''),
    role       text NOT NULL CHECK (role IN ('trainer', 'front_desk', 'owner', 'system'))
);

CREATE TABLE member (
    member_id  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name  text NOT NULL CHECK (btrim(full_name) <> ''),
    email      text NOT NULL CHECK (email LIKE '_%@_%'),
    phone      text,
    joined_on  date NOT NULL
);

-- Two members can't share an email, whatever the capitals (A4: Kwame Owusu's two spellings).
CREATE UNIQUE INDEX member_email_unique ON member (lower(email));

CREATE TABLE plan (
    plan_id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plan_code      text NOT NULL UNIQUE CHECK (btrim(plan_code) <> ''),
    billing_basis  text NOT NULL CHECK (btrim(billing_basis) <> '')
);

-- One row per price version (course chapter 8): a price change adds a row, never updates one.
-- Plans and the staff who set prices can't be deleted while their price history exists.
CREATE TABLE plan_price (
    plan_price_id  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plan_id        bigint NOT NULL REFERENCES plan ON DELETE RESTRICT,
    price_ghs      numeric(10, 2) NOT NULL CHECK (price_ghs > 0),
    valid_from     date NOT NULL,
    set_by         bigint NOT NULL REFERENCES staff ON DELETE RESTRICT,
    set_at         timestamp NOT NULL,
    UNIQUE (plan_id, valid_from)
);

-- One row per plan a member has been on, from the date it took effect (chapter 8, A9).
-- Members, plans and recorders can't be deleted while this history refers to them.
CREATE TABLE membership (
    membership_id  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id      bigint NOT NULL REFERENCES member ON DELETE RESTRICT,
    plan_id        bigint NOT NULL REFERENCES plan ON DELETE RESTRICT,
    valid_from     date NOT NULL,
    recorded_by    bigint NOT NULL REFERENCES staff ON DELETE RESTRICT,
    recorded_at    timestamp NOT NULL,
    UNIQUE (member_id, valid_from)
);

CREATE TABLE class_type (
    class_type_id  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name           text NOT NULL UNIQUE CHECK (btrim(name) <> '')
);

-- Capacity lives on the session (A7); a virtual session is a new delivery_mode value (A11).
-- A trainer can't lead two sessions starting at the same time (A1).
CREATE TABLE class_session (
    session_id     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    class_type_id  bigint NOT NULL REFERENCES class_type ON DELETE RESTRICT,
    trainer_id     bigint NOT NULL REFERENCES staff ON DELETE RESTRICT,
    starts_at      timestamp NOT NULL,
    capacity       integer NOT NULL CHECK (capacity > 0),
    delivery_mode  text NOT NULL DEFAULT 'in_person'
                   CHECK (delivery_mode IN ('in_person', 'virtual')),
    UNIQUE (trainer_id, starts_at),
    UNIQUE (session_id, capacity)
);

-- Bookings are cancelled, never deleted, so a member's booking history survives (brief).
--
-- THE CAPACITY RULE (the studio's one rule; A15). Every active booking holds a seat numbered
-- from 1 to the session's capacity:
--   * the CHECK refuses seat 9 in an 8-place class;
--   * the partial unique index below refuses two active bookings on the same seat;
--   so a session can never hold more active bookings than its capacity, from any route in.
-- A CHECK can only see its own row, so the booking keeps a copy of the session's capacity.
-- The composite foreign key stops the copy ever disagreeing: it must match the session's
-- capacity, and ON UPDATE CASCADE carries a capacity change to every booking, where the CHECK
-- refuses a cut below a seat already taken. A cancelled booking gives its seat back (no seat).
CREATE TABLE booking (
    booking_id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id         bigint NOT NULL REFERENCES member ON DELETE RESTRICT,
    session_id        bigint NOT NULL,
    session_capacity  integer NOT NULL,
    seat_no           integer,
    booked_at         timestamp NOT NULL DEFAULT localtimestamp,
    status            text NOT NULL DEFAULT 'booked' CHECK (status IN ('booked', 'cancelled')),
    FOREIGN KEY (session_id, session_capacity)
        REFERENCES class_session (session_id, capacity)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT seat_within_capacity CHECK (seat_no BETWEEN 1 AND session_capacity),
    CONSTRAINT seat_only_while_booked CHECK ((status = 'booked') = (seat_no IS NOT NULL))
);

-- No seat holds two active bookings: with the CHECK above, this caps a session at capacity.
CREATE UNIQUE INDEX one_active_booking_per_seat
    ON booking (session_id, seat_no) WHERE status = 'booked';

-- A member holds at most one active booking per session (A6); a cancelled one can be rebooked.
CREATE UNIQUE INDEX one_active_booking_per_member
    ON booking (member_id, session_id) WHERE status = 'booked';

-- Who changed a booking, what changed and when (chapter 8 audit table).
-- The audit outlives nothing it describes: a booking with audit rows can't be deleted.
CREATE TABLE booking_audit (
    audit_id    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    booking_id  bigint NOT NULL REFERENCES booking ON DELETE RESTRICT,
    operation   text NOT NULL CHECK (operation IN ('created', 'changed', 'cancelled')),
    old_status  text CHECK (old_status IN ('booked', 'cancelled')),
    new_status  text CHECK (new_status IN ('booked', 'cancelled')),
    changed_by  bigint NOT NULL REFERENCES staff ON DELETE RESTRICT,
    changed_at  timestamp NOT NULL DEFAULT localtimestamp
);

-- Notes are about one member and mean nothing without them, so they go if the member is
-- deleted: private health details shouldn't outlive the member record (A12).
CREATE TABLE member_note (
    note_id     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id   bigint NOT NULL REFERENCES member ON DELETE CASCADE,
    note_text   text NOT NULL CHECK (btrim(note_text) <> ''),
    written_by  bigint NOT NULL REFERENCES staff ON DELETE RESTRICT,
    written_at  timestamp NOT NULL DEFAULT localtimestamp
);
