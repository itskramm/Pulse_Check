# Quick Supabase Database Status Check

## Current Status: ⚠️ **UNVERIFIED**

The database schema has been **created but not executed** on Supabase yet.

## ⚡ Quick 2-Minute Setup

### Step 1: Execute Schema (1 minute)

1. Open: https://supabase.com/dashboard/project/yfpmsaqxxfrqchkduhta/sql

2. Copy the entire contents of `SUPABASE_SCHEMA.sql`

3. Paste into SQL Editor and click **"Run"**

4. Wait for success message

### Step 2: Verify (30 seconds)

Run this quick check query:

```sql
SELECT 
    (SELECT COUNT(*) FROM information_schema.tables 
     WHERE table_schema = 'public' AND table_type = 'BASE TABLE') as table_count,
    (SELECT COUNT(*) FROM pg_policies WHERE schemaname = 'public') as policy_count,
    (SELECT COUNT(*) FROM information_schema.views 
     WHERE table_schema = 'public') as view_count;
```

**Expected Result:**
```
table_count: 8
policy_count: 17 (or more)
view_count: 3
```

### Step 3: Create Storage Bucket (30 seconds)

1. Go to: https://supabase.com/dashboard/project/yfpmsaqxxfrqchkduhta/storage/buckets

2. Click **"New Bucket"**

3. Configure:
   - **Name**: `sos-videos`
   - **Public**: ❌ **UNCHECKED** (must be private!)
   - **File size limit**: `100 MB`
   - **Allowed MIME types**: `video/mp4, video/quicktime, video/mpeg`

4. Click **"Create Bucket"**

---

## ✅ How to Know It's Working

### Sign 1: Tables Exist
Go to: https://supabase.com/dashboard/project/yfpmsaqxxfrqchkduhta/editor

You should see 8 tables in the sidebar:
- user_profiles
- emergency_contacts  
- sos_alerts
- location_updates
- alert_notifications
- video_recordings
- video_sharing_log
- schema_version

### Sign 2: RLS Enabled
Each table should have a 🔒 lock icon indicating RLS is enabled.

### Sign 3: Storage Bucket Exists
Go to: https://supabase.com/dashboard/project/yfpmsaqxxfrqchkduhta/storage/buckets

You should see `sos-videos` with:
- 🔒 Private
- 0 objects
- 100 MB limit

### Sign 4: App Connection Works
After building the app, check logs:

```bash
adb logcat | grep Supabase
```

Expected output:
```
✅ Supabase initialized successfully
✅ Connected to: https://yfpmsaqxxfrqchkduhta.supabase.co
```

---

## 🚨 Common Issues

### Issue: "relation already exists"
**Meaning:** Tables already exist (maybe from previous attempt)  
**Solution:** Drop tables first OR verify existing tables match schema

```sql
-- Check what tables exist
SELECT table_name FROM information_schema.tables 
WHERE table_schema = 'public' ORDER BY table_name;
```

### Issue: "permission denied"
**Meaning:** Wrong Supabase project or not logged in  
**Solution:** Verify you're on project `yfpmsaqxxfrqchkduhta`

### Issue: No storage bucket
**Meaning:** Bucket creation step skipped  
**Solution:** Manually create bucket (see Step 3 above)

---

## 🧪 Test Video Upload

Once setup is complete, test the full flow:

### 1. Build App
```bash
cd /Users/mark/Pulse_Check
./gradlew clean assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 2. Record Video
- Open app
- Hold SOS button for 15 seconds
- Should record 3 segments (5 seconds each)

### 3. Check Upload
```bash
adb logcat -c
adb logcat | grep -E "Video|Upload|Supabase"
```

Expected logs:
```
📹 Recording segment 1...
✅ Segment saved: SOS_VIDEO_xxx.mp4
🔐 Encrypting video...
✅ Video encrypted
☁️ Uploading to Supabase...
✅ Upload complete
```

### 4. Verify in Supabase
- Storage → sos-videos → Should see encrypted file
- Table Editor → video_recordings → Should see metadata entry

---

## 📊 Database Health Dashboard

Run this query to see overall status:

```sql
SELECT 
    '📊 TABLES' as category,
    (SELECT COUNT(*) FROM information_schema.tables 
     WHERE table_schema = 'public' AND table_type = 'BASE TABLE')::text as count
UNION ALL
SELECT 
    '🔒 RLS POLICIES',
    (SELECT COUNT(*) FROM pg_policies WHERE schemaname = 'public')::text
UNION ALL
SELECT 
    '👁 VIEWS',
    (SELECT COUNT(*) FROM information_schema.views WHERE table_schema = 'public')::text
UNION ALL
SELECT 
    '⚙️ FUNCTIONS',
    (SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema = 'public')::text
UNION ALL
SELECT 
    '⚡ TRIGGERS',
    (SELECT COUNT(*) FROM information_schema.triggers WHERE trigger_schema = 'public')::text;
```

**Healthy Database Output:**
```
📊 TABLES:        8
🔒 RLS POLICIES:  17
👁 VIEWS:         3
⚙️ FUNCTIONS:     1
⚡ TRIGGERS:      3
```

---

## ✅ Quick Checklist

Before testing video features:

- [ ] Opened Supabase SQL Editor
- [ ] Ran `SUPABASE_SCHEMA.sql` successfully
- [ ] Verified 8 tables created
- [ ] Created `sos-videos` storage bucket (private)
- [ ] Bucket has 100MB limit
- [ ] Bucket allows video MIME types
- [ ] Built and installed app on device
- [ ] App logs show "Supabase initialized"
- [ ] Ready to test video recording

---

## 🆘 Need Help?

1. **Check verification query** (shows table/policy counts)
2. **Review SQL Editor errors** (if schema failed)
3. **Check storage bucket settings** (must be private)
4. **Review app logs** (adb logcat | grep Supabase)

---

## 🎯 Bottom Line

**Database is configured:** ✅ Yes (schema file created)  
**Database is executed:** ⚠️ **NEEDS VERIFICATION**  
**Ready for testing:** ❌ Not until schema is executed  

**Next Step:** Run `SUPABASE_SCHEMA.sql` in SQL Editor (2 minutes)

---

*Created: September 30, 2026*  
*Project: yfpmsaqxxfrqchkduhta*
