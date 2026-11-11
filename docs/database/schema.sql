-- PulseCheck D1 Database Schema
-- Migration from SQLite to Cloudflare D1
-- All timestamps are stored as INTEGER (Unix epoch milliseconds) for consistency

-- ============================================================================
-- USERS TABLE
-- ============================================================================
-- Stores user authentication and profile information
-- Password security: SHA-256 hash with per-user salt
CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    full_name TEXT NOT NULL,
    phone TEXT NOT NULL UNIQUE,
    email TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    salt TEXT NOT NULL,
    gender TEXT,
    permanent_address TEXT,
    work_address TEXT,
    other_addresses TEXT,
    created_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    updated_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000)
);

CREATE INDEX idx_users_phone ON users(phone);
CREATE INDEX idx_users_email ON users(email);

-- ============================================================================
-- CONTACTS TABLE
-- ============================================================================
-- Stores emergency contacts for each user
-- Each user maintains their own list of trusted contacts to alert during SOS
CREATE TABLE IF NOT EXISTS contacts (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    name TEXT NOT NULL,
    affiliation TEXT,
    phone TEXT NOT NULL,
    email TEXT,
    gender TEXT,
    home_address TEXT,
    work_address TEXT,
    other_address TEXT,
    avatar_res TEXT,
    created_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    updated_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_contacts_user_id ON contacts(user_id);
CREATE INDEX idx_contacts_phone ON contacts(phone);

-- ============================================================================
-- NOTIFICATIONS TABLE
-- ============================================================================
-- Stores in-app notifications for users
-- Types: contact_added, sos_sent, sos_received, video_recorded, video_shared, cloud_sync
CREATE TABLE IF NOT EXISTS notifications (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    type TEXT NOT NULL CHECK(type IN ('contact_added', 'sos_sent', 'sos_received', 'video_recorded', 'video_shared', 'cloud_sync')),
    message TEXT NOT NULL,
    time INTEGER NOT NULL,
    sender_id INTEGER,
    is_read INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (sender_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX idx_notifications_user_id ON notifications(user_id);
CREATE INDEX idx_notifications_type ON notifications(type);
CREATE INDEX idx_notifications_time ON notifications(time);
CREATE INDEX idx_notifications_is_read ON notifications(is_read);

-- ============================================================================
-- ALERT_HISTORY TABLE
-- ============================================================================
-- Stores SOS alert event history with location tracking
-- Records the full journey path with distance and duration metrics
CREATE TABLE IF NOT EXISTS alert_history (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    trigger_type TEXT NOT NULL,
    timestamp INTEGER NOT NULL,
    date_display TEXT NOT NULL,
    time_display TEXT NOT NULL,
    contacts_sent TEXT NOT NULL,
    status TEXT NOT NULL CHECK(status IN ('sent', 'failed', 'pending', 'cancelled')),
    location TEXT,
    path_distance REAL,
    path_duration INTEGER,
    path_points TEXT,
    created_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_alert_history_user_id ON alert_history(user_id);
CREATE INDEX idx_alert_history_timestamp ON alert_history(timestamp);
CREATE INDEX idx_alert_history_status ON alert_history(status);

-- ============================================================================
-- VIDEOS TABLE
-- ============================================================================
-- Stores emergency video recording metadata
-- Videos are encrypted and can be shared with contacts
-- Cloud storage integration via cloud_url field
CREATE TABLE IF NOT EXISTS videos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    file_path TEXT NOT NULL,
    file_name TEXT NOT NULL,
    duration_ms INTEGER NOT NULL,
    file_size_bytes INTEGER NOT NULL,
    recorded_at INTEGER NOT NULL,
    alert_id INTEGER,
    shared_count INTEGER NOT NULL DEFAULT 0,
    uploaded_to_cloud INTEGER NOT NULL DEFAULT 0,
    cloud_url TEXT,
    notes TEXT,
    is_encrypted INTEGER NOT NULL DEFAULT 1,
    encryption_iv TEXT,
    viewable_by_user INTEGER NOT NULL DEFAULT 1,
    created_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    updated_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (alert_id) REFERENCES alert_history(id) ON DELETE SET NULL
);

CREATE INDEX idx_videos_user_id ON videos(user_id);
CREATE INDEX idx_videos_alert_id ON videos(alert_id);
CREATE INDEX idx_videos_recorded_at ON videos(recorded_at);
CREATE INDEX idx_videos_uploaded_to_cloud ON videos(uploaded_to_cloud);

-- ============================================================================
-- VIDEO_SHARING TABLE
-- ============================================================================
-- Tracks which contacts have access to view specific videos (for v1.1 feature)
-- Supports the planned contact video viewer with secure signed URLs
CREATE TABLE IF NOT EXISTS video_sharing (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    video_id INTEGER NOT NULL,
    contact_id INTEGER NOT NULL,
    shared_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    access_token TEXT,
    access_expires_at INTEGER,
    view_count INTEGER NOT NULL DEFAULT 0,
    last_viewed_at INTEGER,
    FOREIGN KEY (video_id) REFERENCES videos(id) ON DELETE CASCADE,
    FOREIGN KEY (contact_id) REFERENCES contacts(id) ON DELETE CASCADE,
    UNIQUE(video_id, contact_id)
);

CREATE INDEX idx_video_sharing_video_id ON video_sharing(video_id);
CREATE INDEX idx_video_sharing_contact_id ON video_sharing(contact_id);
CREATE INDEX idx_video_sharing_access_token ON video_sharing(access_token);

-- ============================================================================
-- LOCATION_UPDATES TABLE
-- ============================================================================
-- Stores real-time location updates during active SOS alerts
-- Enables live GPS tracking feature for contacts
CREATE TABLE IF NOT EXISTS location_updates (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    alert_id INTEGER NOT NULL,
    user_id INTEGER NOT NULL,
    latitude REAL NOT NULL,
    longitude REAL NOT NULL,
    accuracy REAL,
    altitude REAL,
    speed REAL,
    bearing REAL,
    timestamp INTEGER NOT NULL,
    created_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    FOREIGN KEY (alert_id) REFERENCES alert_history(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_location_updates_alert_id ON location_updates(alert_id);
CREATE INDEX idx_location_updates_user_id ON location_updates(user_id);
CREATE INDEX idx_location_updates_timestamp ON location_updates(timestamp);

-- ============================================================================
-- FCM_TOKENS TABLE
-- ============================================================================
-- Stores Firebase Cloud Messaging tokens for push notifications
-- Tracks device tokens and subscription topics
CREATE TABLE IF NOT EXISTS fcm_tokens (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    token TEXT NOT NULL UNIQUE,
    device_id TEXT,
    subscribed_topics TEXT,
    created_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    updated_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    last_used_at INTEGER,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_fcm_tokens_user_id ON fcm_tokens(user_id);
CREATE INDEX idx_fcm_tokens_token ON fcm_tokens(token);

-- ============================================================================
-- VERIFICATION_CODES TABLE
-- ============================================================================
-- Stores email verification codes for registration and password reset
-- Codes expire after a set time period
CREATE TABLE IF NOT EXISTS verification_codes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    email TEXT NOT NULL,
    code TEXT NOT NULL,
    purpose TEXT NOT NULL CHECK(purpose IN ('registration', 'password_reset', 'email_verification')),
    created_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    expires_at INTEGER NOT NULL,
    used_at INTEGER,
    is_valid INTEGER NOT NULL DEFAULT 1
);

CREATE INDEX idx_verification_codes_email ON verification_codes(email);
CREATE INDEX idx_verification_codes_code ON verification_codes(code);
CREATE INDEX idx_verification_codes_expires_at ON verification_codes(expires_at);

-- ============================================================================
-- SESSIONS TABLE
-- ============================================================================
-- Stores active user sessions for authentication
-- Supports multi-device login with session tokens
CREATE TABLE IF NOT EXISTS sessions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    session_token TEXT NOT NULL UNIQUE,
    device_info TEXT,
    ip_address TEXT,
    created_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    expires_at INTEGER NOT NULL,
    last_activity_at INTEGER NOT NULL DEFAULT (unixepoch('now') * 1000),
    is_active INTEGER NOT NULL DEFAULT 1,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_sessions_user_id ON sessions(user_id);
CREATE INDEX idx_sessions_session_token ON sessions(session_token);
CREATE INDEX idx_sessions_expires_at ON sessions(expires_at);
CREATE INDEX idx_sessions_is_active ON sessions(is_active);

-- ============================================================================
-- TRIGGERS FOR UPDATED_AT TIMESTAMPS
-- ============================================================================

CREATE TRIGGER update_users_timestamp 
AFTER UPDATE ON users
BEGIN
    UPDATE users SET updated_at = unixepoch('now') * 1000 WHERE id = NEW.id;
END;

CREATE TRIGGER update_contacts_timestamp 
AFTER UPDATE ON contacts
BEGIN
    UPDATE contacts SET updated_at = unixepoch('now') * 1000 WHERE id = NEW.id;
END;

CREATE TRIGGER update_videos_timestamp 
AFTER UPDATE ON videos
BEGIN
    UPDATE videos SET updated_at = unixepoch('now') * 1000 WHERE id = NEW.id;
END;

CREATE TRIGGER update_fcm_tokens_timestamp 
AFTER UPDATE ON fcm_tokens
BEGIN
    UPDATE fcm_tokens SET updated_at = unixepoch('now') * 1000 WHERE id = NEW.id;
END;
