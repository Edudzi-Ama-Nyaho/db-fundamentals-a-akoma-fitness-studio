# Akoma Fitness Studio: data model

This file holds the conceptual ERD, the logical ERD and the ambiguity log. It is committed
before any schema file, so the model is fixed before the build starts.

**Evidence it is based on:** the raw exports in `data/`, loaded unchanged into a scratch schema
(see `evidence/`). The exports describe 11 people, 20 class sessions and 3 trainers across 95
booking rows, and they already break the studio's one rule: the Strength session on 2025-02-07
has capacity 8 and 9 bookings.

## 1. Conceptual ERD

The things the studio keeps facts about, and how they relate. No columns at this level.

```mermaid
erDiagram
  MEMBER ||--o{ BOOKING : makes
  CLASS_SESSION ||--o{ BOOKING : "is booked in"
  CLASS_TYPE ||--o{ CLASS_SESSION : "is scheduled as"
  STAFF ||--o{ CLASS_SESSION : "leads (as trainer)"
  MEMBER ||--|{ MEMBERSHIP : holds
  PLAN ||--o{ MEMBERSHIP : "is taken in"
  PLAN ||--|{ PLAN_PRICE : "is priced at"
  STAFF ||--o{ MEMBERSHIP : records
  STAFF ||--o{ PLAN_PRICE : sets
  BOOKING ||--o{ BOOKING_AUDIT : "is audited by"
  STAFF ||--o{ BOOKING_AUDIT : makes
  MEMBER ||--o{ MEMBER_NOTE : "has"
  STAFF ||--o{ MEMBER_NOTE : writes
  MEMBER ||--o{ WAITLIST_ENTRY : "waits as"
  CLASS_SESSION ||--o{ WAITLIST_ENTRY : "is waited for in"
  STAFF ||--o{ WAITLIST_ENTRY : adds
  BOOKING |o--o| WAITLIST_ENTRY : "is given through"
```

How to read it:
- A member makes **zero or many** bookings; a class session has **zero or many** bookings. Zero
  matters: question 1 lists sessions nobody booked, and question 3 lists members who never booked.
- Every booking is for **exactly one** member and **exactly one** session. The booking resolves
  the many-to-many between members and sessions, and is an entity in its own right because the
  studio disputes, changes and audits bookings.
- A member holds **one or many** membership periods over time, each on **exactly one** plan.
  That is the plan history the export loses.
- A plan has **one or many** prices over time, each set by a member of staff.

**History and audit (course chapter 8):** plan prices and memberships use *one row per version*:
a change adds a row with the date it takes effect and never updates the old one, so any past date
can be answered. Booking changes use an *audit table* recording the operation, who made it, when,
and the old and new values. Bookings themselves are cancelled, never deleted.

## 2. Logical ERD

Attributes, primary keys (PK), foreign keys (FK) and unique keys (UK). Types are kept independent
of any database; the physical types are chosen in the schema.

```mermaid
erDiagram
  STAFF {
    id staff_id PK
    text full_name
    text role "trainer, front desk, owner or system"
  }
  MEMBER {
    id member_id PK
    text full_name
    text email UK "unique ignoring capitals"
    text phone
    date joined_on
  }
  PLAN {
    id plan_id PK
    text plan_code UK "MONTHLY, CLASS_PACK, PAY_AS_YOU_GO"
    text billing_basis "per month, per 10 classes, per class"
  }
  PLAN_PRICE {
    id plan_price_id PK
    id plan_id FK
    money price_ghs
    date valid_from "unique per plan"
    id set_by FK "staff"
    datetime set_at
  }
  MEMBERSHIP {
    id membership_id PK
    id member_id FK
    id plan_id FK
    date valid_from "unique per member"
    id recorded_by FK "staff"
    datetime recorded_at
  }
  CLASS_TYPE {
    id class_type_id PK
    text name UK "Yoga, Spin, HIIT, Pilates, Strength"
  }
  CLASS_SESSION {
    id session_id PK
    id class_type_id FK
    id trainer_id FK "staff"
    datetime starts_at
    int capacity
  }
  BOOKING {
    id booking_id PK
    id member_id FK
    id session_id FK
    int session_capacity FK "copy of the session's capacity (A15)"
    int seat_no "1 to capacity while booked (A15)"
    datetime booked_at
    text status "booked or cancelled"
  }
  BOOKING_AUDIT {
    id audit_id PK
    id booking_id FK
    text operation "created, changed or cancelled"
    text old_status
    text new_status
    id changed_by FK "staff"
    datetime changed_at
  }
  WAITLIST_ENTRY {
    id entry_id PK
    id member_id FK
    id session_id FK
    datetime joined_at "queue order (A18)"
    id added_by FK "staff"
    text status "waiting, booked or withdrawn"
    id booking_id FK "the seat given; empty while waiting"
    datetime informed_at "when staff told the member"
  }
  MEMBER_NOTE {
    id note_id PK
    id member_id FK
    text note_text
    id written_by FK "staff"
    datetime written_at
  }
  MEMBER ||--o{ BOOKING : makes
  CLASS_SESSION ||--o{ BOOKING : "is booked in"
  CLASS_TYPE ||--o{ CLASS_SESSION : "is scheduled as"
  STAFF ||--o{ CLASS_SESSION : leads
  MEMBER ||--|{ MEMBERSHIP : holds
  PLAN ||--o{ MEMBERSHIP : "is taken in"
  PLAN ||--|{ PLAN_PRICE : "is priced at"
  STAFF ||--o{ MEMBERSHIP : records
  STAFF ||--o{ PLAN_PRICE : sets
  BOOKING ||--o{ BOOKING_AUDIT : "is audited by"
  STAFF ||--o{ BOOKING_AUDIT : makes
  MEMBER ||--o{ MEMBER_NOTE : has
  STAFF ||--o{ MEMBER_NOTE : writes
  MEMBER ||--o{ WAITLIST_ENTRY : "waits as"
  CLASS_SESSION ||--o{ WAITLIST_ENTRY : "is waited for in"
  STAFF ||--o{ WAITLIST_ENTRY : adds
  BOOKING |o--o| WAITLIST_ENTRY : "is given through"
```

**The rules the model must make true** (enforced in the schema, not left to the application):
1. A session never has more active bookings than its capacity. *(The studio's one rule; how, see A15.)*
2. A member has at most one active booking per session.
3. A trainer never leads two sessions that start at the same time.
4. Two members never share an email address, whatever the capitals.
5. A member has at most one membership starting on a given date, and a plan at most one price
   starting on a given date. Each version runs until the next one starts, so versions can't overlap.
6. Bookings are cancelled, never deleted, so the booking history survives.
7. *(The improvement, A16 to A18.)* A member waits at most once for the same session; a waitlist
   entry is "booked" exactly when it names the booking it was given, and only then can it be
   marked as told.

**Which question each part answers:**

| Question | Answered through |
|---|---|
| 1. How full was each February session | `CLASS_SESSION` with its active `BOOKING` rows and `capacity`, keeping sessions with none |
| 2. Trainers ranked by February bookings | `STAFF` (as trainer) through `CLASS_SESSION` to `BOOKING` |
| 3. Members with no booking in the last 30 days | `MEMBER` with its `BOOKING` rows in the window, keeping members with none |
| 4. Kwame Owusu's bookings and his plan at each | `BOOKING` to `CLASS_SESSION`, and his latest `MEMBERSHIP` with `valid_from` on or before the booking date |
| 5. Yaa Boateng's plan on 2025-02-01 | Her latest `MEMBERSHIP` with `valid_from` on or before that date |
| Who changed a price or booking, and when | `PLAN_PRICE.set_by` and `set_at`; `BOOKING_AUDIT` |

## 3. Ambiguity log

| What the brief leaves unclear | Decision | Why |
|---|---|---|
| A1. The rubric's must-never example is "a tutor or room booked twice", but the brief and `BUSINESS_QUESTIONS.md` only name class capacity, and the data has no rooms. | Enforce capacity, and also refuse a trainer leading two sessions at the same time. Rooms are not modelled. | Capacity is the rule the business named. A trainer can't be in two places at once, and refusing it costs one constraint. Rooms were rejected because the business never mentions them and the data has none. |
| A2. The export has no session ID; "HIIT" appears on many rows with different dates. | Split into class type (Yoga, Spin...) and class session (one dated, timed class with a trainer and capacity). | Question 1 counts per session, and needs sessions nobody booked. One class table was rejected: the class name would repeat on every session, an update anomaly. |
| A3. The export has no time a booking was made, so "the ninth booking" for the overbooked Strength class assumes booking IDs rise in booking order. | Record `booked_at` on every booking. For the given data, the seed keeps the export's booking IDs and sets `booked_at` to the session's start, and records both assumptions. | Disputes need to know when a booking was made. Relying on ID order alone was rejected: IDs show insertion order, not time. |
| A4. Kwame Owusu appears as `kwame.o@example.com` and `KWAME.O@example.com`. What identifies a member? | A generated member ID is the primary key; email is unique ignoring capitals. Kwame is one member. | The ID never changes, so bookings stay linked if an email changes. Email as the primary key was rejected: the export shows emails are typed inconsistently. |
| A5. Question 3 includes members who never booked; the export has no sign-up date. | Record `joined_on` on every member. | It lets the owner tell "never came" from "joined yesterday". The export has no join dates, so imported members are seeded as joining on 2025-01-01, before the earliest record, and the seed says so. |
| A6. Kwame has two bookings for the same session (6 and 95), one under each email. | One active booking per member per session; a cancelled booking can be rebooked. Booking 95 is dropped when seeding. | A second booking would take a second seat and inflate question 1's counts. Allowing it (for guests) was rejected: the brief never mentions guests. |
| A7. Every class type in the sample has one capacity. Does capacity belong to the type or the session? | Capacity is on the session. | The rule is checked per session, and the coming virtual classes may have a different limit. Capacity on the type was rejected: it would force every session of a type to the same limit. |
| A8. "Who changed it" needs a person; the exports record "Front desk (Esi)" and "Owner" as text. | One staff table with a role (trainer, front desk, owner). Sessions and every change record link to it. | One person is one row, even if a trainer also edits a booking. Free text was rejected: "Esi" and "Front desk (Esi)" would count as different people. Separate trainer and staff tables were rejected for the same reason. |
| A9. Which plan applies to a booking made on the day of a plan change? Kwame changed plan on 2025-02-10 and booked that day. | A plan change takes effect from the start of its date: the plan in force is the latest one with `valid_from` on or before the booking date. | The front-desk log records a date with no time, so the whole day goes to the new plan. Splitting the day was rejected: there is no time to split it by. |
| A10. "No booking in the last 30 days", with today as 2025-02-28. | The window is sessions from 2025-01-29 to 2025-02-28, inclusive. Cancelled bookings don't count as activity. | Thirty days back from the 28th is the 29th. A cancelled booking means the member didn't come. |
| A11. The studio is about to offer virtual classes, joined online. How does the model take that on without a rebuild? | Nothing is built for virtual classes yet. When they launch, a new script adds one new table, `virtual_session`, whose `session_id` is both its primary key and a foreign key to `class_session`, with the join link; a session is virtual exactly when it has a row there (one to zero-or-one). | No existing table, query or Java class changes: bookings, capacity, the waitlist and all five questions work for a virtual session as they are. Only new files are added (open/closed, §12.2). A `delivery_mode` column now was rejected: it builds ahead of need (YAGNI). Adding one later was rejected too: it would modify an existing table and every insert that names its columns. |
| A12. The free-form notes include safety information (asthma, pregnancy) as well as preferences. Where do they live? | Provisionally in PostgreSQL, in their own table linked to the member, with an author and a date. Final reasoning is in the design rationale. | Safety notes must stay linked to the right member and be backed up with everything else, without a second system for a small studio to run. |
| A13. Should the plan (or price) be copied onto each booking when it is made? | No. The plan at any date is read from the membership history. | The brief asks which plan a member was on, and the version table answers that. Copying it onto bookings was rejected: the brief doesn't ask the database to record payments, so there is no charge to store, and a second copy could disagree with the history. |
| A14. Most imported records don't say who made them: members' starting plans, the plan prices and the existing notes. Only the three plan changes name a person. | One staff row for the migration ("Spreadsheet import", role system). Every imported record with no named person links to it. | "Who made it" stays mandatory, so every future change must name a real person, and the history says honestly where old records came from. Making the link optional was rejected: new changes could then be saved with no name. Crediting the owner was rejected: it would be a guess. |
| A15. How does the database itself refuse a booking past capacity? A CHECK can only see its own row, and capacity lives on the session. | Every active booking holds a seat numbered 1 to capacity. A CHECK refuses a seat above capacity, and a partial unique index (course chapter 4) refuses two active bookings on one seat. The booking keeps a copy of the session's capacity so the CHECK can see it; a composite foreign key with ON UPDATE CASCADE keeps the copy equal to the session's capacity. | It uses constraints only, so every route into the database obeys it, and two people booking the last seat at once can't both succeed. The copy is a deliberate exception to 3NF: it depends on the session, not the booking, but the foreign key means it can never disagree. A trigger that counts bookings was rejected: it keeps strict 3NF, but it needs procedural code and a lock to be safe under concurrent bookings. |
| A16. The improvement. A member turned away from a full class just gets "no" (booking 94: Esi Quaye), and the owner can't see demand beyond capacity. | A waitlist: when a booking is refused because the class is full, the member is asked and can join the session's waitlist. It is added in a new script (`sql/05-waitlist.sql`), so the core schema is not modified. Entries are never deleted; a member who changes their mind is withdrawn. | The member keeps a chance at the class, and a long waitlist shows the owner which classes need another session or more capacity. A separate script keeps the core schema closed to change. Recurring bookings and a dispute view were considered and left as next steps, to keep one improvement finished and tested. |
| A17. When a seat opens, should the first member waiting be offered it or booked into it? | Booked automatically, in the same transaction that opens the seat, through the same INSERT that checks capacity: on a cancellation, and when staff fill the seats a capacity increase opens (`fillFreeSeats`). If the database refuses because the seat is already gone, only the hand-over is undone (a savepoint) and the cancellation still stands. The entry records `informed_at` once staff have told the member, who can then cancel. | The learner's decision: the seat is never left empty while someone waits, and it can't be given twice. Offering first was rejected: the seat would sit empty until the member replied. Sending the message itself (SMS or email) is outside the database; staff tell the member and record when. |
| A18. In what order are waiting members booked? | Earliest `joined_at` first, skipping anyone who already holds a seat in that session. | First come, first served is the rule members expect and staff can explain. The waiting entry is locked while the seat is given, so two cancellations at once can't give one member two seats. |
| A19. Can a member join the waitlist of a class that still has a free seat? | No. The waitlist INSERT adds the entry only while the session is full, checked in the same statement; otherwise it is refused with "book it instead". | Waiting for a class with a free seat would leave the member out while someone else books it. It is enforced in the data-access layer's INSERT, not by a database constraint: like capacity, it spans rows in two tables, and a trigger was rejected for the same reasons as in A15. Raw SQL that bypasses the Java layer could still add such an entry; the next cancellation or fill would then serve that member first. |
