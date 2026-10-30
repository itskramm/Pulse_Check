-- ============================================================================
-- PulseCheck v2.0 Migration — Safe incremental update
-- Adds missing columns/tables/policies without dropping existing data
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- ── location_updates: add missing columns if not present ─────────────────────
-- The table may already exist from initial schema with UUID user_id.
-- We add a text_user_id column for phone/ANDROID_ID based lookups.

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_name='location_updates' AND column_name='text_user_id') THEN
        ALTER TABLE location_updates ADD COLUMN text_user_id TEXT DEFAULT '';
    END IF;
END $$;

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_name='location_updates' AND column_name='sos_alert_id') THEN
        ALTER TABLE location_updates ADD COLUMN sos_alert_id TEXT DEFAULT '';
    END IF;
END $$;

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_name='location_updates' AND column_name='timestamp_ms') THEN
        ALTER TABLE location_updates ADD COLUMN timestamp_ms BIGINT
            DEFAULT EXTRACT(EPOCH FROM NOW())::BIGINT * 1000;
    END IF;
END $$;

-- Index on text_user_id for live location queries
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE tablename='location_updates'
                   AND indexname='idx_location_updates_text_user') THEN
        CREATE INDEX idx_location_updates_text_user
            ON location_updates (text_user_id, timestamp_ms DESC);
    END IF;
END $$;

-- RLS policies for location_updates
ALTER TABLE location_updates ENABLE ROW LEVEL SECURITY;

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='location_updates'
                   AND policyname='Anyone can insert location updates') THEN
        CREATE POLICY "Anyone can insert location updates"
            ON location_updates FOR INSERT WITH CHECK (true);
    END IF;
END $$;

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='location_updates'
                   AND policyname='Anyone can read location updates') THEN
        CREATE POLICY "Anyone can read location updates"
            ON location_updates FOR SELECT USING (true);
    END IF;
END $$;

-- ── video_recordings ─────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS video_recordings (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id           UUID REFERENCES auth.users(id) ON DELETE CASCADE NOT NULL,
    alert_id          UUID REFERENCES sos_alerts(id) ON DELETE SET NULL,
    file_name         TEXT NOT NULL,
    file_path         TEXT,
    storage_url       TEXT,
    duration_ms       INTEGER DEFAULT 0,
    file_size_bytes   BIGINT DEFAULT 0,
    recorded_at       TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    uploaded_at       TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    shared_count      INTEGER DEFAULT 0,
    notes             TEXT,
    metadata          JSONB DEFAULT '{}'::jsonb,
    created_at        TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at        TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE tablename='video_recordings'
                   AND indexname='idx_video_recordings_user_id') THEN
        CREATE INDEX idx_video_recordings_user_id ON video_recordings (user_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE tablename='video_recordings'
                   AND indexname='idx_video_recordings_recorded_at') THEN
        CREATE INDEX idx_video_recordings_recorded_at ON video_recordings (recorded_at DESC);
    END IF;
END $$;

ALTER TABLE video_recordings ENABLE ROW LEVEL SECURITY;

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='video_recordings'
                   AND policyname='Users can view own videos') THEN
        CREATE POLICY "Users can view own videos" ON video_recordings
            FOR SELECT USING (auth.uid() = user_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='video_recordings'
                   AND policyname='Users can insert own videos') THEN
        CREATE POLICY "Users can insert own videos" ON video_recordings
            FOR INSERT WITH CHECK (auth.uid() = user_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='video_recordings'
                   AND policyname='Users can update own videos') THEN
        CREATE POLICY "Users can update own videos" ON video_recordings
            FOR UPDATE USING (auth.uid() = user_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='video_recordings'
                   AND policyname='Users can delete own videos') THEN
        CREATE POLICY "Users can delete own videos" ON video_recordings
            FOR DELETE USING (auth.uid() = user_id);
    END IF;
END $$;

CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN NEW.updated_at = NOW(); RETURN NEW; END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS video_recordings_updated_at ON video_recordings;
CREATE TRIGGER video_recordings_updated_at
    BEFORE UPDATE ON video_recordings
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

-- ── video_sharing_log ────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS video_sharing_log (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    video_id        UUID REFERENCES video_recordings(id) ON DELETE CASCADE NOT NULL,
    contact_id      UUID REFERENCES emergency_contacts(id) ON DELETE SET NULL,
    contact_name    TEXT NOT NULL,
    contact_email   TEXT,
    contact_phone   TEXT,
    sharing_method  TEXT NOT NULL,
    shared_at       TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    delivery_status TEXT DEFAULT 'pending',
    error_message   TEXT,
    created_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE tablename='video_sharing_log'
                   AND indexname='idx_video_sharing_log_video_id') THEN
        CREATE INDEX idx_video_sharing_log_video_id ON video_sharing_log (video_id);
    END IF;
END $$;

ALTER TABLE video_sharing_log ENABLE ROW LEVEL SECURITY;

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='video_sharing_log'
                   AND policyname='Users can view own video sharing logs') THEN
        CREATE POLICY "Users can view own video sharing logs"
            ON video_sharing_log FOR SELECT
            USING (video_id IN (SELECT id FROM video_recordings WHERE user_id = auth.uid()));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='video_sharing_log'
                   AND policyname='Users can insert own video sharing logs') THEN
        CREATE POLICY "Users can insert own video sharing logs"
            ON video_sharing_log FOR INSERT
            WITH CHECK (video_id IN (SELECT id FROM video_recordings WHERE user_id = auth.uid()));
    END IF;
END $$;

-- ── Storage bucket ───────────────────────────────────────────────────────────

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'sos-videos', 'sos-videos', false, 104857600,
    ARRAY['video/mp4','video/mpeg','video/quicktime','video/x-matroska']
) ON CONFLICT (id) DO NOTHING;

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='storage'
                   AND tablename='objects'
                   AND policyname='Users can upload own videos to storage') THEN
        CREATE POLICY "Users can upload own videos to storage" ON storage.objects
            FOR INSERT WITH CHECK (
                bucket_id = 'sos-videos' AND
                auth.uid()::text = (storage.foldername(name))[1]
            );
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='storage'
                   AND tablename='objects'
                   AND policyname='Users can read own videos from storage') THEN
        CREATE POLICY "Users can read own videos from storage" ON storage.objects
            FOR SELECT USING (
                bucket_id = 'sos-videos' AND
                auth.uid()::text = (storage.foldername(name))[1]
            );
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='storage'
                   AND tablename='objects'
                   AND policyname='Users can delete own videos from storage') THEN
        CREATE POLICY "Users can delete own videos from storage" ON storage.objects
            FOR DELETE USING (
                bucket_id = 'sos-videos' AND
                auth.uid()::text = (storage.foldername(name))[1]
            );
    END IF;
END $$;

-- ── schema_version ───────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS schema_version (
    version    TEXT PRIMARY KEY,
    applied_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    notes      TEXT
);

INSERT INTO schema_version (version, notes)
VALUES ('2.0', 'Added text_user_id to location_updates, video_recordings, video_sharing_log, sos-videos bucket')
ON CONFLICT (version) DO NOTHING;

SELECT 'PulseCheck v2.0 migration applied successfully' AS status;
