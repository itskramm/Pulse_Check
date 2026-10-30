-- ============================================================================
-- Hotfix: Remove NOT NULL constraint from location_updates.alert_id
-- The column exists from the initial schema but blocks inserts from the app.
-- ============================================================================

-- Make alert_id nullable (app sends sos_alert_id as TEXT separately)
ALTER TABLE location_updates ALTER COLUMN alert_id DROP NOT NULL;

SELECT 'location_updates.alert_id constraint removed' AS status;
