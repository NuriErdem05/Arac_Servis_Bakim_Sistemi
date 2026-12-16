ALTER TABLE vehicles
    ADD COLUMN IF NOT EXISTS registration_number varchar(32),
    ADD COLUMN IF NOT EXISTS registered_by_staff_id bigint REFERENCES users(id);
