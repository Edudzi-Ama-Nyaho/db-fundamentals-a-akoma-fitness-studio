# Evidence

Raw-data investigation, done before the model and the schema, and the runs that prove the Java
layer works. The three CSV exports in `data/` were loaded unchanged into a `scratch` schema
(every column as text, so messy values still load) and queried. None of these files are part of
the design schema.

| File | What it shows |
|---|---|
| `01-load-raw-csvs.sql` | How the raw CSVs were loaded, with the import settings, and the row-count check |
| `01-raw-row-counts.csv` | Every CSV row loaded: 95 bookings, 3 plans, 3 plan changes |
| `02-find-overbooked-session.sql` | The two queries that find the session booked past its capacity, and its bookings |
| `02-overbooked-session.csv` | The Strength session on 2025-02-07 with Priscilla O.: capacity 8, 9 bookings |
| `02-overbooked-session-bookings.csv` | Its nine bookings (IDs 86 to 94); booking 94 is the ninth, the one that overfilled it |
| `03-java-demo-output.txt` | The Java demo on a freshly built database: a name with a quote stored as text; the duplicate email, the 9th Strength booking and deleting a member with history all refused; Esi Quaye joins the waitlist and is booked automatically when Kwame cancels; joining the waitlist of a class with a free seat refused |
| `04-java-test-output.txt` | `mvn clean test`: 11 tests (9 against the real database, 2 without it), 0 failures |

"The ninth booking" assumes booking IDs rise in booking order, because the export records no
booking time (see A3 in `MODEL.md`).
