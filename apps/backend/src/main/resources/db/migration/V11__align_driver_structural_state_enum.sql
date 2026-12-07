DO $$
BEGIN
    CREATE TYPE driver_structural_state AS ENUM (
        'AVAILABLE',
        'OFFLINE',
        'ON_DELIVERY',
        'BREAK',
        'BUSY'
    );
EXCEPTION
    WHEN duplicate_object THEN
        NULL;
END
$$;

ALTER TYPE driver_structural_state ADD VALUE IF NOT EXISTS 'ON_DELIVERY';
ALTER TYPE driver_structural_state ADD VALUE IF NOT EXISTS 'BREAK';