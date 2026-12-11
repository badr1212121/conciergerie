-- btree_gist lets a GiST index combine equality (uuid) with range overlap
-- (daterange). Without it the EXCLUDE constraints that make overlapping
-- bookings impossible cannot be created.
--
-- This is also why H2 cannot be used for tests: it has no EXCLUDE constraints
-- at all, so this migration would fail there.
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- gen_random_uuid() for defaults.
CREATE EXTENSION IF NOT EXISTS pgcrypto;
