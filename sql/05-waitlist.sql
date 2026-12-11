-- The one improvement: a waitlist for full classes. Run after 01-schema.sql and 02-seed.sql.
-- Added as a new script, so the core schema in 01 is not modified (open/closed, MODEL.md A16).
SET search_path TO akoma;

-- One row is one member waiting for one session. Rows are never deleted: a member who no longer
-- wants the place is withdrawn, so the studio keeps the history of who waited (MODEL.md A16).
CREATE TABLE waitlist_entry (
    entry_id     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id    bigint NOT NULL REFERENCES member ON DELETE RESTRICT,
    session_id   bigint NOT NULL REFERENCES class_session ON DELETE RESTRICT,
    joined_at    timestamp NOT NULL DEFAULT localtimestamp,
    added_by     bigint NOT NULL REFERENCES staff ON DELETE RESTRICT,
    status       text NOT NULL DEFAULT 'waiting'
                 CHECK (status IN ('waiting', 'booked', 'withdrawn')),
    booking_id   bigint UNIQUE REFERENCES booking ON DELETE RESTRICT,
    informed_at  timestamp,
    -- A booked entry always names the booking it was given, and only a booked entry does (MODEL.md
    -- A17).
    CONSTRAINT booked_entry_has_booking CHECK ((status = 'booked') = (booking_id IS NOT NULL)),
    -- Staff can only have told a member about a seat they were actually given (MODEL.md A17).
    CONSTRAINT informed_only_when_booked CHECK (informed_at IS NULL OR status = 'booked')
);

-- A member waits at most once for the same session at a time.
CREATE UNIQUE INDEX one_waiting_entry_per_member
    ON waitlist_entry (member_id, session_id) WHERE status = 'waiting';
