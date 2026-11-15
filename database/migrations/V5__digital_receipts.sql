-- ============================================================================
-- VaultX ATM Simulation System — Database Migration
-- Version: V5__digital_receipts.sql
-- Description: Digital ATM Receipt System reference columns and audit indexes
-- ============================================================================

-- 1. Ensure reference_number column exists on transactions
-- In MySQL: ALTER TABLE transactions ADD COLUMN reference_number VARCHAR(64) UNIQUE;
-- In SQLite: handled via DatabaseConnection schema initialization

ALTER TABLE transactions ADD COLUMN reference_number VARCHAR(64) DEFAULT NULL;

-- 2. Unique index for transaction reference lookups
CREATE UNIQUE INDEX IF NOT EXISTS idx_transactions_reference ON transactions(reference_number);

-- 3. Index on transfers reference number
CREATE INDEX IF NOT EXISTS idx_transfers_ref_receipt ON transfers(reference_number);

