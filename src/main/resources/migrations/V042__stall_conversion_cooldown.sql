CREATE TABLE IF NOT EXISTS stall_conversions (
    stall_id VARCHAR(128) PRIMARY KEY,
    available_at BIGINT NOT NULL,
    tenancy_started BIGINT NOT NULL,
    original_owner_type VARCHAR(12) NOT NULL,
    original_owner_id VARCHAR(128) NOT NULL
);
