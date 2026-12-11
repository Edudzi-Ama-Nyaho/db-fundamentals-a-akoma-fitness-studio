# Akoma Fitness Studio: the full guide

The detailed companion to [`README.md`](README.md): every step to build, check and run the
project, with what you should see at each one.

Akoma Fitness Studio runs scheduled classes (yoga, spin, strength and more) that members book on
one of a few plans. Until now everything lived in spreadsheets, which couldn't answer the owner's
questions, let classes be booked past capacity, and lost a member's old plan whenever it changed.
This repository replaces them with a PostgreSQL database that answers those questions, refuses an
overbooked class by design, and keeps every booking and plan change, plus a small Java layer that
reads and writes members and bookings safely.

## Summary (read these first)

1. **A class can never be booked past its capacity.** The database itself refuses it: every
   active booking holds a seat numbered 1 to capacity, a CHECK refuses seat 9 of 8, and a unique
   index refuses two bookings on one seat. See `sql/01-schema.sql` (table `booking`) and the
   refusals in `sql/03-rule-checks.sql`.
2. **History is never lost.** Plans and prices are kept as dated versions; bookings are cancelled,
   never deleted; every booking change records who made it and when.
3. **All five business questions are answered** in `sql/04-business-answers.sql`, including the
   two that must list sessions and members with no activity.
4. **The Java layer uses parameterised queries only** and closes every connection even when
   something fails; a member named `Kofi O'Brien'; DROP TABLE member; --` is stored as plain text.
5. **The one improvement is a waitlist for full classes** (`sql/05-waitlist.sql` and the Java
   `waitlist` package): a member turned away is asked to wait, and is booked automatically when a
   seat opens.

The model and every decision behind it are in [`MODEL.md`](MODEL.md) (ERDs and the ambiguity log,
A1 to A19); the reasoning is in [`DESIGN.md`](DESIGN.md).

## What's where

| Path | What it holds |
|---|---|
| `MODEL.md` | Conceptual and logical ERDs (drawn by GitHub from the text), the rules the model makes true, and the ambiguity log |
| `DESIGN.md` | Design rationale: modelling choices, 3NF table by table, virtual classes, where the notes live, the improvement |
| `BUSINESS_QUESTIONS.md` | The five questions the database must answer (given with the lab) |
| `data/` | The original CSV exports, unchanged |
| `evidence/` | The raw-data investigation and the Java demo and test runs; see `evidence/README.md` |
| `sql/01-schema.sql` | The schema: 10 tables, keys and constraints, in a schema called `akoma` |
| `sql/02-seed.sql` | The sample data, cleaned from the CSVs |
| `sql/03-rule-checks.sql` | Tries to break each business rule and shows the database refusing |
| `sql/04-business-answers.sql` | The five answers, each with a one-line note |
| `sql/05-waitlist.sql` | The improvement: the waitlist table and its rules |
| `sql/06-waitlist-checks.sql` | Tries to break each waitlist rule |
| `tools/make_seed.py` | Regenerates `sql/02-seed.sql` from the CSVs |
| `java/` | The Java data-access layer (a Maven project) with its demo and tests |

## What you need

| Tool | Version used | How to check |
|---|---|---|
| PostgreSQL | 18 (with pgAdmin 4) | In pgAdmin, the server is listed as PostgreSQL 18 |
| A JDK | 25, compiling for Java 21 | `java -version` |
| Maven | the one bundled with IntelliJ IDEA | The Maven tab in IntelliJ lists `akoma-data-access` |

The Java code is compiled for Java 21 (`maven.compiler.release` in `java/pom.xml`), so any JDK
from 21 up runs it.

## Build the database

1. In pgAdmin, create a database called `akomafitnessdb`.
2. Open a Query Tool on it and run these files, one at a time, in this order:
   1. `sql/01-schema.sql`: builds the `akoma` schema from scratch (rerunning it wipes and
      rebuilds everything in that schema, and nothing else).
   2. `sql/02-seed.sql`: loads the sample data. The last result shows `setval` = 95.
   3. `sql/05-waitlist.sql`: adds the waitlist.
3. Check the rules hold:
   1. `sql/03-rule-checks.sql`: the Messages tab shows 8 lines starting "Refused" and then
      "Unchanged: 93 bookings; the Strength class holds 8 of 8".
   2. `sql/06-waitlist-checks.sql`: 3 lines starting "Refused" and then "Unchanged: the waitlist
      is still empty".
4. See the answers: open `sql/04-business-answers.sql`. pgAdmin shows only the last result when a
   whole file runs, so highlight one query (from `SELECT` to its `;`) and press F5 to see each.

| Question | What you should see |
|---|---|
| 1. How full was each February session | 20 sessions; Strength on 2025-02-07 is 100.0, the Pilates session on 2025-02-26 is 0.0 |
| 2. Trainers ranked by February bookings | Comfort A. 44, Daniel K. 27, Priscilla O. 20 |
| 3. Members with no booking in the last 30 days | Adwoa Badu (never booked), Abena Osei and Kojo Anane (last came 2025-01-20) |
| 4. Kwame Owusu's bookings and his plan at each | 10 bookings: PAY_AS_YOU_GO up to 2025-02-07, MONTHLY from 2025-02-10 |
| 5. Yaa Boateng's plan on 2025-02-01 | MONTHLY |

## Run the Java demo

The demo signs up a member, tries the bookings the rules must refuse, and walks through the
waitlist. **Run it on a freshly built database** (steps 2.1 to 2.3 above): step 11 cancels Kwame
Owusu's Strength seat, so a second run stops there until the database is rebuilt.

1. In IntelliJ, open the repository, then right-click `java/pom.xml` and choose **Add as Maven
   Project** if the Maven tab doesn't list it.
2. Open `java/src/main/java/com/amalitech/akoma/AkomaDemo.java`, click the green arrow next to
   `main`, and choose **Modify Run Configuration**.
3. Under **Environment variables**, add your PostgreSQL password (no quotes):

   ```
   AKOMA_DB_PASSWORD=yourpassword
   ```

   The connection otherwise defaults to user `postgres` and the URL
   `jdbc:postgresql://localhost:5432/akomafitnessdb?currentSchema=akoma`; set `AKOMA_DB_URL` or
   `AKOMA_DB_USER` to change them. The password has no default and is never stored in the code.
4. Run it. You should see 13 numbered steps and `Process finished with exit code 0`; steps 3, 4,
   9 and 13 say "was refused", and step 11 says Esi Quaye "was booked automatically". A full run is
   saved in `evidence/03-java-demo-output.txt`.

## Run the tests

Nine tests run against the real database, so build it first (steps 2.1 to 2.3); two need no
database. Each database test deletes every row it created when it finishes, so the seeded data is
left exactly as it was.

1. In IntelliJ: **Settings → Build, Execution, Deployment → Build Tools → Maven → Runner →
   Environment variables**, add `AKOMA_DB_PASSWORD=yourpassword`.
2. In the Maven tab: **akoma-data-access → Lifecycle**, run **clean**, then **test**.
3. Passing looks like `Tests run: 11, Failures: 0, Errors: 0, Skipped: 0` and `BUILD SUCCESS`
   (saved in `evidence/04-java-test-output.txt`).

| Test | What it proves |
|---|---|
| `BookingDaoTest.bookingPastCapacityIsRefusedAndNothingIsStored` | The database refuses an overbooking that comes through Java |
| `BookingDaoTest.cancellingGivesTheSeatToTheNextMember` | A cancelled seat can be booked again |
| `BookingDaoTest.cancellingRecordsWhoCancelledInTheAudit` | Every cancellation is audited with the staff member who made it |
| `BookingDaoTest.cancellingBooksTheFirstMemberWaitingIntoTheFreedSeat` | The waitlist hands a freed seat to the first member waiting |
| `BookingDaoTest.fillingFreeSeatsBooksTheMembersWaitingAfterCapacityIsRaised` | Seats opened by a capacity increase go to the members waiting |
| `MemberDaoTest.nameWithQuoteAndSqlIsStoredAndReadBackUnchanged` | A name containing a quote and SQL can't break or change a query |
| `WaitlistDaoTest.joiningTheWaitlistOfAClassWithAFreeSeatIsRefused` | Only a full class has a waitlist |
| `WaitlistDaoTest.withdrawingAWaitingMemberMarksTheEntryWithdrawn` | A member who no longer wants the place is withdrawn, not deleted |
| `WaitlistDaoTest.markingAMemberStillWaitingAsInformedIsRefused` | Staff can only record telling a member about a seat they were given |
| `SqlRefusalsTest.seatTakenAtTheSameMomentAsksTheMemberToTryAgain` | Two bookings racing for one seat: the loser is told to try again (no database needed) |
| `SqlRefusalsTest.aFailureThatBreaksNoKnownRuleIsNotTreatedAsARefusal` | A real fault, such as a lost connection, is never passed off as a business rule (no database needed) |

The demo adds rows each time it runs; rebuild with steps 2.1 to 2.3 to reset. The tests clean
up after themselves, and their sessions are dated 2030, well away from the February 2025 data.

## The Java layer

| Package | Classes | One job |
|---|---|---|
| `com.amalitech.akoma.member` | `Member`, `NewMember`, `MemberDao` | Create, read, update and delete members |
| `com.amalitech.akoma.booking` | `Booking`, `BookingStatus`, `BookingRequest`, `BookingDao` | Book, read, cancel and reinstate bookings, each change audited in the same transaction |
| `com.amalitech.akoma.waitlist` | `WaitlistEntry`, `WaitlistStatus`, `WaitlistDao` | Join, withdraw and inform members on a class's waitlist |
| `com.amalitech.akoma.database` | `DatabaseSettings`, `SqlRefusals`, `BusinessRuleException`, `DataAccessException` | Connection settings, and turning database refusals into plain-language business errors (read from the constraint's name, not the message wording) |
| `com.amalitech.akoma` | `AkomaDemo`, `StudioLookup` | The runnable walkthrough, and finding staff and session IDs by name so it needs no hard-coded IDs |

Every query is a fixed text with `?` placeholders, and input is passed separately, so it can never
become part of the SQL. Every connection, statement and result is closed by try-with-resources,
also when an exception is thrown, and no `ResultSet` or `Connection` leaves a DAO. A refused
business rule comes back as a checked `BusinessRuleException` naming the rule; any other failure
as an unchecked `DataAccessException` saying what was being attempted.

Bookings are never physically deleted, because the studio must always be able to reconstruct a
member's booking history: `cancel` is the booking's delete and `reinstate` its update. Members are
deleted for real, but the database refuses to delete one with bookings or plan history.

## The one improvement: a waitlist for full classes

When a booking is refused because the class is full, the member is asked and can join the
waitlist. When a seat opens, by a cancellation or a capacity increase (`BookingDao.fillFreeSeats`),
the first member waiting is booked automatically in the same transaction, and staff record when
they told them. A long waitlist shows the owner which classes need another session or more
capacity. Full reasoning: `DESIGN.md` section 6 and `MODEL.md` A16 to A19.

## How to extend it

**Adding virtual classes** (the change the studio says is coming) needs no change to existing
tables, queries or Java classes:

1. Add a new script, `sql/07-virtual-classes.sql`, that creates `virtual_session` with
   `session_id` as both its primary key and a foreign key to `class_session`, and a `join_url`.
2. Add it to the build list above, after `05-waitlist.sql`.
3. For Java access, add a new `VirtualSessionDao` in a new package.

A virtual session is still a `class_session`, so booking, capacity, the waitlist and the five
answers work for it unchanged. See `DESIGN.md` section 4.

**Adding a new rule:** add a constraint to the table it protects, add a check to
`sql/03-rule-checks.sql` that tries to break it and expects the refusal, and, if Java should
report it in plain words, add its constraint name to `SqlRefusals`.

## Known limits and open actions

- **Open action for the owner: booking 94.** The export's 9th booking in the 8-place Strength
  class (Esi Quaye) can't be stored and was left out of the seed. What to do about it (for example
  offering Esi another session) is the owner's decision, not the database's.
- **Assumptions in the seed** (see the top of `sql/02-seed.sql`): booking IDs are taken to show
  booking order and `booked_at` is the session's start (MODEL.md A3); imported members join, and
  prices start, on 2025-01-01 (MODEL.md A5); records with no named author are credited to a
  "Spreadsheet import" staff row (MODEL.md A14).
- **A trainer double-booking** is refused only for two sessions starting at the same time; the
  data has no session lengths, so overlapping sessions that start at different times aren't
  caught.
- **A member created through Java gets no starting plan**; recording it is a separate step outside
  the two-entity layer.
- **Waitlist:** no message is actually sent (`informed_at` records when staff told the member);
  "only a full class has a waitlist" is enforced by the Java layer's INSERT, not a database
  constraint (MODEL.md A19); after raising a capacity, staff call `BookingDao.fillFreeSeats`.
- **Two people booking the same last seat at the same moment:** one succeeds and the other is
  refused with "try again"; it isn't retried automatically.
- **IDs can skip numbers:** a refused insert still uses up an ID. IDs are unique, not consecutive.
- **Tests:** 11 tests cover the business rules through Java; the AmaliTech standard's 100%
  coverage (§9) wasn't the target in the time available. The database tests need the live,
  seeded database (a disposable database per run, for example with Testcontainers, would remove
  that step), and there's no CI pipeline running them on push.
- **Where the seat hand-over lives:** giving a freed seat to the first member waiting is in
  `BookingDao`, not the `waitlist` package, because it must run inside the cancellation's
  transaction and through the booking INSERT that checks capacity. Moving it would make the
  booking and waitlist packages depend on each other.
- **Improvements considered:** recurring (standing) bookings, a dispute view showing each booking
  with the plan and price in force and its audit trail, and sending the waitlist message.
