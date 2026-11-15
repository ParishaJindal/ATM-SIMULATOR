-- ========================================================
-- VaultX ATM Simulation System - Database Migration V3
-- Money Transfer Between Accounts
-- ========================================================

-- Table: transfers
CREATE TABLE IF NOT EXISTS transfers (
    transfer_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    reference_number VARCHAR(50) NOT NULL UNIQUE,
    sender_account_id BIGINT NOT NULL,
    recipient_account_id BIGINT NOT NULL,
    amount DECIMAL(15, 2) NOT NULL,
    transfer_note VARCHAR(255) DEFAULT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    idempotency_key VARCHAR(100) UNIQUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (sender_account_id) REFERENCES accounts(account_id) ON DELETE CASCADE,
    FOREIGN KEY (recipient_account_id) REFERENCES accounts(account_id) ON DELETE CASCADE,
    CONSTRAINT chk_transfer_amount_positive CHECK (amount > 0.00)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Indexes for transfer queries and performance
CREATE INDEX idx_transfers_sender ON transfers(sender_account_id);
CREATE INDEX idx_transfers_recipient ON transfers(recipient_account_id);
CREATE INDEX idx_transfers_ref ON transfers(reference_number);
CREATE INDEX idx_transfers_idempotency ON transfers(idempotency_key);

