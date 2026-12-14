-- Bookings. The heart of the system.

CREATE TABLE booking (
    id             uuid PRIMARY KEY,
    property_id    uuid NOT NULL REFERENCES property(id),

    check_in       date NOT NULL,
    check_out      date NOT NULL,

    guest_name     text NOT NULL,
    guest_phone    text,
    guest_email    text,
    guest_count    int  NOT NULL,

    -- Three separate amounts, because the commission basis may be gross or
    -- net of platform fee, and some owners exclude the cleaning fee from the
    -- base. Without all three, past bookings cannot be recalculated under a
    -- different rule.
    gross_amount   numeric(12,2) NOT NULL,
    platform_fee   numeric(12,2) NOT NULL DEFAULT 0,
    cleaning_fee   numeric(12,2) NOT NULL DEFAULT 0,
    currency       varchar(3) NOT NULL DEFAULT 'MAD',

    source         text NOT NULL,
    external_ref   text,          -- the Airbnb code; the matching key for sync later

    status         text NOT NULL,
    notes          text,
    created_at     timestamptz NOT NULL DEFAULT now(),
    cancelled_at   timestamptz,

    CONSTRAINT booking_dates_valid
        CHECK (check_out > check_in),
    CONSTRAINT booking_guest_name_not_blank
        CHECK (length(trim(guest_name)) > 0),
    CONSTRAINT booking_guests_positive
        CHECK (guest_count > 0),
    CONSTRAINT booking_amounts_non_negative
        CHECK (gross_amount >= 0 AND platform_fee >= 0 AND cleaning_fee >= 0),
    CONSTRAINT booking_fee_not_exceeding_gross
        CHECK (platform_fee <= gross_amount),
    CONSTRAINT booking_cleaning_not_exceeding_gross
        CHECK (cleaning_fee <= gross_amount),
    CONSTRAINT booking_source_valid
        CHECK (source IN ('AIRBNB','BOOKING','DIRECT','OTHER')),
    CONSTRAINT booking_status_valid
        CHECK (status IN ('CONFIRMED','IN_PROGRESS','COMPLETED','CANCELLED','NO_SHOW')),
    -- Bidirectional: a cancelled booking has a timestamp, and a booking with
    -- a timestamp is cancelled. Neither half can drift from the other.
    CONSTRAINT booking_cancelled_has_timestamp
        CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL))
);


-- The constraint this whole system depends on.
--
-- '[)' is half-open: a guest leaving on the 15th and another arriving on the
-- 15th do not conflict, which is how a real turnover works.
--
-- The WHERE clause means cancelled and completed bookings stop blocking
-- automatically — no extra code frees the dates.
ALTER TABLE booking
ADD CONSTRAINT booking_no_overlap
EXCLUDE USING gist (
    property_id WITH =,
    daterange(check_in, check_out, '[)') WITH &&
) WHERE (status IN ('CONFIRMED','IN_PROGRESS'));


-- Equality column first, range columns after: that is the order a composite
-- index must be in for a range scan to use it.
CREATE INDEX idx_booking_property_dates
    ON booking (property_id, check_in, check_out);

-- "Who checks out tomorrow?" — only active bookings matter.
CREATE INDEX idx_booking_status_checkout
    ON booking (status, check_out)
    WHERE status IN ('CONFIRMED','IN_PROGRESS');

-- The same Airbnb reservation is never recorded twice. Manual bookings have
-- no external_ref, so the partial index leaves them alone.
CREATE UNIQUE INDEX uq_booking_source_ref
    ON booking (source, external_ref)
    WHERE external_ref IS NOT NULL;
