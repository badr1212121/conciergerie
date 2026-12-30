-- Vendors and the expenses they are paid for.

-- A table rather than a free-text field, because free text produces
-- "Plomberie Guéliz", "plomberie gueliz" and "Mohamed sba3" for the same
-- person — and then "how much did plumbing cost this year?" has no answer.
--
-- user_id is nullable on purpose. A cleaner works daily and will need an
-- account (phase 6); a plumber comes twice a year and never will. One table
-- serves both, and granting an account later is filling in one column rather
-- than a migration.
CREATE TABLE vendor (
    id          uuid PRIMARY KEY,
    name        text NOT NULL,
    type        text NOT NULL,
    phone       text NOT NULL,
    notes       text,
    rating      int,
    active      boolean NOT NULL DEFAULT true,
    user_id     uuid,
    created_at  timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT vendor_name_not_blank
        CHECK (length(trim(name)) > 0),
    CONSTRAINT vendor_phone_not_blank
        CHECK (length(trim(phone)) > 0),
    CONSTRAINT vendor_type_valid
        CHECK (type IN ('CLEANING','LAUNDRY','PLUMBING','ELECTRICAL','GENERAL')),
    CONSTRAINT vendor_rating_valid
        CHECK (rating IS NULL OR rating BETWEEN 1 AND 5)
);

CREATE INDEX idx_vendor_active_type
    ON vendor (type, name)
    WHERE active;


CREATE TABLE expense (
    id              uuid PRIMARY KEY,
    property_id     uuid NOT NULL REFERENCES property(id),

    -- Optional: cleaning after a departure belongs to a stay, a monthly
    -- electricity bill does not. The link is what enables the cost-per-stay
    -- figure the owner guide lists as a KPI.
    booking_id      uuid REFERENCES booking(id),
    vendor_id       uuid REFERENCES vendor(id),

    category        text NOT NULL,
    description     text NOT NULL,
    amount          numeric(12,2) NOT NULL,
    currency        varchar(3) NOT NULL DEFAULT 'MAD',
    incurred_on     date NOT NULL,

    paid_by         text NOT NULL,
    reimbursable    boolean NOT NULL DEFAULT true,

    approval_status text NOT NULL DEFAULT 'AUTO_APPROVED',
    approved_at     timestamptz,
    approval_note   text,

    receipt_url     text,

    -- NULL means "not yet counted in any statement". Statement generation
    -- filters on this rather than on incurred_on, so a receipt handed in late
    -- still lands in the next statement instead of being silently lost — and
    -- nothing is ever counted twice.
    statement_id    uuid,

    created_at      timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT expense_description_not_blank
        CHECK (length(trim(description)) > 0),
    CONSTRAINT expense_amount_positive
        CHECK (amount > 0),
    CONSTRAINT expense_category_valid
        CHECK (category IN ('CLEANING','LAUNDRY','MAINTENANCE','SUPPLIES','UTILITIES','OTHER')),
    CONSTRAINT expense_paid_by_valid
        CHECK (paid_by IN ('OPERATOR','OWNER')),
    CONSTRAINT expense_approval_valid
        CHECK (approval_status IN ('AUTO_APPROVED','PENDING','APPROVED','REJECTED')),

    -- The owner does not reimburse themselves.
    CONSTRAINT expense_owner_paid_not_reimbursable
        CHECK (NOT (paid_by = 'OWNER' AND reimbursable = true)),

    -- A decided expense records when it was decided.
    CONSTRAINT expense_decided_has_timestamp
        CHECK (approval_status NOT IN ('APPROVED','REJECTED') OR approved_at IS NOT NULL)
);

-- The index statement generation uses. Partial, because the expenses not yet
-- counted are the few, and they are the only ones that query looks at.
CREATE INDEX idx_expense_uncounted
    ON expense (property_id, incurred_on)
    WHERE statement_id IS NULL;

CREATE INDEX idx_expense_booking
    ON expense (booking_id)
    WHERE booking_id IS NOT NULL;

CREATE INDEX idx_expense_pending
    ON expense (property_id)
    WHERE approval_status = 'PENDING';
