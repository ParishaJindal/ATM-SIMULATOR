-- ============================================================================
-- VaultX ATM Simulation System - Migration V6: ATM PIN Session Security
-- Description: Adds pin_failed_attempts tracking to user_sessions for strict
--              3-attempt ATM PIN enforcement and automatic logout.
-- ============================================================================

ALTER TABLE user_sessions
    ADD COLUMN pin_failed_attempts INT NOT NULL DEFAULT 0;
