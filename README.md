# Akoma Fitness Studio: the data foundation

A PostgreSQL database and a small Java layer for a fitness studio whose members book scheduled
classes. It replaces spreadsheets that let classes be overbooked and lost a member's old plan.

## What it does

- **A class can never be booked past its capacity:** the database itself refuses the extra
  booking (`sql/01-schema.sql`, table `booking`; proof in `sql/03-rule-checks.sql`).
- **History is never lost:** plans and prices are dated versions, bookings are cancelled rather
  than deleted, and every booking change records who made it and when.
- **The owner's five questions are answered** in `sql/04-business-answers.sql`.
- **The Java layer uses parameterised queries only**, so input can never change a query.
- **The one improvement is a waitlist:** a member turned away from a full class can wait, and is
  booked automatically when a seat opens (`sql/05-waitlist.sql`, Java package `waitlist`).

## Quick start

You need PostgreSQL 18 (with pgAdmin) and a JDK 21 or newer; the Java runs from IntelliJ.

1. In pgAdmin, create a database called `akomafitnessdb`, then run these files in this order:
   1. `sql/01-schema.sql` (builds the tables)
   2. `sql/02-seed.sql` (loads the sample data)
   3. `sql/05-waitlist.sql` (adds the waitlist)
   4. `sql/03-rule-checks.sql` and `sql/06-waitlist-checks.sql` (each attempt to break a rule
      prints "Refused", then "Unchanged")
2. In IntelliJ, open `java/pom.xml` as a Maven project and set the environment variable
   `AKOMA_DB_PASSWORD` to your PostgreSQL password.
3. Run `AkomaDemo`: 13 numbered steps and exit code 0. Then run `mvn clean test` from the Maven
   tab: `Tests run: 11, Failures: 0`. `GUIDE.md` shows the full output and which test proves
   which rule.

Step-by-step instructions and the expected output of each step are in [`GUIDE.md`](GUIDE.md).

## Read more

| File | What's in it |
|---|---|
| [`MODEL.md`](MODEL.md) | The conceptual and logical ERDs and the ambiguity log (A1 to A19) |
| [`DESIGN.md`](DESIGN.md) | Why it's built this way: 3NF table by table, virtual classes, where the notes live, the waitlist |
| [`GUIDE.md`](GUIDE.md) | Full instructions, the Java layer, how to extend it, known limits and open actions |
| [`evidence/`](evidence/README.md) | The raw-data investigation and the demo and test runs |
| [`BUSINESS_QUESTIONS.md`](BUSINESS_QUESTIONS.md) | The five questions the database answers |
