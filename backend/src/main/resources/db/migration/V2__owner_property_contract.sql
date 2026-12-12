-- Owners, their properties, and the management contract that fixes the
-- commercial terms.

CREATE TABLE owner (
    id          uuid PRIMARY KEY,
    full_name   text NOT NULL,
    email       text,
    phone       text NOT NULL,
    city        text,
    notes       text,
    created_at  timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT owner_name_not_blank CHECK (length(trim(full_name)) > 0),
    CONSTRAINT owner_phone_not_blank CHECK (length(trim(phone)) > 0)
);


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

    CONSTRAINT property_name_not_blank CHECK (length(trim(name)) > 0),
    CONSTRAINT property_status_valid CHECK (status IN ('ACTIVE','PAUSED','ARCHIVED')),
    CONSTRAINT property_capacity_positive CHECK (capacity > 0),
    CONSTRAINT property_bedrooms_non_negative CHECK (bedrooms IS NULL OR bedrooms >= 0)
);

CREATE INDEX idx_property_owner ON property (owner_id);


-- The rules table. Every other table records facts; this one records the
-- terms those facts are interpreted under.
--
-- Terms are never UPDATEd. A change ends the current row and inserts a new
-- one, so "what was the rate in January?" always has an answer.
CREATE TABLE contract (
    id                  uuid PRIMARY KEY,
    property_id         uuid NOT NULL REFERENCES property(id),
    owner_id            uuid NOT NULL REFERENCES owner(id),

    start_date          date NOT NULL,
    end_date            date,                      -- NULL = open-ended

    commission_rate     numeric(5,4) NOT NULL,     -- 0.1800 = 18%
    commission_basis    text NOT NULL,
    settlement_model    text NOT NULL,
    auto_approve_limit  numeric(12,2) NOT NULL DEFAULT 500.00,
    currency            varchar(3) NOT NULL DEFAULT 'MAD',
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
    CONSTRAINT contract_limit_non_negative
        CHECK (auto_approve_limit >= 0),
    CONSTRAINT contract_report_day_valid
        CHECK (report_day BETWEEN 1 AND 28)
);

CREATE INDEX idx_contract_property ON contract (property_id);

-- A property cannot be under two active mandates at once.
-- Note '[]' here, not '[)': the end date is inside the contract, unlike a
-- booking where the checkout day belongs to the next guest.
ALTER TABLE contract
ADD CONSTRAINT contract_no_overlap
EXCLUDE USING gist (
    property_id WITH =,
    daterange(start_date, COALESCE(end_date, 'infinity'::date), '[]') WITH &&
) WHERE (status = 'ACTIVE');
