-- ========================================================
-- ATM Simulation System Demo Data
-- Course: Programming in Java (25CSE0202)
-- Database: atm_simulation
-- ========================================================

USE atm_simulation;

-- Clear previous data
DELETE FROM transactions;
DELETE FROM accounts;

-- Reset Auto-Increment
ALTER TABLE accounts AUTO_INCREMENT = 1;
ALTER TABLE transactions AUTO_INCREMENT = 1;

-- ========================================================
-- Insert Demo Accounts
-- PIN 1234 -> e7b91d24f0c8a6358123456789abcdef:7549fedfdc15f6ded75d3a248377a125040d9fd6aa88110ed16c7b923efa34fc
-- PIN 4321 -> e7b91d24f0c8a6358123456789abcdef:d1a02d3334a2bb8819e8bbc288f5663344c12d6f9aa7dd74a9d694562b6eaba7
-- PIN 9999 -> e7b91d24f0c8a6358123456789abcdef:a95495ffd6d2fab43236f1d19bb8e529efe335c84bc5074ffd5c594fb74801d0
-- ========================================================
INSERT INTO accounts (account_number, holder_name, pin_hash, balance, account_status, failed_attempts, created_at)
VALUES 
('100123456789', 'Alice Johnson', 'e7b91d24f0c8a6358123456789abcdef:7549fedfdc15f6ded75d3a248377a125040d9fd6aa88110ed16c7b923efa34fc', 5000.00, 'ACTIVE', 0, DATE_SUB(NOW(), INTERVAL 30 DAY)),
('100987654321', 'Bob Smith', 'e7b91d24f0c8a6358123456789abcdef:d1a02d3334a2bb8819e8bbc288f5663344c12d6f9aa7dd74a9d694562b6eaba7', 12500.50, 'ACTIVE', 0, DATE_SUB(NOW(), INTERVAL 60 DAY)),
('100555666777', 'Charlie Davis', 'e7b91d24f0c8a6358123456789abcdef:a95495ffd6d2fab43236f1d19bb8e529efe335c84bc5074ffd5c594fb74801d0', 250.00, 'ACTIVE', 0, DATE_SUB(NOW(), INTERVAL 15 DAY));

-- ========================================================
-- Insert Seed Transactions for Alice Johnson (account_id = 1)
-- ========================================================
INSERT INTO transactions (account_id, transaction_type, amount, balance_after, status, created_at)
VALUES 
(1, 'DEPOSIT', 3000.00, 3000.00, 'SUCCESS', DATE_SUB(NOW(), INTERVAL 20 DAY)),
(1, 'DEPOSIT', 2500.00, 5500.00, 'SUCCESS', DATE_SUB(NOW(), INTERVAL 10 DAY)),
(1, 'WITHDRAWAL', 500.00, 5000.00, 'SUCCESS', DATE_SUB(NOW(), INTERVAL 2 DAY));

-- ========================================================
-- Insert Seed Transactions for Bob Smith (account_id = 2)
-- ========================================================
INSERT INTO transactions (account_id, transaction_type, amount, balance_after, status, created_at)
VALUES 
(2, 'DEPOSIT', 15000.00, 15000.00, 'SUCCESS', DATE_SUB(NOW(), INTERVAL 45 DAY)),
(2, 'WITHDRAWAL', 2499.50, 12500.50, 'SUCCESS', DATE_SUB(NOW(), INTERVAL 5 DAY));

