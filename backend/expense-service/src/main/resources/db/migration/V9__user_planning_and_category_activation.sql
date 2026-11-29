ALTER TABLE user_profiles
    ADD COLUMN monthly_income DECIMAL(12, 2),
    ADD COLUMN planning_setup_complete BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE categories
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;
