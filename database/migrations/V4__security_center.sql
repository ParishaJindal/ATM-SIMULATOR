-- ============================================================================
-- VaultX ATM Simulation System - Migration V4: Advanced Account Security Center
-- Course: Programming in Java (25CSE0202)
-- Description: Creates login_activity, security_events, and user_sessions tables
-- ============================================================================

-- 1. Login Activity Audit Table
CREATE TABLE IF NOT EXISTS login_activity (
    activity_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NULL,
    account_id BIGINT NULL,
    event_type VARCHAR(50) NOT NULL,
    event_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    browser_info VARCHAR(255) DEFAULT NULL,
    device_info VARCHAR(255) DEFAULT NULL,
    ip_address VARCHAR(64) DEFAULT NULL,
    outcome VARCHAR(50) NOT NULL,
    INDEX idx_login_user_id (user_id),
    INDEX idx_login_event_time (event_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 2. Security Events Audit Log Table
CREATE TABLE IF NOT EXISTS security_events (
    event_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    event_type VARCHAR(50) NOT NULL,
    event_description TEXT NOT NULL,
    device_info VARCHAR(255) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_sec_events_user_id (user_id),
    INDEX idx_sec_events_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 3. Persistent User Sessions Table
CREATE TABLE IF NOT EXISTS user_sessions (
    session_id VARCHAR(128) PRIMARY KEY,
    public_id VARCHAR(64) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL,
    account_id BIGINT NULL,
    device_info VARCHAR(255) DEFAULT NULL,
    ip_address VARCHAR(64) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    last_activity_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NOT NULL,
    is_revoked INT NOT NULL DEFAULT 0,
    INDEX idx_user_sessions_user_id (user_id),
    INDEX idx_user_sessions_public_id (public_id),
    INDEX idx_user_sessions_expires_at (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

