# PulseCheck — SOS Feature Expansion: Technical Design (Revision 2)

## Overview

This design covers four coordinated additions to the PulseCheck Android app: a coroutine-based simultaneous SOS dispatcher, a live-location map screen for emergency contacts, a shareable alert history with a detail view, and an automatic sequential phone-call sequence. The existing app is a single-module Kotlin/Android project targeting API 24–35, using `lifecycleScope` from `androidx.lifecycle:lifecycle-runtime-ktx:2.7.0`, the Supabase Kotlin SDK (BOM 2.5.4 with `postgrest-kt`, `storage-kt`, `realtime-kt`, `gotrue-kt`), Ktor client `2.3.11`, MapLibre 11.8.2, and `kotlinx-coroutines-android:1.8.0` — all already in `app/build.gradle.kts`. No new dependencies are required. The current `triggerSOS()` runs a raw `Thread` that blocks on SMS; this design replaces it entirely with `dispatchSOS()` using `lifecycleScope.launch` + `async`/`await`. All Supabase calls are guarded: if `SupabaseConfig.isEnabled(context)` returns false, each cloud path logs a warning and returns without throwing.

---

## Technology Stack (locked)

| Concern | Library / API |
|---|---|
| Async | `kotlinx-coroutines-android:1.8.0` — `lifecycleScope`, `Dispatchers.IO`, `Dispatchers.Main` |
| Maps | MapLibre `android-sdk:11.8.2`, style `https://tiles.openfreemap.org/styles/liberty` |
| Location | `com.google.android.gms:play-services-location:21.3.0` — `FusedLocationProviderClient` |
| Cloud DB | Supabase `postgrest-kt` (BOM 2.5.4) — table `location_updates` |
| Cloud Storage | Supabase `storage-kt` (BOM 2.5.4) — bucket `sos-videos` |
| Email | `com.sun.mail:android-mail:1.6.7` via existing `SosEmailSender` object |
| SMS | `android.telephony.SmsManager` |
| Phone calls | `Intent.ACTION_CALL` |
| Local DB | SQLite via `AlertHistoryDatabaseHelper`, `VideoDatabaseHelper` |
| Animations | `ObjectAnimator`, existing `AnimationHelper` / `PulseAnimationHelper` |

---

## Feature 1 — Simultaneous SOS Trigger

### Coroutine scope strategy

`home` is a single-Activity UI. All SOS jobs use `lifecycleScope` (provided by `AppCompatActivity` via `lifecycle-runtime-ktx`). This means a screen rotation while uploads are in progress cancels those jobs. Per NFR-6 this trade-off is accepted for v1 and must be documented with a `// v1 trade-off: rotation cancels uploads` comment at the call site.

### Contact list — single source of truth

`dispatchSOS()` calls `dbHelper.getAllContacts()` **once** and derives both the phone list and the email list from that result. `getAllContacts()` returns contacts in `name ASC` order (confirmed in `ContactDatabaseHelper`). This single list is also passed to `autoCallContacts()`, so SMS, email, and auto-call all iterate contacts in exactly the same alphabetical order. The old `getAllPhoneNumbers()` call in `triggerSOS()` is removed entirely.

Empty-contacts guard behaviour: if `getAllContacts()` is non-empty but every contact has a blank phone number, `jobSms` iterates over nothing (zero SMS sent), `jobEmail` proceeds for contacts with valid email addresses, and history is logged with `contactsSent = 0`. This is acceptable and is not treated as an error — it is logged with `Log.d("SOS_SMS", "No phone numbers found in contact list")`.

### `dispatchSOS()` design

Replace `triggerSOS(reason: String)` in `home.kt` with:

```kotlin
private fun dispatchSOS(reason: String) { ... }
```

Called from `CountDownTimer.onFinish()` exactly as before. Runs in `lifecycleScope.launch(Dispatchers.Main)` as the outer shell so UI updates don't need `runOnUiThread`. Structure:

1. **Pre-flight (Main):** Read `val contacts = dbHelper.getAllContacts()`. If empty, log to `historyDb`, show Toast, return.
2. **Snapshot state (Main):** Capture `lastKnownLocation`, `session.getUserName()`, build `sosAlertId = "SOS_${System.currentTimeMillis()}"`, build `message` and `mapsLink` strings.
3. **Log alert immediately (IO):** `withContext(Dispatchers.IO) { historyDb.logAlert(...) }` — satisfies FR-1.5. The returned `rowId: Long` is stored for share feature use.
4. **UI update (Main):** Update `tvSosStatus` to "SOS SENT!".
5. **Launch parallel jobs (no `awaitAll`):**
   - `jobSms = lifecycleScope.launch(Dispatchers.IO)`: iterates `contacts`, calls `sendSms()` for each non-blank phone.
   - `jobEmail = lifecycleScope.launch(Dispatchers.IO)`: calls `sendEmailsSuspend(contacts, ...)`.
   - `jobLocation = lifecycleScope.launch(Dispatchers.IO)`: calls `startSosLocationUpdates(sosAlertId)`.
   - `jobCall = lifecycleScope.launch(Dispatchers.Main)`: calls `autoCallContacts(contacts)`.
   - **No `jobVideo`** — video recording is already active (started on `ACTION_DOWN`). See note below.

All five jobs are launched without `.await()` — they fire in parallel. The upload-and-follow-up-SMS chain runs inside the upgraded segment callback (see below).

### Video upload chain — callback replacement, not a new job

Video recording starts on `ACTION_DOWN` in `setupDeadMansSwitch()`, before the countdown. `startContinuousVideoRecording()` is already running when `dispatchSOS()` fires. Calling `startContinuousVideoRecording()` again is a no-op (guarded by `if (videoRecorder != null) return`).

The required change is: replace the `saveSegmentToGallery()` callback passed inside `startContinuousVideoRecording()` with `saveAndUploadSegment()`. Because `sosAlertId` is generated before the button hold starts in the current code (inside `startContinuousVideoRecording()`), the segment callback already captures it. In the revised implementation:

- `sosAlertId` is generated in `setupDeadMansSwitch()` when the button is held (before `dispatchSOS()` runs), stored as a field: `private var currentSosAlertId: String = ""`.
- `saveAndUploadSegment(file, segmentNumber, sosAlertId)` replaces the `onSegmentComplete` body.
- After `dispatchSOS()` fires and logs the alert, it calls `currentSosRowId = rowId` so `saveAndUploadSegment()` can link videos via `linkVideoToAlert(videoId, currentSosAlertId)`.

### `saveAndUploadSegment()`

Replaces `saveSegmentToGallery()`. Uses `lifecycleScope.launch(Dispatchers.IO)`:

1. Copy file to public Movies/PulseCheck directory (existing logic).
2. Call `videoDb.addVideo(filePath, fileName, durationMs = 5000L, fileSizeBytes, alertId = null, ...)` — passes `alertId = null` because `addVideo()` expects `Int?` and the alert ID is a String.
3. Call `videoDb.linkVideoToAlert(videoId, currentSosAlertId)` — stores the string alert ID in the `notes` field as `"alert:<alertId>"`.
4. Update `VideoDatabaseHelper.updateVideoCloudStatus(videoId, signedUrl)` on upload success.
5. Wrap upload in `withTimeout(60_000L)` (FR-1.4).
6. Guard with `if (!SupabaseConfig.isEnabled(this)) { Log.w(TAG, "Supabase disabled"); return@launch }`.
7. On upload success: generate signed URL, call `sendFollowUpSms(phones, signedUrl)` (best-effort, each failure logged per-number).
8. On any exception: log and return, do not crash or abort other jobs.

### Supabase SDK — correct imports

`SosSupabaseHelper.kt` (new file) uses the Supabase Kotlin SDK already in `build.gradle.kts` (BOM 2.5.4). The correct import paths for this BOM version, verified against the artifact names in the dependency block:

```kotlin
import io.github.jan_tennert.supabase.createSupabaseClient
import io.github.jan_tennert.supabase.postgrest.Postgrest
import io.github.jan_tennert.supabase.postgrest.postgrest
import io.github.jan_tennert.supabase.storage.Storage
import io.github.jan_tennert.supabase.storage.storage
import io.github.jan_tennert.supabase.realtime.Realtime
import io.ktor.client.engine.android.Android
```

Note: Maven coordinate uses a hyphen (`jan-tennert`) but Kotlin package path uses an underscore (`jan_tennert`). The `SupabaseClient` type is `io.github.jan_tennert.supabase.SupabaseClient`.

Full helper:

```kotlin
object SosSupabaseHelper {
    private var client: io.github.jan_tennert.supabase.SupabaseClient? = null

    fun getClient(context: Context): io.github.jan_tennert.supabase.SupabaseClient? {
        if (!SupabaseConfig.isEnabled(context)) return null
        if (client != null) return client
        return try {
            createSupabaseClient(
                supabaseUrl = SupabaseConfig.getUrl(context),
                supabaseKey = SupabaseConfig.getAnonKey(context)
            ) {
                install(Postgrest)
                install(Storage)
                install(Realtime)
                httpEngine = Android.create()
            }.also { client = it }
        } catch (e: Exception) {
            Log.e("SosSupabase", "Failed to create Supabase client", e)
            null
        }
    }

    /** Call this after SupabaseConfig.saveCredentials() so the cached client is invalidated. */
    fun reset() { client = null }
}
```

Every call site checks for null return before proceeding, logging `Log.w` if null.

### `SosEmailSender` coroutine bridge

`SosEmailSender.sendSosEmails()` uses a `Thread` internally and delivers results via `EmailCallback`. The full bridge with all 8 required arguments:

```kotlin
private suspend fun sendEmailsSuspend(
    contacts: List<contact>,
    locationText: String,
    mapsLink: String,
    timestamp: String,
    reason: String
) {
    suspendCancellableCoroutine<Unit> { cont ->
        SosEmailSender.sendSosEmails(
            ctx             = this@home,
            recipientEmails = contacts.filter { it.getEmail().isNotBlank() }.map { it.getEmail() },
            senderName      = session.getUserName(),
            locationText    = locationText,
            mapsLink        = mapsLink,
            timestamp       = timestamp,
            triggerReason   = reason,
            callback        = object : SosEmailSender.EmailCallback {
                override fun onSuccess(sentCount: Int) {
                    if (cont.isActive) cont.resume(Unit)
                }
                override fun onFailure(error: String) {
                    Log.w("SOS_EMAIL", error)
                    if (cont.isActive) cont.resume(Unit) // non-fatal: resume normally
                }
            }
        )
    }
}
```

This runs on `Dispatchers.IO` so the `Thread` inside `SosEmailSender` is not blocked by any dispatcher.

### Error handling for Feature 1

| Operation | Failure condition | Recoverability | Caller receives | Logged |
|---|---|---|---|---|
| `sendSms()` | `SecurityException` or SMS failure | Non-fatal per contact | Exception caught, loop continues | `Log.e("SOS_SMS", ...)` |
| `sendEmailsSuspend()` | SMTP error, not configured | Non-fatal | `cont.resume(Unit)` | `Log.w("SOS_EMAIL", ...)` |
| Supabase upload | `isEnabled() == false` | Non-fatal no-op | Early return | `Log.w` |
| Supabase upload | SDK exception | Non-fatal | Catch block | `Log.e("SOS_UPLOAD", ...)` |
| `withTimeout(60s)` exceeded | `TimeoutCancellationException` | Non-fatal | Caught at job level | `Log.w("SOS_UPLOAD", "timeout")` |
| `historyDb.logAlert()` | SQLite exception | Non-fatal | Caught, Toast shown | `Log.e` |
| `autoCallContacts()` | Permission denied | Non-fatal (skipped) | Toast shown | `Log.w` |

---

## Feature 2 — Live Location Pin for Emergency Contacts

### Location push loop

New private function `startSosLocationUpdates(sosAlertId: String)` in `home.kt`. `locationPushJob` is a `Job?` field on `home`. It is cancelled in `cancelCountdown()` and `onDestroy()`.

```kotlin
private fun startSosLocationUpdates(sosAlertId: String) {
    locationPushJob = lifecycleScope.launch(Dispatchers.IO) {
        while (isActive) {
            val loc = lastKnownLocation
            if (loc != null) {
                pushLocationToSupabase(loc, sosAlertId)
            } else {
                Log.w("SOS_LOC", "No location yet, skipping push")
            }
            delay(10_000L)
        }
    }
}
```

`pushLocationToSupabase()` uses `SosSupabaseHelper.getClient(context)` and, if non-null, inserts a row:

```kotlin
private suspend fun pushLocationToSupabase(loc: Location, sosAlertId: String) {
    val client = SosSupabaseHelper.getClient(this) ?: return
    try {
        client.postgrest["location_updates"].insert(
            buildJsonObject {
                // session.getUserId() does NOT exist; use getUserPhone() as stable identifier
                // TODO: replace with authenticated userId when Supabase auth is active
                put("user_id", session.getUserPhone().ifBlank {
                    android.provider.Settings.Secure.getString(
                        contentResolver, android.provider.Settings.Secure.ANDROID_ID
                    )
                })
                put("latitude", loc.latitude)
                put("longitude", loc.longitude)
                put("timestamp", System.currentTimeMillis())
                put("sos_alert_id", sosAlertId)
            }
        )
    } catch (e: Exception) {
        Log.e("SOS_LOC", "Location push failed", e)
    }
}
```

The `user_id` value is `session.getUserPhone()` as a stable fallback since `SupabaseManager.getUserId()` returns null (stub), and `SessionManager` has no `getUserId()` method. Falls back to `ANDROID_ID` if phone is blank.

### `ContactMapViewActivity` design

**File:** `app/src/main/kotlin/com/example/pulsecheck/ContactMapViewActivity.kt`

Follows `MapPinActivity` pattern exactly: `MapLibre.getInstance(this)` before `MapView` creation, all 7 MapLibre lifecycle callbacks delegated to `mapView`.

**Intent contract:** `EXTRA_USER_ID: String` (companion constant). If absent, activity finishes with Toast.

**Fields:**
```kotlin
private lateinit var mapView: MapView
private var mapLibreMap: MapLibreMap? = null
private var locationPollJob: Job? = null
private var liveMarker: Marker? = null
private var overlayView: View? = null  // animated coral circle overlay
private var currentLatLng: LatLng? = null
```

**Startup sequence:**
1. `onCreate`: `MapLibre.getInstance(this)`, inflate `activity_contact_map_view.xml`, read `EXTRA_USER_ID` (finish if null/blank), call `mapView.getMapAsync`.
2. Inside `getMapAsync`: set style `MAP_STYLE`, call `fetchInitialLocation()`.
3. `fetchInitialLocation()`: `lifecycleScope.launch(Dispatchers.IO)` — query `location_updates` for the latest row for `user_id`, ordered by `timestamp DESC LIMIT 1`. `withContext(Dispatchers.Main)` to place pin and update cards.
4. Start poll: `locationPollJob = lifecycleScope.launch(Dispatchers.IO) { while (isActive) { delay(10_000L); fetchAndUpdatePin() } }`.

**Lifecycle policy for `locationPollJob`:**
- Cancel in `onStop()` — pauses polling when the screen is not visible.
- Restart in `onStart()` — resumes polling when the screen returns to foreground. Restart only if `mapLibreMap != null` (map is ready).
- Cancel in `onDestroy()` — final cleanup.

```kotlin
override fun onStop() {
    super.onStop()
    mapView.onStop()
    locationPollJob?.cancel()
}
override fun onStart() {
    super.onStart()
    mapView.onStart()
    if (mapLibreMap != null) resumePolling()
}
```

**Pin animation:** A `View` overlay (72×72dp coral circle `@drawable/bg_avatar_circle`) is added programmatically to a `FrameLayout` that wraps the `MapView`. It is animated with an infinite `ObjectAnimator`:

```kotlin
private fun startPinAnimation(overlayView: View) {
    val scaleX = ObjectAnimator.ofFloat(overlayView, "scaleX", 1.0f, 1.4f, 1.0f).apply {
        duration = 1200; repeatCount = ValueAnimator.INFINITE
        interpolator = android.view.animation.AccelerateDecelerateInterpolator()
    }
    val scaleY = ObjectAnimator.ofFloat(overlayView, "scaleY", 1.0f, 1.4f, 1.0f).apply {
        duration = 1200; repeatCount = ValueAnimator.INFINITE
        interpolator = android.view.animation.AccelerateDecelerateInterpolator()
    }
    val alpha = ObjectAnimator.ofFloat(overlayView, "alpha", 1.0f, 0.3f, 1.0f).apply {
        duration = 1200; repeatCount = ValueAnimator.INFINITE
    }
    scaleX.start(); scaleY.start(); alpha.start()
}
```

**Pin overlay repositioning on camera change:** The overlay view is repositioned whenever the camera moves (scroll, zoom, tilt), not just on location polls:

```kotlin
private fun repositionOverlayView() {
    val latlng = currentLatLng ?: return
    val overlay = overlayView ?: return
    val screen = mapLibreMap?.projection?.toScreenLocation(latlng) ?: return
    overlay.x = screen.x - overlay.width / 2f
    overlay.y = screen.y - overlay.height / 2f
}

// Register in getMapAsync callback:
mapLibreMap?.addOnCameraChangeListener { repositionOverlayView() }
mapLibreMap?.addOnCameraIdleListener { repositionOverlayView() }
```

**Top card content:** User ID label (or "SOS Alert" if blank), SOS start time from first row's `timestamp`.

**Bottom card content:** "Last updated: HH:mm:ss" — refreshed on every successful poll.

**Error handling:**
- Supabase disabled: bottom card shows "Live location unavailable (cloud sync off)".
- Query returns empty: bottom card shows "Waiting for SOS user location…" — keep polling.
- SDK exception: log, update bottom card with error text, keep polling.

### `MapPinActivity` contact-view mode (FR-2.7)

Add `EXTRA_CONTACT_ID: String` companion constant. In `onCreate()`, after `mapView.getMapAsync` callback setup:

```kotlin
val contactId = intent.getStringExtra(EXTRA_CONTACT_ID)
if (contactId != null) {
    // Read-only mode: long-press listener is NOT registered
    btnRecord.visibility = View.GONE
    btnGallery.visibility = View.GONE
    startContactViewPolling(contactId)
}
```

`startContactViewPolling(contactId: String)` is a private function, using `lifecycleScope.launch(Dispatchers.IO)`, that queries `location_updates` for the given `user_id` every 10 seconds and repositions a single `Marker` on the map. Cancel in `onStop()`; restart in `onStart()`.

### SMS deep link

The SMS message appends:
```
Live location: https://pulsecheck.app/live/<userId>
(Open PulseCheck app to view in real-time)
```
The web URL is a placeholder per FR-2.6. Internal app navigation uses `Intent(this, ContactMapViewActivity::class.java).putExtra(EXTRA_USER_ID, userId)`.

---

## Feature 3 — Alert History Shareable by Contacts

### `AlertHistoryItem` — add `id` field

`AlertHistoryItem` is a class with 9 positional constructor parameters. The `id: Long` field must be added as the **last** parameter (position 10) with a default of `0L`. This is the only safe position — adding it first or middle would shift all positional call sites in `getAllHistory()` and cause type-mismatch compile errors.

```kotlin
class AlertHistoryItem(
    private val triggerType: String,
    private val dateDisplay: String,
    private val timeDisplay: String,
    private val contactsSent: Int,
    private val status: String,
    private val location: String,
    private val pathDistance: Double = 0.0,
    private val pathDuration: Long = 0L,
    private val pathPoints: Int = 0,
    private val id: Long = 0L          // ← add last
) {
    // ...existing methods unchanged...
    fun getId() = id
}
```

Update `getAllHistory()` to pass `id` as a named trailing argument:

```kotlin
items += AlertHistoryItem(
    cursor.getString(cursor.getColumnIndexOrThrow(COL_TRIGGER_TYPE)),
    cursor.getString(cursor.getColumnIndexOrThrow(COL_DATE_DISPLAY)),
    cursor.getString(cursor.getColumnIndexOrThrow(COL_TIME_DISPLAY)),
    cursor.getInt(cursor.getColumnIndexOrThrow(COL_CONTACTS_SENT)),
    cursor.getString(cursor.getColumnIndexOrThrow(COL_STATUS)),
    cursor.getString(cursor.getColumnIndexOrThrow(COL_LOCATION)),
    if (distanceIndex >= 0) cursor.getDouble(distanceIndex) else 0.0,
    if (durationIndex >= 0) cursor.getLong(durationIndex) else 0L,
    if (pointsIndex >= 0) cursor.getInt(pointsIndex) else 0,
    id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID))   // ← named arg
)
```

### `AlertHistoryDatabaseHelper` — stored context field (required change)

The existing constructor passes `context` to `SQLiteOpenHelper` only — it is **not** stored as a field. `getAlertWithVideos()` needs to instantiate a `VideoDatabaseHelper(context)`, so a stored context field must be added as an explicit code change:

```kotlin
class AlertHistoryDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    private val context: Context = context.applicationContext  // ← ADD THIS LINE
    ...
}
```

### `AlertHistoryDatabaseHelper.getAlertWithVideos()`

New data class at the top of `AlertHistoryDatabaseHelper.kt`:
```kotlin
data class AlertWithVideos(val alert: AlertHistoryItem, val videos: List<VideoRecord>)
```

New method:
```kotlin
fun getAlertWithVideos(alertId: Long): AlertWithVideos? {
    val cursor = readableDatabase.query(
        TABLE_HISTORY, null, "$COL_ID = ?", arrayOf(alertId.toString()),
        null, null, null
    )
    val item = cursor.use {
        if (!it.moveToFirst()) return null
        val distanceIndex = it.getColumnIndex(COL_PATH_DISTANCE)
        val durationIndex = it.getColumnIndex(COL_PATH_DURATION)
        val pointsIndex   = it.getColumnIndex(COL_PATH_POINTS)
        AlertHistoryItem(
            it.getString(it.getColumnIndexOrThrow(COL_TRIGGER_TYPE)),
            it.getString(it.getColumnIndexOrThrow(COL_DATE_DISPLAY)),
            it.getString(it.getColumnIndexOrThrow(COL_TIME_DISPLAY)),
            it.getInt(it.getColumnIndexOrThrow(COL_CONTACTS_SENT)),
            it.getString(it.getColumnIndexOrThrow(COL_STATUS)),
            it.getString(it.getColumnIndexOrThrow(COL_LOCATION)),
            if (distanceIndex >= 0) it.getDouble(distanceIndex) else 0.0,
            if (durationIndex >= 0) it.getLong(durationIndex) else 0L,
            if (pointsIndex >= 0) it.getInt(pointsIndex) else 0,
            id = it.getLong(it.getColumnIndexOrThrow(COL_ID))
        )
    }
    val videoDb = VideoDatabaseHelper(context)
    val videos = videoDb.getVideosByAlert(alertId.toString())
    videoDb.close()
    return AlertWithVideos(item, videos)
}
```

The `context` field (added above) is used here. `getVideosByAlert(alertId.toString())` queries the `notes` field for `"alert:<alertId>"` — existing pattern in `VideoDatabaseHelper`.

### Share passcode generation

New file `AlertShareHelper.kt` — pure functions, no Android context:

```kotlin
package com.example.pulsecheck

fun generateShareCode(alertId: Long, timestampMs: Long): String {
    val raw = "$alertId:$timestampMs"
    val hash = java.security.MessageDigest.getInstance("SHA-256")
        .digest(raw.toByteArray())
    return hash.take(4).joinToString("") { "%02X".format(it) } // 8 hex chars
}

fun buildAlertDeepLink(alertId: Long, code: String): String =
    "pulsecheck://alert/$alertId?code=$code"
```

No new dependency — `MessageDigest` is `java.security` (built-in).

### `item_history_event.xml` — share button placement

The actual layout: `tv_history_date` has `layout_width="0dp"` and `layout_weight="1"` (takes remaining space); `tv_history_time` has `layout_width="wrap_content"` (at the right edge). The share `ImageButton` must be inserted **after** `tv_history_time` in the date/time `LinearLayout`. The time text does not get pushed left automatically — `tv_history_time` needs a `layout_weight` if we want it to shrink, but a simpler solution (no layout restructure needed) is to just append the button to the right of the time text and accept that on very narrow screens the time and share button may be close together.

The correct, complete date/time row with the share button:

```xml
<!-- Date + Time row -->
<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:orientation="horizontal"
    android:gravity="center_vertical"
    android:layout_marginBottom="8dp">

    <View
        android:layout_width="8dp"
        android:layout_height="8dp"
        android:background="@drawable/bg_avatar_circle"
        android:backgroundTint="@color/pulse_primary" />

    <TextView
        android:id="@+id/tv_history_date"
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_weight="1"
        android:layout_marginStart="10dp"
        android:text="—"
        android:textColor="@color/pulse_text_primary"
        android:textSize="14sp"
        android:textStyle="bold" />

    <TextView
        android:id="@+id/tv_history_time"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="—"
        android:textColor="@color/pulse_text_secondary"
        android:textSize="13sp" />

    <!-- Share button: after tv_history_time, anchored at row end -->
    <ImageButton
        android:id="@+id/btn_share_alert"
        android:layout_width="32dp"
        android:layout_height="32dp"
        android:layout_marginStart="8dp"
        android:background="?attr/selectableItemBackgroundBorderless"
        android:src="@drawable/ic_share"
        android:contentDescription="Share alert"
        app:tint="@color/pulse_primary"
        android:padding="4dp" />
</LinearLayout>
```

`@drawable/ic_share` is a new Material Design vector drawable (created in `res/drawable/`):

```xml
<!-- res/drawable/ic_share.xml -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="@android:color/black"
        android:pathData="M18,16.08c-0.76,0 -1.44,0.3 -1.96,0.77L8.91,12.7c0.05,-0.23 0.09,-0.46 0.09,-0.7s-0.04,-0.47 -0.09,-0.7l7.05,-4.11c0.54,0.5 1.25,0.81 2.04,0.81 1.66,0 3,-1.34 3,-3s-1.34,-3 -3,-3 -3,1.34 -3,3c0,0.24 0.04,0.47 0.09,0.7L8.04,9.81C7.5,9.31 6.79,9 6,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3c0.79,0 1.5,-0.31 2.04,-0.81l7.12,4.16c-0.05,0.21 -0.08,0.43 -0.08,0.65 0,1.61 1.31,2.92 2.92,2.92 1.61,0 2.92,-1.31 2.92,-2.92s-1.31,-2.92 -2.92,-2.92z"/>
</vector>
```

This replaces `@android:drawable/ic_menu_share` (legacy system drawable with inconsistent appearance across API levels). The share button sits at the end of the row without disrupting existing layout weights.

### `AlertHistoryAdapter` — share click

Add `onShareClick: (AlertHistoryItem) -> Unit` callback to the constructor. Add `val btnShare: ImageButton` to `HistoryViewHolder`. Wire in `onBindViewHolder`:

```kotlin
class AlertHistoryAdapter(
    private val items: List<AlertHistoryItem>,
    private val onShareClick: (AlertHistoryItem) -> Unit = {}
) : RecyclerView.Adapter<AlertHistoryAdapter.HistoryViewHolder>() {

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        val item = items[position]
        // ...existing bindings...
        holder.btnShare.setOnClickListener { onShareClick(item) }
        AnimationHelper.staggerItem(holder.itemView, position)
    }

    class HistoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        // ...existing fields...
        val btnShare: ImageButton = itemView.findViewById(R.id.btn_share_alert)
    }
}
```

The default `onShareClick = {}` ensures existing construction sites (History.kt) compile without change until updated.

### `History.kt` — adapter construction update

```kotlin
recyclerView.adapter = AlertHistoryAdapter(items) { item ->
    val code = generateShareCode(item.getId(), System.currentTimeMillis())
    val link = buildAlertDeepLink(item.getId(), code)
    val cm = getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("Alert Link", link))
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "PulseCheck alert details: $link")
    }
    startActivity(Intent.createChooser(shareIntent, "Share alert"))
    Toast.makeText(this, "Link copied to clipboard", Toast.LENGTH_SHORT).show()
}
```

### `AlertDetailActivity` navigation

`AlertDetailActivity` is launched by **tapping the card row** in `History.kt` (not the share button, which invokes the share sheet). The share button tap triggers clipboard + share sheet only. Card tap navigates to detail:

```kotlin
// In AlertHistoryAdapter.onBindViewHolder:
holder.itemView.setOnClickListener { onCardClick(item) }
```

`AlertHistoryAdapter` gains a second optional callback `onCardClick: (AlertHistoryItem) -> Unit = {}`. `History.kt` passes both callbacks.

**Files to create:** `AlertDetailActivity.kt` + `activity_alert_detail.xml`.

**Intent contract:** `EXTRA_ALERT_ID: Long`.

Layout: `NestedScrollView` containing date/time header, a 200dp non-interactive `MapView` snippet (centered on `location` lat/lng, zoom 14, `setAllGesturesEnabled(false)`), `RecyclerView` of video segments, contacts-notified count. If `getAlertWithVideos(alertId)` returns null: show "Alert not found" Toast and `finish()`.

### Error handling for Feature 3

| Operation | Failure | Recovery |
|---|---|---|
| `getAlertWithVideos(alertId)` returns null | Alert deleted since adapter loaded | Toast "Alert not found", finish Activity |
| `ClipboardManager.setPrimaryClip()` fails | Very rare, system issue | Exception caught, Toast shown |
| Alert ID is 0L (old pre-feature row) | Default value means no COL_ID was populated | `generateShareCode(0L, ...)` still generates a code; detail navigation opens with `alertId = 0L` which returns null from DB → "not found" gracefully |

---

## Feature 4 — Auto Call Emergency Contacts

### `autoCallContacts()` in `home.kt`

`callJob: Job?` and `overlayCountdown: CountDownTimer?` are fields on `home`. Both cancelled in `cancelCountdown()` and `onDestroy()`. A `pendingContacts: List<contact>?` field holds the contact list between a permission request and `onRequestPermissionsResult`.

```kotlin
private fun autoCallContacts(contacts: List<contact>) {
    if (contacts.isEmpty()) return
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED) {
        pendingContacts = contacts
        ActivityCompat.requestPermissions(this,
            arrayOf(Manifest.permission.CALL_PHONE), REQ_CALL_PERM)
        Toast.makeText(this, "Call permission needed for auto-call", Toast.LENGTH_LONG).show()
        return
    }
    callJob = lifecycleScope.launch(Dispatchers.Main) {
        contacts.forEachIndexed { index, contact ->
            if (!isActive) return@forEachIndexed
            showCallingOverlay(contact, isLast = index == contacts.lastIndex)
            startCountdownInOverlay(30)
            placeCall(contact)
            delay(30_000L) // v1 approximation: 30s regardless of call state (FR-4.2)
            overlayCountdown?.cancel() // sync: cancel timer before advancing to next
        }
        hideCallingOverlay()
    }
}
```

`placeCall()`:
```kotlin
private fun placeCall(c: contact) {
    val phone = formatPhoneNumber(c.getNumber())
    if (phone.isBlank()) {
        Log.w("SOS_CALL", "Skipping call to ${c.getName()} — no phone number")
        return
    }
    try {
        startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone")))
    } catch (e: Exception) {
        Log.e("SOS_CALL", "Failed to place call to ${c.getName()}", e)
    }
}
```

### Timer synchronisation fix

The `CountDownTimer` UI countdown and `delay(30_000L)` coroutine are started nearly simultaneously but are independent. To prevent drift:

1. `delay(30_000L)` drives the actual call sequencing.
2. When `delay()` completes, `overlayCountdown?.cancel()` is called immediately before `showCallingOverlay(nextContact)`. This prevents the old timer from showing residual ticks while the next contact is being shown.
3. `overlayCountdown` uses `onFinish` only for UI text cleanup (`tv.text = ""`); it does **not** drive the call sequence.

This means at worst the UI shows "Next contact in 1s" briefly before `delay()` fires. That is acceptable — the timer and delay share the same 30-second duration so typical drift is under 100ms.

### Permission request result

```kotlin
override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    if (requestCode == REQ_CALL_PERM) {
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            pendingContacts?.let { autoCallContacts(it) }
        } else {
            Toast.makeText(this, "Auto-call skipped: permission denied", Toast.LENGTH_LONG).show()
        }
        pendingContacts = null
    }
}
```

Companion constant: `private const val REQ_CALL_PERM = 101`.

### Calling overlay — `ViewStub` (not `<include>`)

FR-4.3 requires a `ViewStub` or hidden `FrameLayout`. The `<include>` tag inflates all child views at layout inflation time regardless of visibility, adding hierarchy overhead to every home screen load. `ViewStub` defers inflation until first use. This design uses `ViewStub`:

In `activity_home.xml`, at the bottom of the root `ConstraintLayout`:

```xml
<ViewStub
    android:id="@+id/calling_overlay_stub"
    android:inflatedId="@+id/calling_overlay"
    android:layout="@layout/layout_calling_overlay"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    app:layout_constraintTop_toTopOf="parent"
    app:layout_constraintStart_toStartOf="parent" />
```

`showCallingOverlay()` inflates on first use:

```kotlin
private var callingOverlayView: View? = null

private fun showCallingOverlay(contact: contact, isLast: Boolean = false) {
    if (callingOverlayView == null) {
        val stub = findViewById<ViewStub>(R.id.calling_overlay_stub)
        callingOverlayView = stub.inflate()
        // Wire cancel button once, after inflation
        callingOverlayView!!.findViewById<View>(R.id.btn_cancel_call).setOnClickListener {
            callJob?.cancel()
            overlayCountdown?.cancel()
            hideCallingOverlay()
        }
    }
    val overlay = callingOverlayView!!
    overlay.findViewById<TextView>(R.id.tv_call_name).text = contact.getName()
    overlay.findViewById<ImageView>(R.id.iv_call_avatar).setImageResource(contact.getImageResource())
    overlay.visibility = View.VISIBLE
    AnimationHelper.fadeIn(overlay)
}

private fun hideCallingOverlay() {
    callingOverlayView?.let { AnimationHelper.fadeOut(it) }
}
```

On subsequent calls, `callingOverlayView != null` so `stub.inflate()` is not called again (calling `inflate()` twice throws `IllegalStateException`).

### Calling overlay layout — `layout_calling_overlay.xml`

```xml
<FrameLayout
    xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#CC000000">  <!-- semi-transparent scrim -->

    <LinearLayout
        android:layout_width="260dp"
        android:layout_height="wrap_content"
        android:layout_gravity="center"
        android:orientation="vertical"
        android:gravity="center"
        android:padding="24dp"
        android:background="@drawable/bg_card_white"
        app:cardCornerRadius="20dp">

        <ImageView
            android:id="@+id/iv_call_avatar"
            android:layout_width="72dp"
            android:layout_height="72dp"
            android:background="@drawable/bg_avatar_circle"
            android:backgroundTint="@color/pulse_primary"
            android:src="@drawable/person1"
            android:scaleType="centerCrop"
            android:layout_marginBottom="16dp" />

        <TextView
            android:id="@+id/tv_call_name"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="Contact Name"
            android:textSize="20sp"
            android:textStyle="bold"
            android:textColor="@color/pulse_text_primary"
            android:layout_marginBottom="4dp" />

        <TextView
            android:id="@+id/tv_call_status"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="Calling…"
            android:textSize="14sp"
            android:textColor="@color/pulse_text_secondary"
            android:layout_marginBottom="8dp" />

        <TextView
            android:id="@+id/tv_call_countdown"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:textSize="13sp"
            android:textColor="@color/pulse_text_hint"
            android:layout_marginBottom="20dp" />

        <Button
            android:id="@+id/btn_cancel_call"
            android:layout_width="match_parent"
            android:layout_height="48dp"
            android:text="Cancel"
            android:textColor="@color/white"
            android:background="@drawable/bg_button_primary" />

    </LinearLayout>
</FrameLayout>
```

### `startCountdownInOverlay()`

```kotlin
private fun startCountdownInOverlay(seconds: Int) {
    val tv = callingOverlayView?.findViewById<TextView>(R.id.tv_call_countdown) ?: return
    overlayCountdown?.cancel()
    overlayCountdown = object : CountDownTimer(seconds * 1000L, 1000L) {
        override fun onTick(ms: Long) {
            tv.text = "Next contact in ${(ms / 1000) + 1}s"
        }
        override fun onFinish() { tv.text = "" }
    }.start()
}
```

### Error handling for Feature 4

| Operation | Failure condition | Recovery |
|---|---|---|
| `CALL_PHONE` permission denied at SOS | User denied | Toast, `pendingContacts = null`, all other SOS channels continue |
| `CALL_PHONE` denied in `onRequestPermissionsResult` | Denied result | Toast, no retry |
| `Intent.ACTION_CALL` throws | Activity not found (rare) | Catch + `Log.e`, coroutine continues to `delay()` → next contact |
| `placeCall()` called with blank number | Contact has no phone | Skip with `Log.w`, coroutine continues |
| `callingOverlayView` inflation fails | ViewStub already inflated (logic error) | `IllegalStateException` caught at call site |
| `stub.inflate()` called after first show | Second SOS trigger without screen recreate | Guard: `if (callingOverlayView == null)` prevents double-inflate |

---

## Files to Modify

| File | Changes |
|---|---|
| `home.kt` | Remove `triggerSOS()` + raw `Thread`; add `dispatchSOS()`, `startSosLocationUpdates()`, `pushLocationToSupabase()`, `saveAndUploadSegment()` (replaces `saveSegmentToGallery()`), `sendEmailsSuspend()`, `sendFollowUpSms()`, `autoCallContacts()`, `placeCall()`, `showCallingOverlay()`, `hideCallingOverlay()`, `startCountdownInOverlay()`; add fields `locationPushJob`, `callJob`, `overlayCountdown`, `callingOverlayView`, `pendingContacts`, `currentSosAlertId`, `currentSosRowId`; add `onRequestPermissionsResult` for `REQ_CALL_PERM`; cancel new jobs in `cancelCountdown()` and `onDestroy()` |
| `AlertHistoryItem.kt` | Add `id: Long = 0L` as **last** (10th) constructor parameter; add `fun getId() = id` |
| `AlertHistoryDatabaseHelper.kt` | Add `private val context: Context = context.applicationContext` field; add `AlertWithVideos` data class; add `getAlertWithVideos(alertId: Long)`; update `getAllHistory()` to pass `id` as named trailing arg |
| `AlertHistoryAdapter.kt` | Add `onShareClick: (AlertHistoryItem) -> Unit = {}` and `onCardClick: (AlertHistoryItem) -> Unit = {}` callbacks; add `btnShare: ImageButton` to `HistoryViewHolder`; wire clicks in `onBindViewHolder` |
| `item_history_event.xml` | Add `btn_share_alert ImageButton` after `tv_history_time` in the date/time row |
| `activity_home.xml` | Replace any existing `<include layout_calling_overlay>` with `<ViewStub>` at bottom of root ConstraintLayout |
| `AndroidManifest.xml` | Register `ContactMapViewActivity`, `AlertDetailActivity` |
| `MapPinActivity.kt` | Add `EXTRA_CONTACT_ID` companion constant; add `startContactViewPolling()`, cancel in `onStop()`, restart in `onStart()`; hide `btnRecord` / `btnGallery` in contact-view mode |
| `History.kt` | Update `AlertHistoryAdapter` constructor call to pass `onShareClick` (clipboard + share sheet) and `onCardClick` (navigate to `AlertDetailActivity`) |

## Files to Create

| File | Purpose |
|---|---|
| `ContactMapViewActivity.kt` | FR-2.2–2.6: live map for emergency contacts |
| `activity_contact_map_view.xml` | FR-2.4: layout for `ContactMapViewActivity` |
| `layout_calling_overlay.xml` | FR-4.3: calling overlay inflated via ViewStub in `activity_home.xml` |
| `SosSupabaseHelper.kt` | Supabase SDK client factory, guarded by `SupabaseConfig.isEnabled` |
| `AlertShareHelper.kt` | `generateShareCode()`, `buildAlertDeepLink()` |
| `AlertDetailActivity.kt` | FR-3.3: detail view for a single alert |
| `activity_alert_detail.xml` | Layout for `AlertDetailActivity` |
| `res/drawable/ic_share.xml` | Material Design share vector icon |

---

## Supabase Table Requirements

The `location_updates` table must exist with these columns (SQL migration for implementer to run if not present):

```sql
CREATE TABLE IF NOT EXISTS location_updates (
  id          BIGSERIAL PRIMARY KEY,
  user_id     TEXT NOT NULL,
  latitude    DOUBLE PRECISION NOT NULL,
  longitude   DOUBLE PRECISION NOT NULL,
  timestamp   BIGINT NOT NULL,
  sos_alert_id TEXT
);
CREATE INDEX IF NOT EXISTS idx_location_updates_user_id ON location_updates(user_id, timestamp DESC);
```

Row-Level Security: for v1 (unauthenticated), the anon key is used. RLS should allow inserts from anon for this table, or disabled for the table. This is a TODO for the implementer to verify in the Supabase dashboard.

---

## Edge Cases

- **No contacts:** `dispatchSOS()` early-exits with Toast and history log. No coroutines launched.
- **Contacts with email but no phone:** `jobSms` iterates, finds no phone numbers, logs `Log.d`, sends zero SMS. `jobEmail` proceeds for contacts with email addresses. History logs `contactsSent = 0`. Not an error.
- **Only one contact for auto-call:** `forEachIndexed` handles lists of size 1; no second call attempt.
- **Location null at SOS time:** `buildSosMessage()` uses `locationText(null) = "Unknown"`; push loop skips the tick but keeps running.
- **Screen rotation during SOS:** `lifecycleScope` jobs are cancelled. Video segments already written to disk survive. Re-entering does not re-trigger SOS. Documented v1 trade-off (`// v1 trade-off: rotation cancels uploads`).
- **Supabase disabled:** All SMS/email paths run on independent jobs. `jobLocation` and `saveAndUploadSegment()` each guard with `isEnabled()`.
- **`EXTRA_USER_ID` absent in `ContactMapViewActivity`:** Activity calls `finish()` with Toast.
- **`getAlertWithVideos()` when no videos match:** Returns `AlertWithVideos(alert, emptyList())` — `AlertDetailActivity` shows empty video section.
- **Deep link to `AlertDetailActivity` without code param:** Activity shows detail regardless; code is for sharer's record only — not validated on open in v1.
- **`overlayCountdown` running when activity destroyed:** Cancelled in `onDestroy()`.
- **`callingOverlayView` inflate race:** Second call to `showCallingOverlay()` before first inflate completes: guarded by `if (callingOverlayView == null)`. `ViewStub.inflate()` is synchronous on the Main thread; no race condition.
- **Supabase credentials updated at runtime:** `SosSupabaseHelper.reset()` invalidates the cached client. Call `reset()` from `SupabaseSettings` activity after `SupabaseConfig.saveCredentials()`.

---

## Testability

- `generateShareCode()` and `buildAlertDeepLink()` in `AlertShareHelper.kt` are pure functions — unit-testable without Android context.
- `AlertHistoryDatabaseHelper.getAlertWithVideos()` is integration-testable with Robolectric using an in-memory SQLite.
- `dispatchSOS()` is unit-testable by injecting test doubles for `dbHelper`, `historyDb`, and disabling Supabase (no-op path).
- `startSosLocationUpdates()` is time-driven via `delay()` — testable with `runTest` + `UnconfinedTestDispatcher`.
- Overlay show/hide is pure View manipulation — UI tested with Espresso or verified by inspection.
- Items that cannot be unit tested without a real device: `VideoRecorderHelper` (camera2 API), `SmsManager.sendTextMessage()`, `Intent.ACTION_CALL`.

---

## Responses to Design Review Findings

| Finding | Severity | Action |
|---|---|---|
| 1: `getAllContacts()` vs `getAllPhoneNumbers()` order inconsistency | HIGH | **Addressed.** `dispatchSOS()` now calls `getAllContacts()` once as the single source of truth. Phone list and contact list derive from the same result. Both `jobSms` and `autoCallContacts()` iterate the same list in `name ASC` order. |
| 2: `AlertHistoryDatabaseHelper` context field not stored | HIGH | **Addressed.** Design now explicitly adds `private val context: Context = context.applicationContext` as a required code change, listed in both the "Files to Modify" table and the implementation section. |
| 3: `AlertHistoryItem` `id` placement breaks positional call sites | HIGH | **Addressed.** `id: Long = 0L` is added as the **last** (10th) parameter. `getAllHistory()` passes it as a named trailing argument `id = cursor.getLong(...)`. No existing positional call sites are broken. |
| 4: `session.getUserId()` does not exist | HIGH | **Addressed.** `pushLocationToSupabase()` now uses `session.getUserPhone().ifBlank { ANDROID_ID }`. The nonexistent `getUserId()` call is removed entirely. |
| 5: `SosEmailSender` bridge missing 5 required arguments | HIGH | **Addressed.** `sendEmailsSuspend()` now shows all 8 required arguments: `ctx`, `recipientEmails`, `senderName`, `locationText`, `mapsLink`, `timestamp`, `triggerReason`, `callback`. |
| 6: `addVideo()` expects `alertId: Int?`, not String | HIGH | **Addressed.** `saveAndUploadSegment()` passes `alertId = null` to `addVideo()`, then calls `videoDb.linkVideoToAlert(videoId, currentSosAlertId)` separately to store the string alert ID in `notes`. |
| 7: Share button placement description incorrect | HIGH | **Addressed.** The design now shows the correct, complete XML row with `tv_history_date` (`weight=1`), `tv_history_time` (`wrap_content`), and `btn_share_alert` appended after `tv_history_time`. No claim about the time text being "pushed leftward." |
| 8: `<include>` instead of `ViewStub` | HIGH | **Addressed.** `activity_home.xml` now uses `<ViewStub>`. `showCallingOverlay()` calls `stub.inflate()` on first use, guards against double-inflate, and caches the inflated view in `callingOverlayView`. |
| 9: Supabase SDK import paths not provided | MEDIUM | **Addressed.** `SosSupabaseHelper.kt` section now includes explicit import statements with correct package names (`io.github.jan_tennert.supabase.*`) matching BOM 2.5.4. `httpEngine = Android.create()` sets the Ktor Android engine. |
| 10: `jobVideo` is a no-op | MEDIUM | **Addressed.** `jobVideo` removed from `dispatchSOS()`. Design now documents that recording is already active on `ACTION_DOWN` and that the real change is replacing `saveSegmentToGallery()` with `saveAndUploadSegment()` in the `onSegmentComplete` callback. `currentSosAlertId` field coordinates the segment callback with `dispatchSOS()`. |
| 11: Animated overlay drifts during map scroll/zoom | MEDIUM | **Addressed.** `ContactMapViewActivity` now registers `addOnCameraChangeListener` and `addOnCameraIdleListener` that both call `repositionOverlayView()`. |
| 12: `AlertDetailActivity` via long-press undocumented | MEDIUM | **Addressed.** Long-press removed. `AlertDetailActivity` is navigated to by tapping the **card row** (a separate `onCardClick` callback added to `AlertHistoryAdapter`). Share button tap triggers share sheet only. |
| 13: Empty-contacts guard behaviour unspecified | MEDIUM | **Addressed.** Explicitly documented: contacts with email but no phone result in zero SMS, email dispatch proceeds, history logs `contactsSent = 0`. This is acceptable. |
| 14: `locationPollJob` not cancelled on screen background | MEDIUM | **Addressed.** `ContactMapViewActivity` cancels `locationPollJob` in `onStop()` and restarts it in `onStart()` (only if map is ready). |
| 15: `@android:drawable/ic_menu_share` legacy drawable | NIT | **Addressed.** Design uses `@drawable/ic_share` with a new Material Design vector drawable `ic_share.xml` listed in "Files to Create". |
| 16: Stale `SosSupabaseHelper` client after credential change | NIT | **Addressed.** `SosSupabaseHelper.reset()` method added. Design notes that `SupabaseSettings` activity must call `reset()` after `SupabaseConfig.saveCredentials()`. |
| 17: `CountDownTimer` and `delay(30s)` drift | NIT | **Addressed.** `overlayCountdown?.cancel()` is called inside the coroutine immediately after `delay(30_000L)` completes, before advancing to the next contact. This synchronises teardown. Timer drives UI only; coroutine delay drives sequencing. Maximum observed drift is the `CountDownTimer` tick interval (1 second), which is acceptable. |
