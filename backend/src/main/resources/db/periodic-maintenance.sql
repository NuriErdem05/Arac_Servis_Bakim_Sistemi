ALTER TABLE service_records
    ADD COLUMN IF NOT EXISTS periodic_maintenance boolean;
