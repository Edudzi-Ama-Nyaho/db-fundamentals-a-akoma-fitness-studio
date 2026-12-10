"""Generate sql/02-seed.sql from the lab's CSV exports (run: python3 -I make_seed.py DATA_DIR OUT)."""
import csv, sys
from pathlib import Path

data, out = Path(sys.argv[1]), Path(sys.argv[2])
rows = list(csv.DictReader(open(data / 'class_bookings.csv', newline='')))
changes = list(csv.DictReader(open(data / 'plan_changes.csv', newline='')))
plans = list(csv.DictReader(open(data / 'plans.csv', newline='')))
OVERFILLING_BOOKING = '94'
DUPLICATE_BOOKING = '95'

def q(text):
    return "'" + text.replace("'", "''") + "'"

members = {}
for r in rows:
    members.setdefault(r['member_email'].lower(), r)
trainers = sorted({r['trainer'] for r in rows})
types = sorted({r['class_name'] for r in rows})
sessions = sorted({(r['class_datetime'], r['class_name'], r['trainer'], r['class_capacity'])
                   for r in rows})
change_by_email = {c['member_email'].lower(): c for c in changes}
for email, c in change_by_email.items():
    assert members[email]['current_plan'] == c['new_plan'], email

L = []
w = L.append
w('-- Seed data for the Akoma schema, generated from the CSV exports in data/.')
w('-- Cleaning applied (see MODEL.md): Kwame Owusu\'s two email spellings are one member (A4);')
w('-- his duplicate booking ' + DUPLICATE_BOOKING + ' is dropped (A6); booking ' + OVERFILLING_BOOKING
  + ' is left out because it overfills')
w('-- the Strength session on 2025-02-07 (sql/03-rule-checks.sql shows the database refusing it).')
w('-- Imported records with no named author link to the "Spreadsheet import" staff row (A14).')
w('-- Imported members join, and plan prices start, on 2025-01-01, before the earliest record (A5).')
w('-- Imported bookings keep their export IDs; booked_at is the session start, as the export has no')
w('-- booking time (A3). Rows marked "edge case" are added so questions 1 and 3 have cases to show.')
w('SET search_path TO akoma;')
w('')
w('INSERT INTO staff (full_name, role) VALUES')
staff = [("Spreadsheet import", "system"), ("Owner", "owner"), ("Esi (front desk)", "front_desk")]
staff += [(t, "trainer") for t in trainers]
w(',\n'.join(f'    ({q(n)}, {q(r)})' for n, r in staff) + ';')
w('')
w('-- Edge cases for question 3: Adwoa Badu joined over 30 days ago and never booked;')
w('-- Kwesi Appiah joined 8 days ago and has not booked yet (A5).')
w('INSERT INTO member (full_name, email, phone, joined_on) VALUES')
vals = [f"    ({q(m['member_name'])}, {q(e)}, {q(m['member_phone'])}, DATE '2025-01-01')"
        for e, m in members.items()]
vals.append("    ('Adwoa Badu', 'adwoa.b@example.com', '0240001234', DATE '2025-01-05')"
            )
vals.append("    ('Kwesi Appiah', 'kwesi.a@example.com', '0240005678', DATE '2025-02-20')"
            )
w(',\n'.join(vals) + ';')
w('')
w('INSERT INTO plan (plan_code, billing_basis) VALUES')
w(',\n'.join(f"    ({q(p['plan'])}, {q(p['billing'])})" for p in plans) + ';')
w('')
w('INSERT INTO plan_price (plan_id, price_ghs, valid_from, set_by, set_at)')
w('SELECT p.plan_id, v.price_ghs, DATE \'2025-01-01\', s.staff_id, TIMESTAMP \'2025-01-01 00:00\'')
w('FROM (VALUES')
w(',\n'.join(f"    ({q(p['plan'])}, {p['price_ghs']}.00)" for p in plans))
w(') AS v (plan_code, price_ghs)')
w('JOIN plan p ON p.plan_code = v.plan_code')
w("JOIN staff s ON s.full_name = 'Spreadsheet import';")
w('')
w('-- Starting plans: the old plan for members with a logged change, otherwise the current plan.')
w('INSERT INTO membership (member_id, plan_id, valid_from, recorded_by, recorded_at)')
w('SELECT m.member_id, p.plan_id, m.joined_on, s.staff_id, TIMESTAMP \'2025-01-01 00:00\'')
w('FROM (VALUES')
start = []
for e, m in members.items():
    plan = change_by_email[e]['old_plan'] if e in change_by_email else m['current_plan']
    start.append(f'    ({q(e)}, {q(plan)})')
start.append("    ('adwoa.b@example.com', 'MONTHLY')")
start.append("    ('kwesi.a@example.com', 'PAY_AS_YOU_GO')")
w(',\n'.join(start))
w(') AS v (email, plan_code)')
w('JOIN member m ON lower(m.email) = v.email')
w('JOIN plan p ON p.plan_code = v.plan_code')
w("JOIN staff s ON s.full_name = 'Spreadsheet import';")
w('')
w('-- The front desk\'s logged plan changes, credited to who made them.')
w('INSERT INTO membership (member_id, plan_id, valid_from, recorded_by, recorded_at)')
w('SELECT m.member_id, p.plan_id, v.changed_on, s.staff_id, v.changed_on')
w('FROM (VALUES')
who = {'Front desk (Esi)': 'Esi (front desk)', 'Owner': 'Owner'}
w(',\n'.join(f"    ({q(c['member_email'].lower())}, {q(c['new_plan'])}, DATE {q(c['changed_on'])}, "
             f"{q(who[c['changed_by']])})" for c in changes))
w(') AS v (email, plan_code, changed_on, staff_name)')
w('JOIN member m ON lower(m.email) = v.email')
w('JOIN plan p ON p.plan_code = v.plan_code')
w('JOIN staff s ON s.full_name = v.staff_name;')
w('')
w('INSERT INTO member_note (member_id, note_text, written_by, written_at)')
w('SELECT m.member_id, v.note_text, s.staff_id, TIMESTAMP \'2025-01-01 00:00\'')
w('FROM (VALUES')
w(',\n'.join(f"    ({q(e)}, {q(m['member_notes'])})" for e, m in members.items() if m['member_notes']))
w(') AS v (email, note_text)')
w('JOIN member m ON lower(m.email) = v.email')
w("JOIN staff s ON s.full_name = 'Spreadsheet import';")
w('')
w('INSERT INTO class_type (name) VALUES')
w(',\n'.join(f'    ({q(t)})' for t in types) + ';')
w('')
w('-- Edge case for question 1: the Pilates session on 2025-02-26 at 12:00 has no bookings.')
w('INSERT INTO class_session (class_type_id, trainer_id, starts_at, capacity, delivery_mode)')
w("SELECT ct.class_type_id, s.staff_id, v.starts_at, v.capacity, 'in_person'")
w('FROM (VALUES')
sv = [f"    ({q(n)}, {q(t)}, TIMESTAMP {q(d)}, {c})" for d, n, t, c in sessions]
sv.append("    ('Pilates', 'Comfort A.', TIMESTAMP '2025-02-26 12:00', 8)"
          )
w(',\n'.join(sv))
w(') AS v (class_type, trainer, starts_at, capacity)')
w('JOIN class_type ct ON ct.name = v.class_type')
w('JOIN staff s ON s.full_name = v.trainer;')
w('')
w('-- Seats are numbered per session in export order (A15).')
w('INSERT INTO booking (booking_id, member_id, session_id, session_capacity, seat_no, booked_at,')
w('                     status)')
w('OVERRIDING SYSTEM VALUE')
w('SELECT v.booking_id, m.member_id, cs.session_id, cs.capacity,')
w('       row_number() OVER (PARTITION BY cs.session_id ORDER BY v.booking_id), cs.starts_at,')
w("       'booked'")
w('FROM (VALUES')
bv = [f"    ({r['booking_id']}, {q(r['member_email'].lower())}, {q(r['class_name'])}, "
      f"TIMESTAMP {q(r['class_datetime'])})"
      for r in sorted(rows, key=lambda r: int(r['booking_id']))
      if r['booking_id'] not in (OVERFILLING_BOOKING, DUPLICATE_BOOKING)]
w(',\n'.join(bv))
w(') AS v (booking_id, email, class_type, starts_at)')
w('JOIN member m ON lower(m.email) = v.email')
w('JOIN class_type ct ON ct.name = v.class_type')
w('JOIN class_session cs ON cs.class_type_id = ct.class_type_id AND cs.starts_at = v.starts_at;')
w('')
highest_export_id = max(int(r['booking_id']) for r in rows)
w('-- Kept export IDs bypass the identity counter, so move it past every export ID (including the')
w('-- two left out) so a new booking never reuses an ID the evidence refers to.')
w(f"SELECT setval(pg_get_serial_sequence('booking', 'booking_id'), {highest_export_id});")
out.write_text('\n'.join(L) + '\n')
print('bookings seeded:', len(bv), '| members:', len(members) + 2, '| sessions:', len(sv))
