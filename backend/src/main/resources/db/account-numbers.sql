CREATE SEQUENCE IF NOT EXISTS admin_account_number_seq AS bigint MINVALUE 0 START WITH 0;
CREATE SEQUENCE IF NOT EXISTS staff_account_number_seq AS bigint MINVALUE 0 START WITH 0;
CREATE SEQUENCE IF NOT EXISTS customer_account_number_seq AS bigint MINVALUE 0 START WITH 0;

CREATE OR REPLACE FUNCTION assign_account_number() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    role_prefix text;
    serial_number text;
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF OLD.account_number IS NOT NULL AND OLD.role = NEW.role THEN
            NEW.account_number := OLD.account_number;
            RETURN NEW;
        END IF;
    END IF;

    CASE NEW.role
        WHEN 'ADMIN' THEN
            role_prefix := '1';
            serial_number := nextval('admin_account_number_seq')::text;
        WHEN 'STAFF' THEN
            role_prefix := '2';
            serial_number := nextval('staff_account_number_seq')::text;
        WHEN 'USER' THEN
            role_prefix := '3';
            serial_number := nextval('customer_account_number_seq')::text;
        ELSE
            RAISE EXCEPTION 'Unsupported account role: %', NEW.role;
    END CASE;
    NEW.account_number := role_prefix || lpad(serial_number, greatest(3, length(serial_number)), '0');
    RETURN NEW;
END;
$$;

CREATE OR REPLACE TRIGGER users_account_number
BEFORE INSERT OR UPDATE OF role, account_number ON users
FOR EACH ROW EXECUTE FUNCTION assign_account_number();

DO $$
DECLARE
    account_id bigint;
BEGIN
    FOR account_id IN SELECT id FROM users WHERE account_number IS NULL ORDER BY id LOOP
        UPDATE users SET account_number = NULL WHERE id = account_id;
    END LOOP;
END;
$$;

ALTER TABLE users ALTER COLUMN account_number SET NOT NULL;
