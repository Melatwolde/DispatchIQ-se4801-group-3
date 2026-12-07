ALTER TABLE driver_profiles
    ADD COLUMN location_source VARCHAR(10),
    ADD COLUMN location_updated_at TIMESTAMPTZ,
    ADD CONSTRAINT chk_driver_location_source
        CHECK (location_source IS NULL OR location_source IN ('GPS', 'MANUAL'));
