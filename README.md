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

1. In pgAdmin, create a database called `akomafitnessdb` and run, in order:
   `sql/01-schema.sql`, `sql/02-seed.sql`, `sql/05-waitlist.sql`.
2. Run `sql/03-rule-checks.sql` and `sql/06-waitlist-checks.sql`: every attempt to break a rule
   prints "Refused", then "Unchanged".
3. In IntelliJ, open `java/pom.xml` as a Maven project and set the environment variable
   `AKOMA_DB_PASSWORD` to your PostgreSQL password.
4. Run `AkomaDemo` (13 steps), and `mvn clean test` from the Maven tab (7 tests pass).

Step-by-step instructions and the expected output of each step are in [`GUIDE.md`](GUIDE.md).

## Read more

| File | What's in it |
|---|---|
| [`MODEL.md`](MODEL.md) | The conceptual and logical ERDs and the ambiguity log (A1 to A19) |
| [`DESIGN.md`](DESIGN.md) | Why it's built this way: 3NF table by table, virtual classes, where the notes live, the waitlist |
| [`GUIDE.md`](GUIDE.md) | Full instructions, the Java layer, how to extend it, known limits and open actions |
| [`evidence/`](evidence/README.md) | The raw-data investigation and the demo and test runs |
| [`BUSINESS_QUESTIONS.md`](BUSINESS_QUESTIONS.md) | The five questions the database answers |
