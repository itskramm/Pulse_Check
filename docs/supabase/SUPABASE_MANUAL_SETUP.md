# Supabase Manual Setup - Required Steps

## Issue with CLI
The Supabase CLI requires organization-level access that may not be available. 
The best approach is to use the **Supabase Dashboard SQL Editor** directly.

## ✅ Simple 3-Step Setup (2 minutes)

### Step 1: Execute Main Schema
1. **Open SQL Editor**: https://supabase.com/dashboard/project/yfpmsaqxxfrqchkduhta/sql/new
2. **Copy** the entire contents of `SUPABASE_SCHEMA.sql` (in this folder)
3. **Paste** into the SQL Editor
4. **Click "Run"** or press `Cmd + Enter`
5. Wait for the success message

**Expected output:**
```
Success. No rows returned
```

If you see any errors, note them down.

---

### Step 2: Create Storage Bucket
1. **Go to Storage**: https://supabase.com/dashboard/project/yfpmsaqxxfrqchkduhta/storage/buckets
2. **Click "New bucket"**
3. **Configure**:
   - Name: `sos-videos`
   - Public: **❌ UNCHECKED** (must be private!)
   - File size limit: `100 MB` (or `104857600` bytes)
   - Allowed MIME types: `video/mp4, video/quicktime, video/mpeg, video/x-matroska`
4. **Click "Create bucket"**

---

### Step 3: Verify Setup
Run this query in SQL Editor to verify everything is set up:

```sql
-- Quick verification query
SELECT 
    'Tables' as item,
    COUNT(*)::text as count,
    CASE WHEN COUNT(*) = 8 THEN '✅' ELSE '❌' END as status
FROM information_schema.tables 
WHERE table_schema = 'public' AND table_type = 'BASE TABLE'

UNION ALL

SELECT 
    'RLS Policies',
    COUNT(*)::text,
    CASE WHEN COUNT(*) >= 17 THEN '✅' ELSE '❌' END
FROM pg_policies 
WHERE schemaname = 'public'

UNION ALL

SELECT 
    'Views',
    COUNT(*)::text,
    CASE WHEN COUNT(*) = 3 THEN '✅' ELSE '❌' END
FROM information_schema.views 
WHERE table_schema = 'public'

UNION ALL

SELECT 
    'Storage Buckets',
    COUNT(*)::text,
    CASE WHEN COUNT(*) >= 1 THEN '✅' ELSE '❌' END
FROM storage.buckets 
WHERE name = 'sos-videos';
```

**Expected result:**
```
item             | count | status
-----------------|-------|--------
Tables           | 8     | ✅
RLS Policies     | 17    | ✅
Views            | 3     | ✅
Storage Buckets  | 1     | ✅
```

---

## ✅ You're Done!

Once you see all green checkmarks (✅), your database is ready!

## Next: Test the App

1. **Build the app**:
   ```bash
   cd /Users/mark/Pulse_Check
   ./gradlew clean assembleDebug
   ```

2. **Install on device**:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

3. **Test video recording**:
   - Open the app
   - Hold the SOS button for 15 seconds (records 3 × 5-second segments)
   - Check logs:
     ```bash
     adb logcat | grep -E "Video|Supabase|Upload"
     ```

4. **Verify in Supabase**:
   - Storage → sos-videos → Should see encrypted video files
   - Table Editor → video_recordings → Should see metadata entries

---

## Common Issues

### "relation already exists"
**Solution**: Tables already exist. Just verify they have all the right columns by comparing with the schema.

### "permission denied for schema public"
**Solution**: You need to be logged into the correct Supabase project. Check the project URL matches `yfpmsaqxxfrqchkduhta`.

### Storage bucket creation fails
**Solution**: Create it manually through the dashboard (step 2 above).

---

## Why Not Use CLI?

The Supabase CLI requires:
- Organization-level permissions
- Database password setup
- Project linking authentication

The **dashboard SQL editor** is:
- ✅ Simpler and faster
- ✅ Direct database access
- ✅ Better error messages
- ✅ Visual confirmation

For this setup, the dashboard is the recommended approach.

---

## Summary

| Step | Action | Time | Status |
|------|--------|------|--------|
| 1 | Run SUPABASE_SCHEMA.sql | 1 min | ⏳ Pending |
| 2 | Create sos-videos bucket | 30 sec | ⏳ Pending |
| 3 | Verify with test query | 30 sec | ⏳ Pending |

**Total time: ~2 minutes**

Once complete, your app will have:
- ✅ 8 database tables with RLS security
- ✅ 17 security policies protecting user data
- ✅ 3 views for analytics
- ✅ 1 private storage bucket for encrypted videos
- ✅ Complete backend for emergency alert system

---

*Created: 2026-09-30*
*Project: yfpmsaqxxfrqchkduhta*
