# Akoma Fitness Studio: design rationale

Why the data model and schema look the way they do: the key modelling decisions, the
normalisation to third normal form (3NF) table by table, how the schema takes on virtual classes
without a rebuild, and where the free-form member notes belong. Decision numbers (A1 to A19)
refer to the ambiguity log in `MODEL.md`, which holds the full reasoning for each.

## 1. Summary

1. **The one rule is made true by the database itself.** Every active booking holds a seat
   numbered 1 to the session's capacity; a CHECK refuses a seat above capacity and a partial
   unique index refuses two active bookings on one seat, so no route into the database can
   overbook a class (A15). `sql/03-rule-checks.sql` shows the refusal.
2. **History is never lost.** Plans and prices are kept as one row per version with the date it
   took effect; bookings are cancelled, never deleted; every booking change is audited with who
   and when (course chapter 8; A9, A13).
3. **The export is normalised to 3NF** (section 3), with one deliberate, guarded exception: the
   booking's copy of its session's capacity, which the capacity rule needs (A15).
4. **Virtual classes arrive as one new table in one new script**, with no change to any existing
   table, query or Java class (section 4; A11).
5. **The notes belong in PostgreSQL**, in their own table linked to the member (section 5; A12).
6. **The one improvement is a waitlist for full classes** (section 6; A16 to A19).

## 2. Key modelling decisions

| Decision | Why | Rejected |
|---|---|---|
| A class **type** (Yoga, Spin) is separate from a scheduled **session** (A2) | Question 1 counts per session and must show sessions nobody booked, so a session must exist without bookings | One class table: the class name would repeat on every session |
| Capacity and trainer belong to the **session** (A7) | The rule is checked per session, and sessions of one type may differ | Capacity on the type: every session of a type would be forced to the same limit |
| A member is identified by a **generated ID**; email is unique ignoring capitals (A4) | The export already typed Kwame Owusu's email two ways | Email as the key: an email change would ripple into every booking |
| Plan history is **one row per version** with `valid_from` (A9, chapter 8) | "Which plan was a member on at a past date" needs every past plan; the plan in force is the latest version on or before the date | Overwriting the plan, as the export does: the old plan is lost |
| One **staff** table with a role, trainers included (A8) | "Who changed it" needs a person, and one person is one row whatever their job | Free text: "Esi" and "Front desk (Esi)" would be different people |
| **One active booking** per member per session (A6) | A second booking would take a second seat and inflate question 1 | Allowing it for guests: the brief never mentions guests |
| `booked_at` and `joined_on` recorded (A3, A5) | Disputes need when a booking was made; question 3 must tell "never came" from "joined yesterday" | Relying on booking-ID order: IDs show insertion order, not time |
| A trainer can't lead two sessions at the same time; rooms not modelled (A1) | One constraint covers the rubric's "tutor booked twice"; the business never mentions rooms | Modelling rooms the data doesn't have |

**Referential actions are business decisions** (chapter 4). Every foreign key is `ON DELETE
RESTRICT` ("this history matters": a member, plan, session or staff member can't be deleted while
records refer to them) except `member_note`, which is `ON DELETE CASCADE` ("this has no meaning on
its own": private health notes shouldn't outlive the member). The booking's composite key to its
session's capacity is `ON UPDATE CASCADE`, so a capacity change reaches every booking (A15).

## 3. Normalisation to 3NF

**The starting point.** The bookings export (`data/class_bookings.csv`) has one row per booking,
and every row repeats the member's details, the class details and the member's notes. 95 rows
describe only 11 people, 20 sessions and 3 trainers (`evidence/`). That repetition caused all
three anomalies normalisation removes, plus lost history:

| Problem | In the export | Removed by |
|---|---|---|
| **Update anomaly**: a fact stored many times must change in every copy | Kwame Owusu's email is already typed two ways across his rows | `member`: each member's details stored once |
| **Insertion anomaly**: a fact can't be stored without another | A member who never booked, or a session nobody booked, can't exist (questions 1 and 3 need both) | `member` and `class_session` exist without bookings |
| **Deletion anomaly**: removing one fact loses another | Deleting a session's only booking loses the class, its time, trainer and capacity | `class_session` and `staff` are separate from `booking` |
| **History lost** | Only the current plan is shown, so Kwame's early-February bookings show the wrong plan | `membership` keeps every plan with its start date |

**The precise rules** (chapter 3): 1NF, every column holds one value and every row has a key;
2NF, every non-key column depends on the whole key; 3NF, no non-key column depends on another
non-key column.

**Table by table.** Every table has a single-column generated primary key, so no column can
depend on only *part* of the primary key; tables that also have a composite candidate key are
checked against it too.

| Table | Key (and other candidate keys) | Why no partial or transitive dependency survives |
|---|---|---|
| `staff` | `staff_id` | Name and role describe the person only |
| `member` | `member_id` (email, ignoring capitals) | Name, phone and join date describe the member; the plan moved to `membership` and the notes to `member_note`, because they change independently |
| `plan` | `plan_id` (`plan_code`) | The billing basis describes the plan; the price moved to `plan_price` because it changes over time |
| `plan_price` | `plan_price_id` (`plan_id`, `valid_from`) | The price, who set it and when depend on the whole version, not on the plan alone |
| `membership` | `membership_id` (`member_id`, `valid_from`) | The plan and who recorded it depend on the whole version |
| `class_type` | `class_type_id` (`name`) | Only the name |
| `class_session` | `session_id` (`trainer_id`, `starts_at`) | Type, trainer, time and capacity describe the session; the trainer's name lives in `staff`, so it no longer depends on the session through the trainer |
| `booking` | `booking_id` | Member, session, seat, time and status describe the booking. **Exception:** `session_capacity` depends on `session_id`, a transitive dependency kept on purpose (below) |
| `booking_audit` | `audit_id` | Each column describes one change |
| `member_note` | `note_id` | Text, author and time describe one note |
| `waitlist_entry` | `entry_id` (`booking_id` when set) | Each column describes one member's place in one session's queue |

**The one exception, and why it is safe (A15).** A CHECK can only see its own row, so for the
database to refuse seat 9 of 8 the booking must carry its session's capacity. Normally a copy
like that risks the update anomaly. Here it can't drift: the composite foreign key
`(session_id, session_capacity)` must match the session's `(session_id, capacity)`, and
`ON UPDATE CASCADE` carries any capacity change to every booking, where the CHECK refuses a cut
below the seats already taken. The rejected alternative, a trigger that counts bookings, keeps
strict 3NF but needs procedural code and a lock to stay correct when two people book at once.

**Its cost.** Each booking finds the lowest free seat by listing the numbers 1 to capacity
(`generate_series`) and skipping the taken ones. That is a few dozen rows at a studio's class
sizes, so it costs nothing noticeable; for venues with thousands of seats per session, a table of
free seats would be the better design.

## 4. How the schema takes on virtual classes without a rebuild (A11)

Nothing is built for virtual classes yet (YAGNI). When the studio launches them:

1. **A new script** (for example `sql/07-virtual-classes.sql`) adds one table,
   `virtual_session`, whose `session_id` is both its primary key and a foreign key to
   `class_session`, with the join link. A session is virtual exactly when it has a row there
   (one to zero-or-one, a subtype table).
2. **Nothing existing changes.** A virtual session is still a `class_session`, so bookings, the
   capacity rule, the waitlist, all five business questions and every Java class work for it as
   they are. Reports that want to separate them add a `LEFT JOIN virtual_session`.
3. **The Java layer extends the same way:** a new `VirtualSessionDao` in a new package; no
   existing class is edited (open/closed, §12.2).
4. **The only existing file that changes is documentation:** the README's build list gains the
   new script.

Rejected: a `delivery_mode` column now (it builds ahead of need, and was removed for that reason)
or added later (it would modify an existing table and every insert that names its columns).

## 5. Where the free-form notes belong (A12)

**How the studio uses them.** The export holds one note per member: injuries ("Knee injury,
avoid high-impact moves"), health ("Asthma, keep inhaler nearby"; "Pregnant, cleared by doctor
for gentle classes"), goals ("Training for a 10k in April") and preferences ("Prefers morning
classes"). Staff write them and read them per member, and some of them matter for a member's
safety in a class.

Weighed on the three things chapter 12 asks about:

| | A document store | PostgreSQL, a `member_note` table |
|---|---|---|
| **Structure:** is the shape known? | Strongest when each item's shape differs. Today every note is one short piece of text, so there is no varying shape to exploit | A short text fits a `text` column. If notes grow structure (a category, a review date), a `jsonb` column holds a document inside the same table |
| **Queries:** how is the data used? | Strongest when an item is read whole, on its own. Notes are rarely used alone: a trainer needs a session's bookings joined to its members' safety notes, which here means querying two systems and joining them in code | One query joins a session's bookings to its members' notes before the class starts |
| **Consistency:** how much must be correct? | The link to the member lives in application code; nothing stops a note pointing at a member who doesn't exist, or outliving one who was deleted | A foreign key guarantees every note belongs to a real member, `ON DELETE CASCADE` removes private health notes with the member, and each note records who wrote it and when |
| **Cost** to a small studio | A second system to run, secure, back up and keep consistent with the first | Nothing extra: the database already exists and is backed up |

**Recommendation: keep the notes in PostgreSQL**, in the `member_note` table, one row per note.
**The deciding factor is consistency:** a note saying a member has asthma must stay reliably
attached to that member and be visible next to their bookings, which a foreign key and a join
guarantee and a separate store doesn't. Cost points the same way.

**What this makes harder:** free text can't be filtered by kind, so "every member with an
injury" needs a text search rather than a simple condition. If staff start needing that, the next
step is a `jsonb` column with a small document per note (for example a kind and a review date)
in the same table, which chapter 12 notes PostgreSQL supports, rather than a second database. A
document store would be worth reconsidering only if notes became large, highly varied documents
(attachments, assessment forms) read on their own, or if another system needed to own them.

## 6. The one improvement: a waitlist for full classes (A16 to A19)

**The business value.** Before, a member turned away from a full class just got "no" (booking 94,
Esi Quaye), and the owner couldn't see demand beyond capacity. Now the member is asked and can
join the session's waitlist; when a seat opens, by a cancellation or a capacity increase, the
first member waiting is booked automatically in the same transaction, and staff record when they
told them. A long waitlist shows the owner which classes need another session or more capacity.

**How it fits the design.** It is added in its own script (`sql/05-waitlist.sql`) and its own Java
package, so the core schema and the member layer were not modified. Its rules are constraints
(one waiting entry per member per session; a booked entry always names its booking; only a booked
entry can be marked informed), and every hand-over goes through the same INSERT that checks
capacity, so the waitlist can never overbook a class.

**Considered and left as next steps:** recurring (standing) bookings, a dispute view combining
each booking with the plan and price in force and its audit trail, and sending the "you have a
seat" message.
