ALTER TABLE appointments ADD COLUMN IF NOT EXISTS arrived_at timestamp;
ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS reported_mileage integer;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'appointments'::regclass
          AND conname = 'appointments_status_check'
          AND position('ARRIVED' IN pg_get_constraintdef(oid)) = 0
    ) THEN
        ALTER TABLE appointments DROP CONSTRAINT appointments_status_check;
        ALTER TABLE appointments ADD CONSTRAINT appointments_status_check
            CHECK (status IN ('PENDING', 'CONFIRMED', 'ARRIVED', 'NO_SHOW', 'EXPIRED', 'CANCELLED', 'COMPLETED'));
    END IF;
END
$$;
