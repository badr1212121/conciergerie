# Conciergerie Management System — System Design

**Author:** Badr Benkarroume
**Started:** December 2026
**Status:** Design complete, build not started
**Context:** Short-term rental management (conciergerie) in Marrakech, under
*mandat de gestion* — the owner keeps the property, the operator manages it for
a commission.

---

## Table of Contents

1. [Business Context](#1-business-context)
2. [Requirements](#2-requirements)
3. [Actors and Use Cases](#3-actors-and-use-cases)
4. [Domain Model](#4-domain-model)
5. [Architecture](#5-architecture)
6. [API Design](#6-api-design)
7. [Data Flows](#7-data-flows)
8. [Cross-Cutting Concerns](#8-cross-cutting-concerns)
9. [Deployment](#9-deployment)
10. [Build Order](#10-build-order)
11. [Decision Log](#11-decision-log)

---

## 1. Business Context

### What this is

A system to run a conciergerie business: managing short-term rental apartments
on behalf of their owners. The operator handles bookings, guest turnover,
cleaning, maintenance, and reports back to the owner monthly.

### Business model: Mandat de gestion

The property stays the owner's. The operator manages it and takes a
**commission** on rental income (e.g. 18%).

Rejected alternative: *sous-location* (lease the property at a fixed rent,
re-rent it to tourists, keep the spread). Higher risk — you pay rent whether or
not the property is booked.

### Money flow — both models supported

| Model | Who collects | Statement says |
|---|---|---|
| `OWNER_COLLECTS` | Airbnb pays the owner | "You owe us X" |
| `OPERATOR_COLLECTS` | Operator collects, forwards | "We will transfer you Y" |

Same calculation, opposite direction. One column on the contract decides.

> **Legal note:** `OPERATOR_COLLECTS` means holding someone else's money. In
> Morocco this carries accounting and legal obligations. Consult an accountant
> before using it with a real owner.

### Expenses

The **operator advances** expenses (cleaning, supplies, small repairs) and is
reimbursed from the owner's net. Expenses above **500 DH** require the owner's
written approval first.

> **Cash-flow warning:** advancing means tying up your own money. 4 properties
> x 20 turnovers x 300 DH = 6 000 DH out of pocket before any reimbursement.
> At scale, move to an owner float (*avance de trésorerie*).

### Starting position

- One apartment in Marrakech (owned by the author) — Property #1
- Manual booking entry first; iCal sync later
- Marrakech only, MAD only, single operator

### Reference

Business framing follows the *Guide Conciergerie* by Entrepriz (November 2026
edition), particularly the pricing questions (p.4), the onboarding checklist
(p.9), the KPIs (p.10), and the commission-basis warning (p.11).

---

## 2. Requirements

### 2.1 Functional

#### Owners and properties

| # | Requirement |
|---|---|
| F1 | Operator registers an owner with contact details |
| F2 | Operator registers a property and links it to an owner |
| F3 | Operator creates a contract with commission rate, approval limit, settlement model |
| F4 | When contract terms change, history is preserved |
| F5 | A property cannot have two active contracts at the same time |

#### Bookings

| # | Requirement |
|---|---|
| F6 | Operator records a booking with dates, guest, amount |
| F7 | System **rejects** a booking that overlaps an active one |
| F8 | Operator cancels a booking; the dates become free |
| F9 | System distinguishes cancellation from no-show |
| F10 | Operator blocks dates without a booking (owner stay, renovation) |

#### Operations

| # | Requirement |
|---|---|
| F11 | When a booking completes, a cleaning task is generated automatically |
| F12 | Operator assigns a cleaner to a task |
| F13 | Cleaner updates task status and uploads photos |
| F14 | Operator creates a maintenance ticket with a priority |
| F15 | When a cleaning task is verified, an expense is recorded automatically |

#### Expenses

| # | Requirement |
|---|---|
| F16 | Operator records an expense with category, amount, receipt |
| F17 | Expense above the contract limit requires owner approval |
| F18 | System distinguishes operator-paid from owner-paid expenses |
| F19 | An expense is never counted in two statements |

#### Statements

| # | Requirement |
|---|---|
| F20 | System generates a monthly statement: revenue, commission, expenses |
| F21 | Statement stores the contract terms in force at issue time |
| F22 | An issued statement is **immutable** — corrections go in a new statement |
| F23 | Statement exports to PDF |
| F24 | Statement wording adapts to the settlement model |

#### Access

| # | Requirement |
|---|---|
| F25 | Users authenticate securely |
| F26 | An owner sees **only** their own properties |
| F27 | A cleaner sees **only** their own tasks |
| F28 | The operator sees everything |

#### Discovered during use-case analysis

| # | Requirement |
|---|---|
| F29 | A "today" dashboard: check-outs, check-ins, tasks due, alerts |
| F30 | Owner access via signed link — no password |
| F31 | Cleaner interface works on a weak connection |
| F32 | Photos are compressed before upload |
| F33 | A rejected booking shows **which** booking it conflicts with |
| F34 | Statements can be delivered over WhatsApp |
| F35 | Statements generate as drafts; issuing is a manual act |
| F36 | Operator maintains a vendor directory (cleaning, plumbing, electrical) |

### 2.2 Non-functional

#### Correctness (highest priority)

| # | Requirement |
|---|---|
| N1 | Two overlapping bookings are **impossible** — enforced by the database |
| N2 | Financial calculations are exact — no floating-point drift |
| N3 | Issued statements never change |
| N4 | Every financial operation records who and when |

> Downtime costs an apology. A money error costs the owner's trust permanently.

#### Security

| # | Requirement |
|---|---|
| N5 | Strict tenant isolation between owners |
| N6 | Passwords hashed |
| N7 | Guest personal data protected (Loi 09-08 / CNDP) |
| N8 | Unauthorised access returns **404, not 403** |

> N8: a 403 confirms the resource exists. That is itself a leak.

#### Performance

| # | Requirement |
|---|---|
| N9 | Availability check < 200 ms |
| N10 | Monthly statement generation < 3 s |
| N11 | System handles up to 50 properties comfortably |

> Deliberately modest. 50 properties in Marrakech would be a real success.

#### Operability

| # | Requirement |
|---|---|
| N12 | Daily backup |
| N13 | Errors logged and diagnosable |
| N14 | Deploy without downtime |

### 2.3 Out of scope (v1)

| Excluded | Why |
|---|---|
| Guest-facing booking site | Airbnb already does this |
| Payment processing | The platforms handle it |
| Channel manager (60+ channels) | iCal is enough later |
| Mobile app | A web page is enough |
| Full accounting | Needs an accountant |
| Dynamic pricing | Needs historical data |
| AI features | Not yet — see §11 |
| Multi-currency | MAD only |
| Official invoicing (facturation) | Needs a tax advisor |

### 2.4 Assumptions

| # | Assumption |
|---|---|
| A1 | Single operator initially |
| A2 | MAD only |
| A3 | Marrakech only |
| A4 | Mandat de gestion only (no sous-location) |
| A5 | Bookings entered manually in v1 |
| A6 | Owners read; they do not operate |
| A7 | Fewer than 50 properties |

### 2.5 Explicit non-responsibilities

The system does **not**:

- give legal, tax, or accounting advice
- verify that a property is licensed for tourist accommodation (Loi 80-14)
- replace an accountant
- assume the operator's obligation to declare guests

These disclaimers belong **in the UI**, not only in this document.

### 2.6 Definition of done for v1

- One property fully managed in the system for a month
- At least 3 bookings recorded
- Cleaning tasks generated and completed
- Expenses recorded with receipts
- **One PDF statement sent to a real owner**
- The owner understood it without explanation

> The last line is the real test. If it needs explaining, the statement failed.

---

## 3. Actors and Use Cases

### 3.1 Actors

#### Operator (you)

- **Who:** runs the conciergerie. One person initially.
- **Where:** desktop at home, phone on the move.
- **Wants:** to know what needs doing today, and to forget nothing.
- **Permissions:** everything.
- **Reality:** 90% of all system usage. Build for them first.

#### Owner

- **Who:** owns the apartment. May be in Marrakech, Paris, or Dubai.
- **Where:** phone, usually from a WhatsApp link.
- **Wants:** to know what they earned and that their property is in good hands.
  Not to do work.
- **Permissions:** read-only, plus approving large expenses.
- **Reality:** logs in **once a month**. If it is complicated, they will not
  come back — they will phone you instead, which defeats the purpose.
- **Design rule:** one link, one page, no login.

#### Cleaner

- **Who:** Fatima, Khadija — the people who clean.
- **Where:** **phone only**. Often an older Android, weak signal.
- **Wants:** to know where to go and when, and to mark it done.
- **Permissions:** own tasks only.
- **Reality — the one everyone forgets:** this user is **not technical**. May
  not read well, may not read French, may have a slow phone and little data.
- **Design rule:** a list, a big button, a photo. If it needs explaining,
  redesign it.

#### System (scheduled jobs)

- Generates cleaning tasks
- Sends reminders
- Drafts monthly statements
- Advances booking states

Treated as an actor because it makes decisions without a human — and those
decisions must be **auditable**.

#### Guest (not a user)

The guest has **no account**. Their data is stored; they do not log in. A guest
portal (house guide, wifi) is a possible v2, not v1.

### 3.2 Use cases

#### UC-1 — What do I have to do today? (Operator)

The single most important screen. Shows check-outs, check-ins, cleaning tasks
due, and alerts (tight turnover, expense awaiting approval). Opened 20 times a
day.

#### UC-2 — Record a booking (Operator)

Enter dates, guest, amount. System checks overlap. On conflict, show **which**
booking conflicts — not just "error" (F33).

#### UC-3 — Assign a cleaner (Operator)

Task becomes READY, operator picks a cleaner, cleaner is notified.

> Automatic assignment is deliberately **not** in v1. With one or two cleaners
> you already know. Auto-assignment needs availability, zone, and quality
> rules — that is v3.

#### UC-4 — Record an expense (Operator)

Photograph the receipt, enter category and amount. Below the limit it passes;
above it, the owner is asked.

#### UC-5 — Month end (Operator)

System drafts statements on day 5. Operator reviews, issues, sends.

> Drafting is automatic; **issuing is manual**. There may be a missing expense
> or an unrecorded booking.

#### UC-6 — View statement (Owner)

Receives a WhatsApp link, opens it on the phone, sees bookings, nights,
revenue, commission, expenses with photos, and the net. Downloads the PDF.

> **No login.** A signed link, valid 30 days.

#### UC-7 — Approve an expense (Owner)

Notification, sees description, photos, quote. Approves or rejects with a
reason.

#### UC-8 — What do I have today? (Cleaner)

A plain list: property name, address with a maps link, earliest start time, one
button. Nothing else.

#### UC-9 — Record a task (Cleaner)

Start, clean, finish with 3–5 photos and an optional note.

Constraints: must work offline, photos must be compressed, interface must be
usable by a non-technical person.

#### UC-10 — Nightly job (System)

At 00:01: advance bookings (CONFIRMED to IN_PROGRESS, IN_PROGRESS to
COMPLETED), generate cleaning tasks, raise tight-turnover alerts.

#### UC-11 — Monthly job (System)

On day 5: draft a statement per property, notify the operator.

### 3.3 Complexity budget per actor

| Actor | Frequency | Device | Complexity allowed |
|---|---|---|---|
| Operator | 20x/day | Desktop + phone | High |
| Owner | 1x/month | Phone | **Very low** |
| Cleaner | 2-3x/day | Old phone | **Minimal** |
| System | Automatic | — | — |

> The less often someone uses it, the simpler it must be.

### 3.4 Key insight

**The cleaner is the hardest user, and the one most often forgotten.**

Every competitor (Breezeway, Properly, Turno) ships a separate cleaner app.
That is not an accident. If the cleaner interface fails, tasks go unrecorded,
expenses are not generated, and the statement is wrong. The whole chain breaks
at its weakest link.

---

## 4. Domain Model

Nine tables. PostgreSQL.

### 4.1 Overview

```
owner
  └── property
        ├── contract            rules: commission, limit, settlement
        ├── booking             [EXCLUDE: no overlap]
        │     └── cleaning_task
        ├── maintenance_ticket
        ├── expense             [statement_id: no double counting]
        └── owner_statement     [CHECK: arithmetic holds]

vendor                          cleaners, plumbers, electricians
```

### 4.2 owner

```sql
CREATE TABLE owner (
    id          uuid PRIMARY KEY,
    full_name   text NOT NULL,
    email       text,
    phone       text NOT NULL,
    city        text,
    notes       text,
    created_at  timestamptz NOT NULL DEFAULT now()
);
```

Separate from `property` because one owner may have several properties.

### 4.3 property

```sql
CREATE TABLE property (
    id          uuid PRIMARY KEY,
    owner_id    uuid NOT NULL REFERENCES owner(id),
    name        text NOT NULL,
    address     text NOT NULL,
    district    text,
    city        text NOT NULL DEFAULT 'Marrakech',
    capacity    int  NOT NULL,
    bedrooms    int,
    status      text NOT NULL DEFAULT 'ACTIVE',
    created_at  timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT property_status_valid
        CHECK (status IN ('ACTIVE','PAUSED','ARCHIVED')),
    CONSTRAINT property_capacity_positive
        CHECK (capacity > 0)
);
```

`district` matters in Marrakech — Guéliz, Médina and Hivernage differ in price
and guest type.

`status` rather than deletion: a paused property is not a deleted one. Never
erase history.

### 4.4 contract — the rules table

Every other table stores **facts**. This one stores **rules**.

```sql
CREATE TABLE contract (
    id                  uuid PRIMARY KEY,
    property_id         uuid NOT NULL REFERENCES property(id),
    owner_id            uuid NOT NULL REFERENCES owner(id),

    start_date          date NOT NULL,
    end_date            date,                    -- NULL = open-ended

    commission_rate     numeric(5,4) NOT NULL,   -- 0.1800 = 18%
    commission_basis    text NOT NULL,
    settlement_model    text NOT NULL,
    auto_approve_limit  numeric(12,2) NOT NULL DEFAULT 500.00,
    report_day          int NOT NULL DEFAULT 5,

    status              text NOT NULL DEFAULT 'ACTIVE',
    signed_at           timestamptz,
    created_at          timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT contract_rate_valid
        CHECK (commission_rate >= 0 AND commission_rate <= 1),
    CONSTRAINT contract_basis_valid
        CHECK (commission_basis IN ('GROSS','NET_OF_PLATFORM_FEE')),
    CONSTRAINT contract_settlement_valid
        CHECK (settlement_model IN ('OWNER_COLLECTS','OPERATOR_COLLECTS')),
    CONSTRAINT contract_status_valid
        CHECK (status IN ('DRAFT','ACTIVE','ENDED')),
    CONSTRAINT contract_dates_valid
        CHECK (end_date IS NULL OR end_date > start_date),
    CONSTRAINT contract_limit_positive
        CHECK (auto_approve_limit >= 0)
);

CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE contract
ADD CONSTRAINT contract_no_overlap
EXCLUDE USING gist (
    property_id WITH =,
    daterange(start_date, COALESCE(end_date, 'infinity'::date), '[]') WITH &&
) WHERE (status = 'ACTIVE');
```

#### Why `numeric(5,4)` for the rate

Not `int`, not `float`. `numeric(5,4)` holds 0.0000 to 9.9999, so 17.5% is
expressible without a migration, and there is no binary rounding drift.

#### `commission_basis` — the question from the guide

```
GROSS                 -> 18% of 11 200 = 2 016 DH
NET_OF_PLATFORM_FEE   -> 18% of 10 864 = 1 955 DH
```

61 DH difference per month, per property. Over a year with four properties:
~2 900 DH. This must be answered **in the signed contract**, and the column
records that answer.

#### The rule that matters most

> **When terms change, do not UPDATE the row. End it and insert a new one.**

```
contract-1:  2026-01-01 -> 2026-02-28,  18%
contract-2:  2026-03-01 -> NULL,        20%
```

Updating in place destroys the answer to "what was the rate in January?". This
is temporal data; the exclusion constraint prevents two active contracts
overlapping on the same property.

Note `'[]'` here, not `'[)'` — the end date is *inside* the contract, unlike a
booking where the checkout day is free.

### 4.5 booking — the heart

```sql
CREATE TABLE booking (
    id             uuid PRIMARY KEY,
    property_id    uuid NOT NULL REFERENCES property(id),

    check_in       date NOT NULL,
    check_out      date NOT NULL,

    guest_name     text NOT NULL,
    guest_phone    text,
    guest_email    text,
    guest_count    int  NOT NULL,

    gross_amount   numeric(12,2) NOT NULL,
    platform_fee   numeric(12,2) NOT NULL DEFAULT 0,
    cleaning_fee   numeric(12,2) NOT NULL DEFAULT 0,
    currency       char(3) NOT NULL DEFAULT 'MAD',

    source         text NOT NULL,
    external_ref   text,

    status         text NOT NULL,
    notes          text,
    created_at     timestamptz NOT NULL DEFAULT now(),
    cancelled_at   timestamptz,

    CONSTRAINT booking_dates_valid
        CHECK (check_out > check_in),
    CONSTRAINT booking_guests_positive
        CHECK (guest_count > 0),
    CONSTRAINT booking_amounts_non_negative
        CHECK (gross_amount >= 0 AND platform_fee >= 0 AND cleaning_fee >= 0),
    CONSTRAINT booking_fee_not_exceeding_gross
        CHECK (platform_fee <= gross_amount),
    CONSTRAINT booking_source_valid
        CHECK (source IN ('AIRBNB','BOOKING','DIRECT','OTHER')),
    CONSTRAINT booking_status_valid
        CHECK (status IN ('CONFIRMED','IN_PROGRESS','COMPLETED','CANCELLED','NO_SHOW')),
    CONSTRAINT booking_cancelled_has_timestamp
        CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL))
);

ALTER TABLE booking
ADD CONSTRAINT booking_no_overlap
EXCLUDE USING gist (
    property_id WITH =,
    daterange(check_in, check_out, '[)') WITH &&
) WHERE (status IN ('CONFIRMED','IN_PROGRESS'));

CREATE INDEX idx_booking_property_dates
    ON booking (property_id, check_in, check_out);

CREATE INDEX idx_booking_status_dates
    ON booking (status, check_out)
    WHERE status IN ('CONFIRMED','IN_PROGRESS');

CREATE UNIQUE INDEX uq_booking_source_ref
    ON booking (source, external_ref)
    WHERE external_ref IS NOT NULL;
```

#### Half-open intervals: `[check_in, check_out)`

`[10, 15)` means nights 10, 11, 12, 13, 14 — **five nights** — and the 15th is
free.

This matches reality: one guest leaves at 11:00, the next arrives at 15:00, the
same day. Getting this wrong either loses a night on every booking (money) or
double-books real guests (reputation).

It also makes night counting trivial:

```java
long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
```

No `+1`, no `-1`.

#### The overlap condition

```sql
WHERE property_id = ?
  AND check_in  < :requestedCheckOut
  AND check_out > :requestedCheckIn
```

Two comparisons. No `BETWEEN`, no `OR` chains.

Derivation: two ranges do **not** overlap only if one ends before the other
starts. Negate that and you get exactly the two comparisons above.

#### Three money columns, not one

```
gross_amount   3 500 DH   what the guest paid
platform_fee     105 DH   what Airbnb took
cleaning_fee     300 DH   cleaning portion (inside gross)
```

All three are stored because the commission basis may be gross or net of
platform fee, and some owners exclude the cleaning fee from the commission
base. Without the columns, past data cannot be recalculated under a different
rule.

#### Status and the constraint

```
CONFIRMED    blocks dates
IN_PROGRESS  blocks dates
COMPLETED    does not block
CANCELLED    does not block
NO_SHOW      does not block
```

Cancelling a booking frees the dates **with no extra code** — the row simply
leaves the constraint's `WHERE` clause.

`NO_SHOW` is separate from `CANCELLED` because the money differs: a no-show is
usually non-refundable, so there is revenue and commission; a cancellation
often is not.

Allowed transitions:

```
CONFIRMED -> IN_PROGRESS -> COMPLETED
CONFIRMED -> CANCELLED
CONFIRMED -> NO_SHOW
```

`COMPLETED` and `CANCELLED` are terminal. You cannot cancel from
`IN_PROGRESS` — the guest is inside.

#### `external_ref` — store it now

The Airbnb reservation code. Entered manually in v1, but it becomes the
matching key when iCal sync arrives. Without it, every sync creates duplicates.
The column costs nothing today and saves a painful migration later.

### 4.6 vendor

```sql
CREATE TABLE vendor (
    id          uuid PRIMARY KEY,
    name        text NOT NULL,
    type        text NOT NULL,
    phone       text NOT NULL,
    notes       text,
    rating      int,
    active      boolean NOT NULL DEFAULT true,
    user_id     uuid REFERENCES app_user(id),   -- NULL unless they log in
    created_at  timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT vendor_type_valid
        CHECK (type IN ('CLEANING','LAUNDRY','PLUMBING','ELECTRICAL','GENERAL')),
    CONSTRAINT vendor_rating_valid
        CHECK (rating IS NULL OR (rating BETWEEN 1 AND 5))
);
```

#### Why a table rather than a free-text field

Free text produces "Plomberie Guéliz", "plomberie gueliz", "Mohamed sba3" — the
same person four ways, and no answer to "how much did I spend on plumbing this
year?".

#### Why `user_id` is nullable

The cleaner works daily and needs an account. The plumber comes twice a year
and does not. One table serves both: the cleaner has a `user_id`, the plumber
has `NULL`.

> **Principle: leave the door open, but do not build the road until you need
> it.** Giving a vendor an account later is filling in one column, not a
> migration.

### 4.7 cleaning_task

Generated automatically when a booking completes. Conceptually a **turnover** —
the window between one guest leaving and the next arriving.

```sql
CREATE TABLE cleaning_task (
    id                uuid PRIMARY KEY,
    property_id       uuid NOT NULL REFERENCES property(id),
    booking_id        uuid REFERENCES booking(id),       -- the stay that ended
    next_booking_id   uuid REFERENCES booking(id),       -- for the window

    scheduled_date    date NOT NULL,
    available_from    time,
    must_finish_by    time,

    assigned_to       uuid REFERENCES vendor(id),

    status            text NOT NULL DEFAULT 'SCHEDULED',
    started_at        timestamptz,
    completed_at      timestamptz,
    verified_at       timestamptz,

    agreed_price      numeric(12,2),
    expense_id        uuid REFERENCES expense(id),

    notes             text,
    created_at        timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT cleaning_status_valid
        CHECK (status IN ('SCHEDULED','READY','IN_PROGRESS','DONE','VERIFIED','CANCELLED'))
);

CREATE TABLE cleaning_photo (
    id          uuid PRIMARY KEY,
    task_id     uuid NOT NULL REFERENCES cleaning_task(id) ON DELETE CASCADE,
    url         text NOT NULL,
    uploaded_at timestamptz NOT NULL DEFAULT now()
);
```

#### The turnover window

```
Day 15:
  11:00  guest leaves          -> task becomes READY
  14:00  cleaner starts        -> IN_PROGRESS
  15:30  finishes with photos  -> DONE
  16:00  next guest arrives
```

When the window is short, the system should warn:

```
Day 15: check-out 11:00, check-in 15:00 — only 4 hours
```

#### Why the expense is created at VERIFIED, not DONE

`DONE` means the cleaner says it is finished. `VERIFIED` means **you have seen
the photos and accepted**. Bad work is not paid for, and the statement then
contains verified costs rather than claims.

### 4.8 maintenance_ticket

Same shape as cleaning, but triggered by a **problem**, not a booking.

```sql
CREATE TABLE maintenance_ticket (
    id            uuid PRIMARY KEY,
    property_id   uuid NOT NULL REFERENCES property(id),
    title         text NOT NULL,
    description   text,
    priority      text NOT NULL DEFAULT 'NORMAL',
    reported_by   text,
    assigned_to   uuid REFERENCES vendor(id),
    status        text NOT NULL DEFAULT 'OPEN',
    expense_id    uuid REFERENCES expense(id),
    opened_at     timestamptz NOT NULL DEFAULT now(),
    resolved_at   timestamptz,

    CONSTRAINT maintenance_priority_valid
        CHECK (priority IN ('URGENT','HIGH','NORMAL','LOW')),
    CONSTRAINT maintenance_status_valid
        CHECK (status IN ('OPEN','ASSIGNED','IN_PROGRESS','RESOLVED','CANCELLED'))
);
```

Priority matters: a broken water heater in January with a guest arriving
tomorrow is not the same as repainting.

### 4.9 expense

```sql
CREATE TABLE expense (
    id              uuid PRIMARY KEY,
    property_id     uuid NOT NULL REFERENCES property(id),
    booking_id      uuid REFERENCES booking(id),
    vendor_id       uuid REFERENCES vendor(id),

    category        text NOT NULL,
    description     text NOT NULL,
    amount          numeric(12,2) NOT NULL,
    currency        char(3) NOT NULL DEFAULT 'MAD',
    incurred_on     date NOT NULL,

    paid_by         text NOT NULL,
    reimbursable    boolean NOT NULL DEFAULT true,

    approval_status text NOT NULL DEFAULT 'AUTO_APPROVED',
    approved_at     timestamptz,
    approval_note   text,

    receipt_url     text,
    statement_id    uuid REFERENCES owner_statement(id),

    created_at      timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT expense_amount_positive
        CHECK (amount > 0),
    CONSTRAINT expense_category_valid
        CHECK (category IN ('CLEANING','LAUNDRY','MAINTENANCE','SUPPLIES','UTILITIES','OTHER')),
    CONSTRAINT expense_paid_by_valid
        CHECK (paid_by IN ('OPERATOR','OWNER')),
    CONSTRAINT expense_approval_valid
        CHECK (approval_status IN ('AUTO_APPROVED','PENDING','APPROVED','REJECTED')),
    CONSTRAINT expense_owner_paid_not_reimbursable
        CHECK (NOT (paid_by = 'OWNER' AND reimbursable = true)),
    CONSTRAINT expense_approved_has_timestamp
        CHECK (approval_status NOT IN ('APPROVED','REJECTED') OR approved_at IS NOT NULL)
);

CREATE INDEX idx_expense_property_pending
    ON expense (property_id, incurred_on)
    WHERE statement_id IS NULL;

CREATE INDEX idx_expense_booking
    ON expense (booking_id)
    WHERE booking_id IS NOT NULL;

CREATE INDEX idx_expense_statement
    ON expense (statement_id)
    WHERE statement_id IS NOT NULL;
```

#### Three valid combinations, one impossible

| `paid_by` | `reimbursable` | Meaning | In statement |
|---|---|---|---|
| OPERATOR | true | You advanced it, you get it back | **Deducted** |
| OPERATOR | false | You advanced it, you absorb it | Not shown |
| OWNER | false | Owner paid directly | **Informational** |
| OWNER | true | — | **Rejected by constraint** |

The owner cannot reimburse themselves.

#### `statement_id` — the most important column here

```
NULL      -> not yet counted; goes into the next statement
'uuid'    -> already counted in that statement
```

The filter for statement generation is **not** by date:

```sql
WHERE statement_id IS NULL
  AND approval_status IN ('AUTO_APPROVED','APPROVED')
  AND paid_by = 'OPERATOR'
  AND reimbursable = true
```

This means a receipt handed in late still gets counted (in the next statement)
instead of being silently lost, and nothing is ever counted twice.

#### `booking_id` is optional, deliberately

A cleaning after a departure links to a booking; a monthly electricity bill
does not. The link enables the "cost per stay" KPI from the guide (p.10).

#### `receipt_url`

A phone photo of the receipt. Small feature, large effect on trust: the owner
sees you are not inventing numbers.

### 4.10 owner_statement — the frozen report

```sql
CREATE TABLE owner_statement (
    id                   uuid PRIMARY KEY,
    property_id          uuid NOT NULL REFERENCES property(id),
    owner_id             uuid NOT NULL REFERENCES owner(id),
    contract_id          uuid NOT NULL REFERENCES contract(id),

    period_start         date NOT NULL,
    period_end           date NOT NULL,

    -- snapshot of contract terms at issue time
    commission_rate      numeric(5,4) NOT NULL,
    commission_basis     text NOT NULL,
    settlement_model     text NOT NULL,

    bookings_count       int NOT NULL,
    nights_sold          int NOT NULL,
    nights_available     int NOT NULL,
    gross_revenue        numeric(12,2) NOT NULL,
    platform_fees        numeric(12,2) NOT NULL,

    commission_base      numeric(12,2) NOT NULL,
    commission_amount    numeric(12,2) NOT NULL,
    reimbursed_expenses  numeric(12,2) NOT NULL,
    owner_paid_expenses  numeric(12,2) NOT NULL,
    net_to_owner         numeric(12,2) NOT NULL,

    currency             char(3) NOT NULL DEFAULT 'MAD',

    revision             int NOT NULL DEFAULT 1,
    corrects_id          uuid REFERENCES owner_statement(id),

    status               text NOT NULL DEFAULT 'DRAFT',
    issued_at            timestamptz,
    sent_at              timestamptz,
    settled_at           timestamptz,

    pdf_url              text,
    notes                text,
    created_at           timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT statement_period_valid
        CHECK (period_end >= period_start),
    CONSTRAINT statement_status_valid
        CHECK (status IN ('DRAFT','ISSUED','SENT','SETTLED')),
    CONSTRAINT statement_math_checks_out
        CHECK (net_to_owner = gross_revenue - commission_amount - reimbursed_expenses),
    CONSTRAINT statement_issued_has_timestamp
        CHECK (status = 'DRAFT' OR issued_at IS NOT NULL),
    CONSTRAINT statement_counts_non_negative
        CHECK (bookings_count >= 0 AND nights_sold >= 0 AND nights_available > 0)
);

CREATE UNIQUE INDEX uq_statement_property_period
    ON owner_statement (property_id, period_start, period_end, revision)
    WHERE status <> 'DRAFT';
```

#### The rule that separates junior from senior financial code

> **Store the computed result. Never recompute it for display.**

Scenario: January is calculated at 18%. In March the rate rises to 20%. In
April the owner opens the January statement.

If the rate is read from `contract` at display time, January silently shows
20%, the numbers no longer match what was actually paid, and the owner
discovers the system rewrites history. That is unrecoverable.

So `commission_rate`, `commission_basis` and `settlement_model` are **copied
into the statement** at issue time.

#### `nights_available` is not days-in-month

```
December:        31 days
Owner stayed:    -5 days
Available:       26 nights

18 sold -> 18/26 = 69%   (correct)
        -> 18/31 = 58%   (wrong, and it makes you look worse)
```

#### `commission_base` as its own column

So the owner can see **what** the percentage was applied to:

```
gross_revenue      11 200 DH
platform_fees         336 DH
commission_base    10 864 DH   <- 18% applied here
commission_amount   1 955 DH
```

#### The arithmetic constraint

```sql
CHECK (net_to_owner = gross_revenue - commission_amount - reimbursed_expenses)
```

A statement whose arithmetic does not hold cannot be inserted. Note that
`owner_paid_expenses` is absent from the formula — it is informational only.

#### Immutability and corrections

```
DRAFT    calculated, reviewable, editable
ISSUED   official — never modified
SENT     delivered to owner
SETTLED  money moved
```

A mistake found after issuing produces a **correction statement**
(`revision = 2`, `corrects_id` pointing at the original), not an edit. This is
how accounting works everywhere, and correcting transparently builds more trust
than silently editing.

### 4.11 What the statement looks like

```
RELEVÉ DE GESTION — Novembre 2026
Riad Zitoun — Appart 2, Médina, Marrakech
Propriétaire : [name]
Commission : 18% du montant brut

RÉSERVATIONS                      3 séjours · 14 nuits
  Du    Au    Nuits  Source   Montant
  03    07      4    Airbnb   3 200 DH
  12    15      3    Airbnb   2 400 DH
  20    27      7    Direct   5 600 DH
                             ----------
  Brut                        11 200 DH
  Frais plateforme               336 DH

Taux d'occupation : 14 / 30 = 47 %

FRAIS AVANCÉS (remboursables)
  Ménage x 3                     900 DH
  Consommables                   150 DH
                              ---------
                               1 050 DH

PAYÉS PAR LE PROPRIÉTAIRE (information)
  Facture ONEE                   420 DH

DÉCOMPTE
  Revenus bruts               11 200 DH
  Commission (18% de 11 200) - 2 016 DH
  Frais avancés              - 1 050 DH
                             ----------
  NET PROPRIÉTAIRE              8 134 DH

-> Montant à nous régler : 3 066 DH
   (les loyers ont été encaissés sur votre compte)
```

The last line changes with `settlement_model`.

### 4.12 Money handling

**Never `double`. Never `float`. Not once.**

```java
0.1 + 0.2          // 0.30000000000000004
12000.0 * 0.18     // 2160.0000000000005
```

An 8 639,99 DH statement instead of 8 640,00 does not read as a floating-point
artefact to an owner. It reads as "this person cannot do arithmetic".

Rules:

- `BigDecimal` constructed **from strings**, never from a double
- compare with `compareTo`, not `equals` (2.0 vs 2.00)
- always specify scale and `RoundingMode` on division
- better: a `Money` value object wrapping minor units as a `long`, with
  `Math.addExact` and a mandatory currency
- in PostgreSQL: `numeric(12,2)` plus an explicit `currency` column

> An amount without a currency is meaningless. Keep them together everywhere,
> including in API responses.

### 4.13 Commission calculation

Lives in its own class. Pure functions, no database, no Spring.

Inputs that must be explicit:

| Question | Why it matters |
|---|---|
| Gross or net of platform fee? | ~2 900 DH/year on 4 properties |
| Cancellation — commission on the penalty? | Contract decision |
| Early departure — on booked or actual nights? | Contract decision |
| Cleaning fee inside the commission base? | Contract decision |
| Rounding mode? | Pick one, document it, never change it |

The result should carry an `explanation` string ("18% of 11 640, gross less
platform fee"). When the owner asks where a number came from, the answer is in
the system.

Property-based tests (jqwik) assert the invariants over hundreds of random
cases:

```
commission + netToOwner == base
commission >= 0
commission <= base
```

> These questions are **commercial, not technical**. They belong in the signed
> contract before a line of code is written. The code applies the policy; it
> does not invent it.

---

## 5. Architecture

### 5.1 Shape: modular monolith

One deployable. Strict internal boundaries. **Not microservices.**

Microservices solve an **organisational** problem — many teams deploying
independently. With one developer they deliver network calls instead of method
calls, distributed transactions instead of `@Transactional`, several
deployments instead of one, and tracing infrastructure to replace a stack
trace. All of the cost, none of the benefit.

> In an interview, "I built a modular monolith and can explain exactly when I
> would split it" is a **stronger** answer than "I used microservices". The
> first shows judgement; the second shows trend-following.

### 5.2 Layers

```
API             HTTP in, DTOs, validation, error mapping
Application     services, transactions, cross-module orchestration
Domain          entities, rules, calculations
Infrastructure  repositories, files, PDF, WhatsApp
```

Dependencies point **downward only**. The domain knows nothing about HTTP or
SQL.

> **The domain has no dependencies.** Commission calculation must not know a
> database exists. That is what makes it testable in milliseconds and portable
> across storage choices.

### 5.3 Modules

```
ma.badr.conciergerie/
├── identity/        users, roles, tokens
├── directory/       owners, properties, vendors
├── contract/        contracts and terms
├── booking/         bookings and availability
├── operations/      cleaning, maintenance
├── finance/         expenses, statements
├── documents/       PDF generation
├── notification/    WhatsApp, email
└── shared/          Money, DateRange, events
```

### 5.4 The boundary rule

```
module/
├── api/        public — other modules may use this
├── internal/   private — off limits
└── Module.java
```

> **A module never reaches into another module's `internal`.**

Wrong:

```
finance -> BookingRepository -> booking table
```

Right:

```
finance -> BookingQueryApi -> (inside booking) -> table
```

Modules exchange **DTOs, not entities**. `booking` exposes `BookingSummary`,
not `Booking` — otherwise `finance` could mutate booking logic.

### 5.5 Enforcement

Intention is not enough. The build must fail:

```
ArchUnit:
  no class in finance imports booking.internal
  no class in domain imports Spring
  no class in domain imports jakarta.persistence
```

At 11pm you will want to make an exception. The test will not let you.

### 5.6 Inter-module communication

**Direct call** when you need an answer now:

```
finance:  "give me November's bookings"
booking:  [list]
```

**Events** when something happened:

```
booking:     BookingCompleted
operations:  (listens) creates a cleaning task
```

The publisher does not know who listens. New listeners are added without
touching the publisher.

Core events:

```
BookingConfirmed      -> operations, notification
BookingCompleted      -> operations (cleaning task)
BookingCancelled      -> operations (cancel tasks)
CleaningTaskVerified  -> finance (record expense)
ExpenseApproved       -> finance
StatementIssued       -> documents (PDF), notification (WhatsApp)
```

Start with in-process Spring events — no infrastructure. When reliability
matters (a listener must not lose work because it threw), move to the
**transactional outbox**: write the event in the same transaction, a poller
publishes it. Only then does a broker become a sensible conversation.

### 5.7 Cross-cutting placement

- **Security** — one filter, scoping applied at query level
- **Transactions** — in the application layer, never in the domain
- **Errors** — one global handler
- **Logging** — every financial operation recorded
- **Time** — `Clock` injected, never `LocalDate.now()`

> Without an injected `Clock`, testing "what happens on day 5 of the month"
> means waiting for day 5.

### 5.8 Honest cost

This structure costs extra code: interfaces, DTOs, mappers. For one developer
it can feel like overhead.

It is chosen anyway because the project is meant to last, it handles money, and
**boundaries can be added at the start but not retrofitted onto tangled code**.

---

## 6. API Design

REST, not GraphQL. The operations here are well-defined commands, not arbitrary
queries, and REST is what the job market uses.

### 6.1 Resource, not action

```
Wrong                     Right
POST /createBooking       POST   /bookings
POST /cancelBooking       POST   /bookings/{id}/cancellation
POST /generateStatement   POST   /statements
```

The URL names a **thing**; the method says what to do with it.

### 6.2 Structure

```
/api/v1/
  auth/  owners/  properties/  contracts/  bookings/
  cleaning-tasks/  maintenance/  vendors/  expenses/
  statements/  dashboard/
  me/        <- cleaner
  portal/    <- owner, signed link
```

`/v1` from day one. By the time you need it, it is too late to add.

### 6.3 Key endpoints

#### Bookings

```
GET    /bookings?property=X&from=...&to=...
POST   /bookings
GET    /bookings/{id}
PATCH  /bookings/{id}
POST   /bookings/{id}/cancellation
POST   /bookings/{id}/no-show
GET    /properties/{id}/availability?from=...&to=...
```

Cancellation is a `POST`, not a `DELETE` — the booking is not erased, it
becomes cancelled, with a reason and a timestamp. `DELETE` would lie about what
happens.

#### Cleaning

```
GET    /cleaning-tasks?date=...&status=...
POST   /cleaning-tasks/{id}/assignment
POST   /cleaning-tasks/{id}/start
POST   /cleaning-tasks/{id}/completion
POST   /cleaning-tasks/{id}/verification
POST   /cleaning-tasks/{id}/photos
```

One endpoint per transition, not `PATCH {status: "DONE"}`. Each transition has
different rules: completion requires photos, verification creates an expense.

#### Statements

```
GET    /statements?property=X&period=2026-11
POST   /statements                 -> draft
GET    /statements/{id}
PATCH  /statements/{id}            -> DRAFT only
POST   /statements/{id}/issue      -> immutable afterwards
POST   /statements/{id}/send
GET    /statements/{id}/pdf
```

After `issue`, any modification attempt returns `409 Conflict`. The
immutability rule is enforced at the API, not only in the database.

#### Cleaner

```
GET    /me/tasks?date=today
POST   /me/tasks/{id}/start
POST   /me/tasks/{id}/completion
POST   /me/tasks/{id}/photos
```

`/me/` rather than `/cleaning-tasks/` — the cleaner does not know property or
booking IDs. The response is deliberately flat:

```json
{
  "tasks": [{
    "id": "...",
    "property": "Riad Zitoun — Appart 2",
    "address": "Derb Sidi...",
    "mapsUrl": "https://maps.google.com/...",
    "availableFrom": "11:00",
    "mustFinishBy": "15:00",
    "status": "READY",
    "notes": "key with the neighbour"
  }]
}
```

No exposed UUIDs, no nesting, and a maps link — the cleaner needs to *get
there*, not read an address.

#### Owner portal

```
GET    /portal/{token}
GET    /portal/{token}/statements
GET    /portal/{token}/statements/{id}
GET    /portal/{token}/statements/{id}/pdf
POST   /portal/{token}/expenses/{id}/approval
```

Token: a signed JWT carrying `ownerId`, valid 30 days, read-only plus approval,
revocable.

#### Dashboard

```
GET /dashboard/today
```

One call, not five that the frontend stitches together.

### 6.4 Conventions

#### IDs

**UUIDv7** externally. Sequential integers let anyone enumerate your bookings;
UUIDv7 is unguessable but still time-sortable, so it indexes well.

#### Dates

ISO 8601. `"2026-12-04"` for a date, `"2026-12-04T11:00:00Z"` for an instant.
The API speaks UTC; the UI converts.

#### Money

```json
"amount": { "value": "3500.00", "currency": "MAD" }
```

A **string**, because JSON parsers turn numbers into floats and lose precision.
Currency always present.

#### Pagination

Cursor-based, not offset. `?page=2` repeats rows when new ones are inserted.

#### Partial responses

```
GET /bookings/{id}?include=property,expenses
```

Core fields by default. Matters most for the cleaner on a weak connection.

### 6.5 Errors — RFC 7807

```json
{
  "type": "https://api.../errors/booking-overlap",
  "title": "Les dates sont déjà réservées",
  "status": 409,
  "detail": "Un séjour existe du 10 au 15 décembre",
  "conflictingBookingId": "...",
  "conflictingPeriod": { "from": "2026-12-10", "to": "2026-12-15" }
}
```

`conflictingBookingId` satisfies F33 — the user learns *which* booking blocks
them.

| Code | When |
|---|---|
| 400 | Malformed request |
| 401 | Not authenticated |
| 403 | Authenticated but forbidden |
| **404** | Does not exist **or is not yours** |
| 409 | Conflict (overlap, issued statement) |
| 422 | Syntactically valid, semantically wrong |

> An owner requesting another owner's booking gets **404**. A 403 would confirm
> the booking exists.

### 6.6 Idempotency

```
POST /cleaning-tasks/{id}/completion
Idempotency-Key: a1b2c3d4
```

The cleaner submits, the connection drops, they submit again. Without an
idempotency key, the expense is recorded twice and the statement is 300 DH
wrong.

Required on: booking creation, expense creation, statement issuing, all cleaner
operations.

### 6.7 Security layers

```
1. Rate limiting
2. Authentication   who you are
3. Authorization    what you may do
4. Scoping          what you can see
```

Scoping is the one that matters:

```
OPERATOR  ->  everything
OWNER     ->  WHERE owner_id = me
CLEANER   ->  WHERE assigned_to = me
```

Enforced at query level, not in each controller. Per-controller checks mean one
forgotten check is one leak.

### 6.8 Documentation

OpenAPI generated from code (`/api/v1/openapi.json`, `/swagger-ui`). A separate
hand-written document goes stale the day after it is published.

### 6.9 Versioning

Adding a field is allowed within a version. Removing one, or changing its
meaning, requires a new version. `/v1` should last years.

---

## 7. Data Flows

### 7.1 Creating a booking

```
operator submits
  -> validate shape
  -> validate ownership
  -> availability query            (user experience)
  -> BEGIN
  -> INSERT booking                (constraint re-checks: correctness)
  -> publish BookingConfirmed
  -> COMMIT
  -> 201 Created
```

#### Why check twice

The query gives the user a good message ("there is a booking from the 10th to
the 15th"). The constraint guarantees correctness even if another booking was
inserted microseconds later.

```
time    Operator A              Operator B
t1      check 10-15: free
t2                              check 12-17: free
t3      INSERT -> ok
t4                              INSERT -> rejected by constraint
```

Without the constraint: two guests, one apartment.

### 7.2 Booking lifecycle (nightly, 00:01)

```
check_in  = today  ->  CONFIRMED   becomes IN_PROGRESS
check_out = today  ->  IN_PROGRESS becomes COMPLETED
                   ->  publish BookingCompleted
```

Idempotent by construction:

```sql
UPDATE booking SET status = 'IN_PROGRESS'
WHERE check_in = :today AND status = 'CONFIRMED'
```

A second run matches nothing.

> Assume every scheduled job runs twice. Design accordingly.

### 7.3 Check-out to statement — the main chain

```
BookingCompleted
  -> operations: find next booking, compute turnover window
  -> create CleaningTask (SCHEDULED)
  -> window < 5h?  -> alert
  -> operator assigns cleaner
  -> cleaner: start        -> IN_PROGRESS
  -> cleaner: finish + 4 photos -> DONE
  -> operator reviews photos    -> VERIFIED
  -> publish CleaningTaskVerified
  -> finance: create Expense (300 DH, CLEANING, statement_id = NULL)
```

### 7.4 Expense and the approval limit

```
record expense
  -> load contract -> auto_approve_limit
  -> amount <= 500 ?
       yes -> AUTO_APPROVED -> enters statement
       no  -> PENDING -> notify owner
                 -> approved -> enters statement
                 -> rejected -> never enters
```

### 7.5 Statement generation (day 5)

```
for each active property:
  load active contract for the period
  load COMPLETED bookings in the period
  load expenses WHERE statement_id IS NULL
  calculate (pure function)
  BEGIN
    INSERT statement (DRAFT) with contract snapshot
    UPDATE expenses SET statement_id = ...
  COMMIT
  notify operator
```

#### Why both writes share a transaction

If the statement is inserted but the expenses are not marked, those expenses
are still `statement_id IS NULL` and will be counted **again** next month. The
owner gets charged twice for the same cleaning.

### 7.6 Issue and deliver

```
operator reviews -> issue
  -> verify status is DRAFT
  -> verify arithmetic
  -> status = ISSUED, issued_at = now()
  -> publish StatementIssued
       -> documents: generate PDF (background), set pdf_url
       -> notification: signed link, WhatsApp message
```

PDF generation takes seconds; the event keeps it off the request path.

### 7.7 Cancellation

```
cancel booking
  -> verify status is CONFIRMED (not IN_PROGRESS — guest is inside)
  -> status = CANCELLED, cancelled_at = now()
  -> dates free automatically (row leaves the constraint predicate)
  -> publish BookingCancelled
       -> operations: cancel related cleaning tasks
```

Cancelling a booking already counted in an **issued** statement does not edit
that statement. It appears as a correction line in the next one:

```
Correction: cancellation of booking 10-15 November   -2 400 DH
```

### 7.8 Cleaner on a weak connection

```
page loads -> tasks cached locally
cleaner taps Start   -> queued locally
(connection drops)
cleaner finishes + photos -> queued locally
connection returns -> queue sent in order, with Idempotency-Key
server processes each exactly once
```

Three techniques: local storage, idempotency keys, client-side image
compression (4 MB to ~400 KB).

In the Médina this is not a nicety. Without it, tasks go unrecorded.

### 7.9 Owner opens the statement

```
taps WhatsApp link
  -> GET /portal/{token}
  -> verify signature, expiry, not revoked
  -> extract ownerId
  -> load statements WHERE owner_id = ...
  -> simple read-only page
```

### 7.10 Holes this analysis found

| # | Discovery | Fix |
|---|---|---|
| 1 | Availability query alone is not safe | Database constraint |
| 2 | Scheduled jobs can run twice | Idempotent `WHERE` clauses |
| 3 | Statement and expense marking must be atomic | One transaction |
| 4 | PDF generation is slow | Background via event |
| 5 | Cancellation after issuing | Correction, not edit |
| 6 | Weak connection | Offline queue + idempotency |
| 7 | Late receipts | Filter by `statement_id`, not date |

> Seven problems that were invisible in the static design.

---

## 8. Cross-Cutting Concerns

### 8.1 Authentication per actor

| Actor | Method | Lifetime |
|---|---|---|
| Operator | JWT + refresh | 15 min / 7 days |
| Cleaner | Long-lived JWT | 30 days |
| Owner | Signed link | 30 days |

Different because the contexts differ. A cleaner re-authenticating every 15
minutes in the street is a failure; an owner with a password is a phone call to
you.

### 8.2 Scoping

Fragile:

```java
var booking = repo.findById(id);
if (!booking.ownerId().equals(currentUser.ownerId())) {
    throw new ForbiddenException();   // one forgotten check = one leak
}
```

Correct — applied globally at query level:

```
OWNER   -> WHERE owner_id = :currentOwner
CLEANER -> WHERE assigned_to = :currentUser
```

The test that matters most in the whole repo:

```
log in as owner A
request a booking belonging to owner B
assert 404
```

### 8.3 Personal data (Loi 09-08 / CNDP)

| Principle | Application |
|---|---|
| Minimisation | Do not collect what you do not need |
| Retention | Delete guest data after N months |
| Least access | The cleaner does not see the guest's name |
| Encryption | Sensitive fields encrypted |
| Audit | Who accessed what |

Concretely, the cleaner needs to know **when** the guest leaves, not **who**
they are:

```
Yes: "check-out 11:00, 2 people"
No:  "Marie Dupont, +33612345678"
```

> Technical guidance only. Actual CNDP obligations need a legal advisor.

### 8.4 Errors — three families

**Domain errors** (`BookingOverlapException`, `StatementAlreadyIssuedException`)
— expected. Clear message plus useful context.

**Validation errors** — `422` with the list of bad fields.

**System errors** — unexpected. The user sees a reference code; the log holds
the detail.

> Never show stack traces to a user. They describe your internals.

One global handler, one response shape (RFC 7807).

### 8.5 Logging — three levels

**Technical logs** — structured JSON, for diagnosis.

**Audit trail** — mandatory for money:

```
who, when, what operation, on which entity, before/after values
```

Covers: expenses created/modified/deleted, statements generated/issued/sent,
contracts changed, bookings cancelled.

When an owner asks "why this expense?", there has to be an answer.

**Business events** — stored as a log, not just fired. Enables reconstruction
and analytics ("average time between check-out and cleaning").

Never logged: passwords, full tokens, full guest records, card numbers.

### 8.6 Testing

```
        E2E            few
      API tests        some
   Integration         many
      Unit             most
```

**Unit** — `CommissionCalculator`, `AvailabilityRules`, `DateRange`, `Money`.
No Spring, no database. Aim for ~100% on financial calculations.

**Integration** — Testcontainers with **real PostgreSQL**.

> H2 cannot be used. It has no `EXCLUDE` constraints — the migration itself
> would fail.

Three specialised suites:

1. **Concurrency** — two threads, same dates, exactly one succeeds
2. **Architecture** — ArchUnit boundary rules
3. **Property-based** — jqwik invariants on the money calculations

Time is injected:

```java
var clock = Clock.fixed(instant("2026-12-05T00:01:00Z"), ZoneId.of("UTC"));
```

### 8.7 Monitoring

```
GET /health         liveness
GET /health/ready   readiness
```

Technical metrics: latency, error rate, connection pool.

Business metrics: bookings rejected for overlap, overdue cleaning tasks,
expenses awaiting approval, late statements.

> Technical metrics say the system is up. Business metrics say the business is
> working.

Alert discipline: an alert that requires no action is noise, and after a week
you stop seeing it.

### 8.8 Configuration and secrets

Environment variables, never in code or git. Different secrets per
environment.

Secrets held: `DB_PASSWORD`, `JWT_SECRET`, `WHATSAPP_API_KEY`, `STORAGE_KEY`,
`ICAL_ENCRYPTION_KEY`.

> iCal URLs contain secret tokens. Encrypt at rest, never expose through the
> API, never write to logs.

### 8.9 Time handling

```
Storage:  UTC
Display:  Africa/Casablanca
```

But booking dates are special:

```
check_in = 2026-12-10
```

That is a **day**, not an instant. Store `LocalDate`, never `Instant` — stored
as an instant, a 10 December booking can read as 9 December in another
timezone. Morocco also shifts its offset during Ramadan.

### 8.10 Backup

```
daily 03:00  pg_dump, encrypted, off-site, 30-day retention
WAL archiving for point-in-time recovery
```

> **An untested backup is not a backup.**

Monthly: download the latest, restore into a scratch database, verify the data
and migrations, record the result. Fifteen minutes a month against losing
everything.

Photos live in object storage, not the database — they need their own backup,
or old statements lose their evidence.

---

## 9. Deployment

### 9.1 Choice: a single VPS

| Option | Cost | Complexity | Fit |
|---|---|---|---|
| **Single VPS** | 50-100 DH/mo | Low | **Yes** |
| Managed (Railway, Render) | 200-400 DH/mo | Very low | Reasonable |
| Kubernetes | High + time | High | No |
| Serverless | Variable | Medium | No (JVM cold start) |

> Do not solve a problem you do not have.

### 9.2 Topology

```
VPS (2 CPU, 4 GB)
├── Nginx         HTTPS, reverse proxy
├── Application   Spring Boot in Docker
├── PostgreSQL    separate container
└── Backup agent  to off-site storage
```

PostgreSQL is **not** inside the application container — so upgrading the app
never touches the database, and the database can later move to a managed
service without changing the app.

### 9.3 Image

Multi-stage build: full JDK to compile, small JRE to run. ~200 MB instead of
~800 MB.

Rules: do not run as root, pin exact versions (never `latest`), include a
health check.

### 9.4 Environments

```
local       Docker Compose
staging     optional at first
production  VPS
```

Staging is skipped initially. Once a real owner depends on the system, add it —
you cannot experiment in production while an owner is watching.

### 9.5 CI/CD

```
git push
  -> build
  -> unit tests
  -> integration tests (Testcontainers)
  -> ArchUnit
  -> dependency security scan
  -> build image
  -> deploy automatically on green
```

> **No manual deploys. Ever.** Manual deploys skip a step, and then you spend
> two hours working out why production differs from local.

Pipeline must stay under ~5 minutes, or you will start avoiding it.

### 9.6 Migrations

Order: migrations first, then the application.

> **Every migration must work with both the old and the new code.**

Renaming a column safely:

```
v1: add internal_notes
v2: deploy code writing to both
v3: backfill
v4: deploy code reading the new column
v5: drop notes
```

Five steps instead of one — but no downtime and nothing breaks.

Rules: never modify a migration after it is deployed; test migrations against a
copy of production data, because a migration that works on an empty table may
not work on 10 000 rows.

### 9.7 Monitoring stack (minimum viable)

```
Uptime monitoring   UptimeRobot (free)
Error tracking      Sentry (free tier)
Logs                30-day retention
Disk alert          at 80%
```

Page-worthy: site down, database unreachable, backup failed.
Warning-worthy: disk at 80%, monthly statements not generated.

### 9.8 Security in production

HTTPS only (Let's Encrypt), firewall limited to 80/443/SSH, SSH by key,
automatic security updates, rate limiting, and the **database not exposed to
the internet** — reachable only from the application over the internal network.

### 9.9 Incident playbook

| Problem | Response |
|---|---|
| Deploy broke something | Roll back to previous image |
| Migration failed | PostgreSQL rolls back DDL transactionally |
| Database corrupted | Restore from backup |
| Server lost | New VPS, restore |
| Lost credentials | Secrets file backed up separately |

Write this before you need it. Mid-incident is not when you think clearly.

### 9.10 Running cost

```
VPS (2 CPU, 4 GB)     ~80 DH/month
Domain                ~120 DH/year
Object storage        ~20 DH/month
Uptime + Sentry       free
WhatsApp API          usage-based
----------------------------------
                     ~120 DH/month
```

With one property at a 2 000 DH/month commission, infrastructure is ~6% of
revenue. At ten properties it is the same server — cost flat, revenue tenfold.

---

## 10. Build Order

### 10.1 Principle: walking skeleton

Wrong:

```
weeks 1-2  all tables
weeks 3-4  all APIs
weeks 5-6  all screens
week 7     statements
           -> first working thing
```

Seven weeks with nothing to look at. Motivation dies in week three.

Right:

```
weeks 1-2  property -> booking -> PDF statement (thin but working)
week 3     + cleaning
week 4     + expenses
week 5     + owner portal
```

> Build a **thin thread** from one end to the other, then thicken it.

### 10.2 Phases

#### Phase 0 — Foundation (3-4 days)

Spring Boot, PostgreSQL, Flyway, Docker Compose, GitHub Actions,
Testcontainers, ArchUnit, health endpoint.

Done when: `git push` produces a green pipeline and a built image.

> Do not start a feature before this. Retrofitting CI hurts.
> `newShipment` already has most of this — copy it. That is reuse, not cheating.

#### Phase 1 — First thread (1 week)

`owner`, `property`, `booking` with the EXCLUDE constraint, availability check,
simple commission calculation (no expenses yet), basic PDF.

Done when: add a property, add three bookings, generate a statement, download
the PDF, numbers are right.

Not included: expenses, cleaning, UI, users, security.

First test to write: two threads, same dates, exactly one succeeds.

#### Phase 2 — Expenses (4-5 days)

`vendor`, `expense`, the 500 DH limit and approval flow, `statement_id`
double-count protection, expenses section in the statement.

Done when: a 300 DH expense passes and appears; a 3 800 DH expense is PENDING
and does not.

#### Phase 3 — Cleaning (1 week)

`cleaning_task`, generation from `BookingCompleted`, the state machine, photo
upload, automatic expense on verification.

Done when: a completed booking produces a task, and a verified task produces an
expense.

> This is where the event design proves itself — three modules cooperating
> without knowing about each other.

#### Phase 4 — Security (3-4 days)

Users, roles, JWT, global scoping, the 404 test.

Deliberately late: phases 0-3 are solo work, and premature auth slows you down.

> **Do not expose anything to the internet before this phase.**

#### Phase 5 — Operator UI (1.5 weeks)

Today dashboard first (80% of usage), then bookings, expenses, tasks, statement
review and issuing. React + TypeScript.

#### Phase 6 — Cleaner UI (4-5 days)

`/me/tasks`, a very plain page, compressed photo upload, offline queue with
idempotency.

Test: hand it to a non-technical person. If they need instructions, rebuild it.

#### Phase 7 — Owner portal (3-4 days)

Signed link, statement page, expense approval, WhatsApp delivery.

The system is now complete end to end.

#### Phase 8 — Production (3-4 days)

VPS, Nginx, HTTPS, backups (tested), monitoring, automated deploy.

### 10.3 Timeline

| Phase | Days | Cumulative |
|---|---|---|
| 0. Foundation | 4 | 4 |
| 1. First thread | 7 | 11 |
| 2. Expenses | 5 | 16 |
| 3. Cleaning | 7 | 23 |
| 4. Security | 4 | 27 |
| 5. Operator UI | 10 | 37 |
| 6. Cleaner UI | 5 | 42 |
| 7. Owner portal | 4 | 46 |
| 8. Production | 4 | **50 days** |

~7 weeks full-time, ~3-4 months of evenings. **Multiply by 1.5 for reality:
10 weeks / 5 months.**

### 10.4 When to talk to an owner

**Not at phase 8.** Building for five months and then discovering owners wanted
something different wastes five months.

**After phase 1.** You have a real PDF with real numbers from your own
apartment.

The pitch:

> "I am building a conciergerie service. This is the monthly statement you
> would receive. What is missing from it?"

You will hear things you would never have guessed, and the rest of the build
follows what you heard rather than what you assumed.

> **The cheapest code is the code you did not write because you learned it was
> not needed.**

### 10.5 Parallel track

```
weeks 1-2   build (phase 0-1)
week 3      build + talk to 3 owners
weeks 4-6   build (2-4) + collect feedback
week 7      build + choose first owner
weeks 8-10  build (5-7) + prepare the contract
week 11     deploy + run one real property
```

### 10.6 Failure modes to watch for

| Mistake | Symptom | Fix |
|---|---|---|
| Building everything before anything works | Week 4, no screen exists | Back to the thin thread |
| Perfectionism | Three days refactoring | "Working" before "elegant" |
| Unrequested features | "Let me add analytics" | Not in the plan = not now |
| Postponing owners | "Once it is finished" | Talk in week 3 |
| Skipping tests | "I will add them later" | You will not |

The most dangerous is the last pair combined: building for months without a
user, then discovering the product was wrong.

### 10.7 Real definition of success

Not "the system is complete". This:

> **A real owner, not you, received a PDF statement from the system,
> understood it without explanation, and accepted it.**

At that point you have a product rather than a project, a customer rather than
an idea, and a CV story rather than a tutorial.

---

## 11. Decision Log

### Technology

| Decision | Rationale |
|---|---|
| PostgreSQL over MySQL | `EXCLUDE` constraints make overlapping bookings impossible at the database level, not just in application code |
| Java 21 + Spring Boot | Existing skills; matches the target job market |
| Modular monolith | One developer; microservices would add cost with no benefit |
| React + TypeScript | Existing skills |
| REST over GraphQL | Well-defined operations; simpler caching; market standard |
| Single VPS | Sufficient to 50 properties; Kubernetes solves a problem not present |

### Domain

| Decision | Rationale |
|---|---|
| Half-open date intervals `[in, out)` | Matches reality (same-day turnover); makes night counting trivial |
| `numeric` / `BigDecimal` for money | Floating point drifts; owners notice |
| Store statement results, never recompute | A rate change must not rewrite January |
| Contracts versioned, never updated | Preserves the answer to "what were the terms then?" |
| `statement_id` on expenses | Prevents double counting and silent loss of late receipts |
| Expense created at VERIFIED, not DONE | Pay for work you have inspected |
| Separate `vendor` table, nullable `user_id` | Clean history now; accounts later without migration |
| `NO_SHOW` distinct from `CANCELLED` | Different revenue treatment |

### Security

| Decision | Rationale |
|---|---|
| 404 instead of 403 | A 403 confirms existence — itself a leak |
| Scoping at query level | Per-controller checks fail on the first forgotten one |
| Signed link for owners | A password means a phone call to you |
| Idempotency keys | Weak connections cause duplicate submissions |

### Deliberately deferred

| Deferred | Revisit when |
|---|---|
| iCal sync | The apartment is listed on Airbnb |
| Channel manager | More than two platforms matter |
| Owner ledger (running balance) | 3-5 properties |
| Cleaner mobile app | 5+ properties |
| Auto-assignment of cleaners | Several cleaners with real constraints |
| Kafka / outbox | A lost event actually costs something |
| Multi-currency | A non-MAD owner appears |
| AI | See below |

### On AI

AI is useful where there is **no single correct answer**. It must never touch
money, availability, or legal decisions — those have exactly one right answer.

Planned order, once there is data:

1. **Receipt OCR** — daily pain, low risk, human always approves
2. **Guest assistant (RAG over the property file)** — answers wifi and
   directions questions at 11pm; the KPI is response time
3. **Statement narrative** — a paragraph **above** already-computed numbers,
   never computing them
4. **Review analysis** — needs volume

Design now so it can be added later: put it behind an interface, cap spend from
the start, keep a human in the loop for anything financial, and check CNDP
obligations before sending guest data to an external provider.

> "I added ChatGPT" demonstrates nothing. "AI behind an interface, with a spend
> cap, human approval on financial suggestions, and no AI in the calculation
> path" demonstrates judgement.

### Competitive context

Researched December 2026: Guesty, Hostaway, Lodgify, Hospitable (all-in-one);
Breezeway, Properly, SuiteOp, Turno (operations only); CiiRUS, Escapia,
VRPlatform, RNS (accounting and owner statements only).

Two conclusions:

1. The market is large enough that **owner statements alone** supports several
   companies.
2. Competing on feature count is impossible. The differentiators available here
   are local: MAD, French and Arabic, WhatsApp delivery, cash expenses without
   formal invoices, Moroccan legal framework (Loi 80-14, Loi 09-08), and a
   price that makes sense for an owner with one or two apartments in Marrakech.

---

## Appendix: Glossary

| Term | Meaning |
|---|---|
| Conciergerie | Short-term rental management service |
| Mandat de gestion | Management mandate — owner retains ownership |
| Sous-location | Sublease model — operator rents then re-rents |
| Turnover | The window between one guest leaving and the next arriving |
| Gross | What the guest paid, before any deduction |
| Platform fee | What Airbnb/Booking deducted |
| Commission basis | What the commission percentage is applied to |
| Net to owner | What the owner ends up with |
| Statement / Relevé | The monthly report sent to the owner |
| Reimbursable | An operator-advanced expense deducted from the owner's net |
| Half-open interval | `[start, end)` — start included, end excluded |

---

*End of document. Revise as decisions change — and record why.*
