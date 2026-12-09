-- Bookings are assigned to a staff member; overlap is prevented per staff member
-- instead of per provider, so staff of the same provider can work in parallel.

-- Target for composite FK: staff must belong to the booking's provider.
ALTER TABLE provider_staff
    ADD CONSTRAINT provider_staff_id_provider_id_key UNIQUE (id, provider_id);

ALTER TABLE bookings
    ADD COLUMN staff_id BIGINT;

-- Backfill existing bookings to the provider owner's staff row
-- (providers.user_id), creating that row where it doesn't exist yet.
INSERT INTO provider_staff (provider_id, user_id, staff_role)
SELECT DISTINCT p.id, p.user_id, 'OWNER'
FROM providers p
JOIN bookings b ON b.provider_id = p.id
ON CONFLICT (provider_id, user_id) DO NOTHING;

UPDATE bookings b
SET staff_id = ps.id
FROM providers p
JOIN provider_staff ps ON ps.provider_id = p.id AND ps.user_id = p.user_id
WHERE p.id = b.provider_id;

ALTER TABLE bookings
    ALTER COLUMN staff_id SET NOT NULL,
    ADD CONSTRAINT bookings_staff_provider_fkey
        FOREIGN KEY (staff_id, provider_id)
        REFERENCES provider_staff (id, provider_id);

-- Replace per-provider overlap rule with per-staff rule.
-- Adjacent appointments are still allowed.
ALTER TABLE bookings
    DROP CONSTRAINT prevent_booking_overlap;

ALTER TABLE bookings
    ADD CONSTRAINT prevent_staff_booking_overlap
    EXCLUDE USING GIST (
        staff_id WITH =,
        tstzrange(starts_at, ends_at, '[)') WITH &&
    )
    WHERE (status IN ('PENDING', 'CONFIRMED'));

-- Indexes for staff calendars and foreign-key lookups.
CREATE INDEX idx_bookings_staff_date
    ON bookings (staff_id, starts_at);

CREATE INDEX idx_services_provider
    ON services (provider_id);

CREATE INDEX idx_provider_staff_user
    ON provider_staff (user_id);
