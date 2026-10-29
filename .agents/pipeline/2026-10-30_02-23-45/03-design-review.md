# PulseCheck SOS Expansion — Design Review
**Document reviewed:** `02-design.md` (Revision 2)  
**Requirements reviewed:** `01-requirements.md`  
**Source verified against:** `/Users/mark/Pulse_Check/app/src/`

---

## Findings

### 1. [HIGH] Supabase SDK import paths are wrong throughout `SosSupabaseHelper.kt`

**Where:** `SosSupabaseHelper.kt` code block in the design; `pushLocationToSupabase()`.

**Problem:** The design states the import package is `io.github.jan_tennert.supabase` (with underscore, including `tennert`). Verified against the actual compiled AAR from the Gradle cache (`supabase-kt-debug.aar` BOM 2.5.4): the real class path is `io/github/jan/supabase/` — no underscore, no `tennert` segment. Correct imports are:

```
io.github.jan.supabase.createSupabaseClient
io.github.jan.supabase.SupabaseClient
io.github.jan.supabase.postgrest.Postgrest
io.github.jan.supabase.postgrest.postgrest          ← extension property
io.github.jan.supabase.storage.Storage
io.github.jan.supabase.storage.storage              ← extension property
io.github.jan.supabase.realtime.Realtime
```

The `jan_tennert` form exists only in the Maven *group ID* (`io.github.jan-tennert.supabase`) as a namespace convention, not in the Kotlin package. Every import in the design using `jan_tennert` will fail with `Unresolved reference` at compile time.

**Fix:** Replace every occurrence of `io.github.jan_tennert.supabase` with `io.github.jan.supabase` in the `SosSupabaseHelper.kt` block and in `pushLocationToSupabase()`. The `SupabaseClient` type annotation must also read `io.github.jan.supabase.SupabaseClient`.

---

### 2. [HIGH] `httpEngine` is not a property on `SupabaseClientBuilder` in BOM 2.5.4

**Where:** `SosSupabaseHelper.kt` code block — `httpEngine = Android.create()`.

**Problem:** In Supabase Kotlin SDK BOM 2.5.4, the Ktor HTTP engine is configured via the `httpConfig` block inside `createSupabaseClient`, not via a top-level `httpEngine =` property. The `SupabaseClientBuilder` class (verified from `supabase-kt-debug.aar`) does not expose `httpEngine` as a direct settable property. Using it as shown will produce a compile error `Unresolved reference: httpEngine`.

**Fix:** Remove the `httpEngine` line. The SDK on Android automatically picks up the Android Ktor engine when `io.ktor:ktor-client-android` is on the classpath (verified: the dependency is already present in `build.gradle.kts`). No explicit engine configuration is needed.

---

### 3. [HIGH] `client.postgrest["location_updates"].insert(buildJsonObject {...})` — API mismatch for BOM 2.5.4

**Where:** `pushLocationToSupabase()` function body.

**Problem:** The `PostgrestQueryBuilder.insert()` in BOM 2.5.4 is a `suspend` function that takes a serializable value or `JsonElement`, not a raw `JsonObjectBuilder` lambda via `buildJsonObject`. The bracket operator `client.postgrest["location_updates"]` returns `PostgrestQueryBuilder`. The `.insert()` signature requires the body to be called in a coroutine context and the result type must be handled. The design's code compiles only if `buildJsonObject` produces the correct `JsonObject` type — that part is fine — but the call must be:

```kotlin
client.postgrest.from("location_updates").insert(
    buildJsonObject { ... }
)
```

In BOM 2.5.4 the bracket operator `["tableName"]` was deprecated in favour of `.from("tableName")`. While `["tableName"]` may still compile, the design should use the current API and call `.from()` to avoid deprecation warnings that may become errors in future BOM versions.

**Fix:** Replace `client.postgrest["location_updates"].insert(...)` with `client.postgrest.from("location_updates").insert(...)` in both `pushLocationToSupabase()` and any Supabase query in `ContactMapViewActivity`.

---

### 4. [HIGH] `dispatchSOS()` calls `lifecycleScope.launch` inside jobs that themselves run on `Dispatchers.IO`, but `jobCall` is launched on `Dispatchers.Main` — this blocks the calling coroutine for the full duration of the call sequence (up to N×30 seconds)

**Where:** Feature 1, `dispatchSOS()` parallel jobs section; Feature 4, `autoCallContacts()`.

**Problem:** The design launches `jobCall = lifecycleScope.launch(Dispatchers.Main) { contacts.forEachIndexed { ... delay(30_000L) ... } }`. `delay()` is non-blocking, so this is technically correct. However, the outer `dispatchSOS()` launches this job without awaiting it, which is fine. **But** `autoCallContacts()` itself is `private fun`, not `suspend fun`, and it internally launches `callJob = lifecycleScope.launch(Dispatchers.Main)`. The design calls `autoCallContacts(contacts)` from inside `jobCall = lifecycleScope.launch(Dispatchers.Main)`. This means `jobCall` is a coroutine that launches another coroutine (`callJob`). The outer `dispatchSOS()` already fires all five jobs without await. This nesting is unnecessary and introduces a dangling parent-child coroutine relationship that may not cancel `callJob` correctly when `cancelCountdown()` is called — `cancelCountdown()` only calls `callJob?.cancel()`, but the parent `jobCall` launched in `dispatchSOS()` is a separate `Job` that holds a reference to `callJob`. If `dispatchSOS()` directly calls `autoCallContacts()` (not inside a launcher), it can only be called from a coroutine (since `autoCallContacts` itself calls `lifecycleScope.launch`). This inconsistency means `autoCallContacts()` must be callable from both coroutine and non-coroutine contexts.

**Fix:** Simplify: remove `jobCall` from `dispatchSOS()`. Call `autoCallContacts(contacts)` directly from the `lifecycleScope.launch(Dispatchers.Main)` outer shell of `dispatchSOS()` — since `autoCallContacts()` internally launches `callJob` on `Dispatchers.Main`, it is safe to call it from there. `callJob` is the only reference that needs to be cancelled, which `cancelCountdown()` already does. Remove the redundant outer `jobCall` reference.

---

### 5. [HIGH] `SupabaseSettings.kt` does not call `SosSupabaseHelper.reset()` — the design's requirement is unfulfillable as the file currently exists

**Where:** Edge cases section — "Supabase credentials updated at runtime: `SosSupabaseHelper.reset()` invalidated…. Call `reset()` from `SupabaseSettings` after `SupabaseConfig.saveCredentials()`."

**Problem:** `SupabaseSettings.kt` exists and already has its `btn_save_credentials` click handler wired. The design states the implementer must add `SosSupabaseHelper.reset()` to that handler. However, the design's "Files to Modify" table does **not** list `SupabaseSettings.kt` as a file to modify. This omission means the implementer has no explicit instruction to open that file, and the requirement will silently go unimplemented.

**Fix:** Add `SupabaseSettings.kt` to the "Files to Modify" table with the change: "Call `SosSupabaseHelper.reset()` inside `btn_save_credentials` click listener after `SupabaseConfig.saveCredentials()`."

---

### 6. [HIGH] `AlertDetailActivity` layout uses a non-interactive `MapView` snippet but `MapLibre.getInstance(this)` must be called before `MapView` is created — this step is absent from the `AlertDetailActivity` design

**Where:** Feature 3, `AlertDetailActivity` design — "Layout: `NestedScrollView` containing…a 200dp non-interactive `MapView` snippet."

**Problem:** The design specifies a static `MapView` in `AlertDetailActivity` but does not include the mandatory `MapLibre.getInstance(this)` call before the `MapView` is initialised. Without this call the map will throw a `MapLibre not initialized` exception at runtime. The existing `MapPinActivity` and `ContactMapViewActivity` both correctly call this before `MapView` creation, but the design omits the instruction for `AlertDetailActivity`.

**Fix:** Add to the `AlertDetailActivity` startup sequence: "In `onCreate()`, before inflating or accessing the `MapView`, call `MapLibre.getInstance(this)`."

---

### 7. [HIGH] `activity_home.xml` already has no `<include layout_calling_overlay>` — the design's stated change is based on a false premise

**Where:** "Files to Modify" table — `activity_home.xml`: "Replace any existing `<include layout_calling_overlay>` with `<ViewStub>`."

**Problem:** Verified from actual `activity_home.xml`: there is no existing `<include>` or `<ViewStub>` tag for the calling overlay. The design's instruction says "replace existing `<include>`" but there is nothing to replace — the overlay simply does not exist yet. If the implementer literally searches for `<include layout_calling_overlay>` and doesn't find it, they may skip this step.

**Fix:** Change the instruction to: "Add a `<ViewStub>` for the calling overlay at the bottom of the root `ConstraintLayout` in `activity_home.xml`." Remove the word "replace."

---

### 8. [MEDIUM] `SosEmailSender.sendSosEmails()` calls `callback.onFailure()` when `recipientEmails` is null/empty — the design's `sendEmailsSuspend()` bridge calls `cont.resume(Unit)` on failure, which means a no-recipient scenario silently succeeds

**Where:** `sendEmailsSuspend()` code block — `onFailure` branch calls `cont.resume(Unit)`.

**Problem:** This is intentional per the design's stated intent ("non-fatal: resume normally"). However, there is an observable consequence: if every contact has an email address but `SosEmailSender` is not configured (empty sender credentials), the function returns normally without logging any warning at the `dispatchSOS()` level. The design's error table says failure is "logged" (`Log.w("SOS_EMAIL", error)`), but the only log call is inside `onFailure`, which receives the error string. The design does include `Log.w("SOS_EMAIL", error)` before `cont.resume(Unit)`. This is consistent — no problem with the logic itself.

The actual issue is: the design's error table entry for `sendEmailsSuspend()` says "SMTP error, not configured → caller receives `cont.resume(Unit)`" but the `historyDb.logAlert()` call in step 3 happens *before* email dispatch, so even if email entirely fails the alert is logged as dispatched. The user could receive a toast "SOS sent" even if email/SMS fail entirely. This is consistent with the design's non-fatal philosophy, but there is no "partial failure" status written to the alert log. The single `logAlert()` call hard-codes status context before outcomes are known.

**Fix (concrete):** The design should explicitly state that `historyDb.logAlert()` is called with `status = "Dispatched"` (not "Sent") at pre-flight time, and any job-level failures are logged only via Logcat (not reflected in the DB record). This clarifies the intentional gap. Alternatively, add a second `historyDb.updateStatus()` call after jobs complete — but the design deliberately avoids awaiting all jobs, so a post-hoc status update would require a separate join coroutine. Document the chosen approach explicitly.

---

### 9. [MEDIUM] `ContactMapViewActivity.onStart()` restarts polling "only if `mapLibreMap != null`" — but the first `onStart()` fires before `getMapAsync` completes, so `mapLibreMap` is null and polling is never started initially

**Where:** Feature 2, `ContactMapViewActivity` lifecycle policy — "`onStart()`: restart polling only if `mapLibreMap != null`."

**Problem:** The initial launch sequence is: `onCreate` → `onStart` → `onResume` → `getMapAsync` callback (fires asynchronously). When `onStart()` fires for the first time, `mapLibreMap` is always null (the async callback hasn't run yet). The design says "restart in `onStart()` — only if map is ready," which means the initial poll start relies on `fetchInitialLocation()` being called from within the `getMapAsync` callback. But `startContactViewPolling()` is described as being started inside `getMapAsync` (step 4 of startup sequence), so the initial start is fine. The risk is on foreground resume after the map is already ready: `onStop` cancels the job, `onStart` must restart it. The guard `if (mapLibreMap != null)` correctly handles this. However, the `resumePolling()` function referenced in `onStart()` is not defined anywhere in the design — only `startContactViewPolling()` is defined.

**Fix:** Replace `resumePolling()` with `startContactViewPolling(userId)` in the `onStart()` body. Store `userId` as a field in `ContactMapViewActivity` so it is available in `onStart()`:

```kotlin
private var currentUserId: String = ""

override fun onStart() {
    super.onStart()
    mapView.onStart()
    if (mapLibreMap != null && currentUserId.isNotBlank()) {
        locationPollJob?.cancel()
        locationPollJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(10_000L)
                fetchAndUpdatePin()
            }
        }
    }
}
```

---

### 10. [MEDIUM] `AlertDetailActivity` MapView for the static snippet will trigger the full MapLibre tile-loading cycle for a 200dp embed — no timeout or fallback is specified if the map fails to load

**Where:** Feature 3, `AlertDetailActivity` layout description.

**Problem:** The design specifies a 200dp `MapView` showing the alert location. If the device is offline, the map tiles won't load. The design provides no timeout, no placeholder image, and no fallback. This creates a poor UX (blank grey box) and the design is silent on it.

**Fix:** Add one of: (a) a `TextView` fallback "Map unavailable" shown when the style load fails (`mapLibreMap.addOnStyleImageMissingListener` or a style load error callback); or (b) use a simple static Google Maps URL displayed in an `ImageView` as a fallback. Also specify that map gestures should be disabled on this snippet with `map.uiSettings.setAllGesturesEnabled(false)` and that `mapView.onDestroy()` must be called in `AlertDetailActivity.onDestroy()`.

---

### 11. [MEDIUM] `generateShareCode()` produces an 8 hex-character code but the requirement says "8-character alphanumeric" — hex uses only [0-9A-F], not full alphanumeric [0-9A-Za-z]

**Where:** `AlertShareHelper.kt` design — `hash.take(4).joinToString("") { "%02X".format(it) }`.

**Problem:** FR-3.2 requires "8-character alphanumeric" passcode. The design generates 8 hex characters (uppercase A-F + digits). Hex is a subset of alphanumeric but is 16-character alphabet vs. 62-character alphanumeric, producing significantly lower entropy. While the difference may be acceptable in practice, the implementation literally does not satisfy the stated requirement.

**Fix:** Either (a) update the requirement to say "8 hex characters (16-character alphabet)" since that is what the design implements, or (b) change `generateShareCode()` to base64url-encode the first 6 bytes (producing 8 characters from [A-Za-z0-9+/] alphabet) to meet the full alphanumeric specification:

```kotlin
fun generateShareCode(alertId: Long, timestampMs: Long): String {
    val raw = "$alertId:$timestampMs"
    val hash = java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
    return android.util.Base64.encodeToString(hash.take(6).toByteArray(), android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)
        .take(8)
}
```

---

### 12. [MEDIUM] `home.kt` field `videoRecorder` is already checked with `if (videoRecorder != null) return` in `startContinuousVideoRecording()`, but the design says `sosAlertId` is now generated in `setupDeadMansSwitch()` before `dispatchSOS()` — this moves ID generation outside of `dispatchSOS()`, but `dispatchSOS()` still calls `historyDb.logAlert()` which needs to match `currentSosAlertId`

**Where:** Feature 1, "Video upload chain" section — `sosAlertId` generated in `setupDeadMansSwitch()`, stored as `currentSosAlertId`.

**Problem:** The existing code in `home.kt` already generates `sosAlertId = "SOS_${System.currentTimeMillis()}"` inside `startContinuousVideoRecording()`, which is called from `setupDeadMansSwitch()` on `ACTION_DOWN`. The design says to move generation to `setupDeadMansSwitch()` directly and store it as `private var currentSosAlertId: String = ""`. This is coherent in isolation, but the design does not specify what happens if the user presses and releases the button *without* the countdown completing (i.e., they press-hold and manually cancel). In that case `currentSosAlertId` is set on `ACTION_DOWN`, then `cancelCountdown()` is called. The next hold will overwrite `currentSosAlertId` with a new value. The old alert ID is orphaned in `VideoDb` via `saveAndUploadSegment()` if any segments completed before cancellation. This is a data consistency issue.

**Fix:** Add an explicit instruction: "If `cancelCountdown()` is called before `dispatchSOS()` fires, call `currentSosAlertId = ""` in `cancelCountdown()` to signal that no alert row will be created. `saveAndUploadSegment()` must check `if (currentSosAlertId.isBlank()) return@launch` to avoid uploading segments with no matching history row."

---

### 13. [MEDIUM] `layout_calling_overlay.xml` uses `app:cardCornerRadius="20dp"` on a `LinearLayout`, which is not a `CardView` attribute — this XML will not compile

**Where:** `layout_calling_overlay.xml` design — the inner `LinearLayout` uses `app:cardCornerRadius="20dp"`.

**Problem:** `app:cardCornerRadius` is a `CardView`-only attribute. Using it on a plain `LinearLayout` causes a compile error. The design intends rounded corners for the overlay card but uses the wrong element type. The background is set to `@drawable/bg_card_white` (a drawable that may itself have rounded corners), so `app:cardCornerRadius` is both wrong and redundant.

**Fix:** Remove `app:cardCornerRadius="20dp"` from the `LinearLayout`. If the `@drawable/bg_card_white` drawable already defines rounded corners, no change is needed. If the rounding must be in the XML, wrap the `LinearLayout` in a `CardView` and move `app:cardCornerRadius` to the `CardView`. Also note the `xmlns:app` declaration is missing from the `FrameLayout` root element in the design's XML — add it: `xmlns:app="http://schemas.android.com/apk/res-auto"`.

---

### 14. [MEDIUM] `AlertHistoryDatabaseHelper` uses `getWritableDatabase().use { }` / `getReadableDatabase().use { }` pattern — but `use` closes the database after each call, making the proposed `context` field and the new `getAlertWithVideos()` method create a separate `VideoDatabaseHelper` instance that is closed inline — this is correct but the pattern is inconsistent with `logAlert()` which also closes `writableDatabase` via `use`

**Where:** `AlertHistoryDatabaseHelper.getAlertWithVideos()` design.

**Problem:** The existing `logAlert()` and `getAllHistory()` use `.use { }` on the raw `SQLiteDatabase` object, which closes the underlying connection after each call. This is a known pattern that forces a new connection per call but is safe for SQLite on Android. `getAlertWithVideos()` correctly creates a new `VideoDatabaseHelper(context)` and calls `.close()` explicitly. No compile error. However, the design's `getAlertWithVideos()` uses `cursor.use { ... }` for the query but the outer `readableDatabase` is not wrapped in `.use { }`, meaning the database connection is not explicitly closed. This is a minor resource leak.

**Fix:** Wrap the outer `readableDatabase` access in `getAlertWithVideos()` consistently:

```kotlin
val item = readableDatabase.use { db ->
    db.query(TABLE_HISTORY, null, "$COL_ID = ?", arrayOf(alertId.toString()), null, null, null)
      .use { cursor ->
          if (!cursor.moveToFirst()) return null
          // ... build AlertHistoryItem
      }
}
```

---

### 15. [NIT] `AssumptionA3` in requirements says contacts are in insertion order, but `ContactDatabaseHelper.getAllContacts()` queries with `ORDER BY name ASC` — the design correctly documents `name ASC` but the requirement assumption is wrong; no code fix needed but the requirement document has a wrong assumption

**Where:** Requirements, `Assumption A3` — "Emergency contacts are returned in insertion order." Design, Feature 1 — "confirmed in `ContactDatabaseHelper`… `name ASC` order."

**Problem:** `Assumption A3` in the requirements says insertion order; the actual code uses `name ASC`. The design correctly identifies and overrides this. The coder may incorrectly implement contact ordering if they follow the requirements assumption rather than the design. No code change needed, but the discrepancy should be noted.

**Fix:** The design should add a sentence explicitly calling out the conflict: "Note: Requirement Assumption A3 is incorrect — contacts are NOT in insertion order; they are alphabetical by `name ASC` per `ContactDatabaseHelper.getAllContacts()`. Assumption A3 is superseded by this verified behaviour."

---

### 16. [NIT] `SosEmailSender.sendSosEmails()` already takes `recipientEmails: List<String>?` — the design's `sendEmailsSuspend()` passes `.map { it.getEmail() }` on a filtered list, which is fine, but using `contacts.filter { it.getEmail().isNotBlank() }` on a list where email may be null is incorrect if `getEmail()` returns null for old contacts

**Where:** `sendEmailsSuspend()` code block — `contacts.filter { it.getEmail().isNotBlank() }`.

**Problem:** `contact.getEmail()` in `contact.kt` returns `String` (not `String?`). The email defaults to `""` in `ContactDatabaseHelper.insertContact()`. So `isNotBlank()` is safe. However, the older 7-parameter `insertContact()` overload passes `""` for email, and `contact` always returns `String`. This is consistent. The filter is correct — no code change needed, but the design could add a comment explaining why null-check is unnecessary.

**Fix:** NIT — add comment `// email is always String (never null): ContactDatabaseHelper defaults to ""` above the filter expression.

---

## Verified Assumptions

The following claims in the design were verified against actual source files:

| Design claim | Verified result |
|---|---|
| `lifecycleScope` available via `lifecycle-runtime-ktx:2.7.0` | ✅ `build.gradle.kts` contains `androidx.lifecycle:lifecycle-runtime-ktx:2.7.0` |
| `kotlinx-coroutines-android:1.8.0` already present | ✅ Present in `build.gradle.kts` |
| Supabase BOM 2.5.4 with `postgrest-kt`, `storage-kt`, `realtime-kt`, `gotrue-kt` all present | ✅ All four listed in `build.gradle.kts` |
| `MapLibre 11.8.2` already a dependency | ✅ `org.maplibre.gl:android-sdk:11.8.2` present |
| `play-services-location:21.3.0` present | ✅ Confirmed in `build.gradle.kts` |
| `com.sun.mail:android-mail:1.6.7` present | ✅ Present in `build.gradle.kts` |
| `CALL_PHONE` permission declared in manifest | ✅ `AndroidManifest.xml` contains `uses-permission android:name="android.permission.CALL_PHONE"` |
| `SosEmailSender.sendSosEmails()` has 8 parameters: `ctx`, `recipientEmails`, `senderName`, `locationText`, `mapsLink`, `timestamp`, `triggerReason`, `callback` | ✅ Confirmed in `SosEmailSender.kt` |
| `SosEmailSender.EmailCallback` has `onSuccess(sentCount: Int)` and `onFailure(error: String)` | ✅ Confirmed |
| `ContactDatabaseHelper.getAllContacts()` returns contacts ordered by `name ASC` | ✅ Confirmed: `ORDER BY name ASC` in `getAllContacts()` |
| `ContactDatabaseHelper.getAllPhoneNumbers()` exists (old method to be removed) | ✅ Confirmed in `ContactDatabaseHelper.kt` |
| `AlertHistoryItem` has 9 positional constructor parameters | ✅ Confirmed: 9 parameters in `AlertHistoryItem.kt` |
| `AlertHistoryDatabaseHelper` does NOT store `context` as a field | ✅ Confirmed: constructor only passes `context` to `super()`, no field stored |
| `AlertHistoryDatabaseHelper.COL_ID = "_id"` column exists | ✅ Confirmed in companion object |
| `getAllHistory()` does not currently pass `id` to `AlertHistoryItem` constructor | ✅ Confirmed: 9-arg construction in `getAllHistory()` with no `id` |
| `VideoDatabaseHelper.addVideo()` takes `alertId: Int?` (not String) | ✅ Confirmed: `alertId: Int? = null` |
| `VideoDatabaseHelper.linkVideoToAlert(videoId: Long, alertId: String)` exists | ✅ Confirmed; stores as `"alert:$alertId"` in `notes` field |
| `VideoDatabaseHelper.getVideosByAlert(alertId: String)` exists using `notes LIKE "%alert:$alertId%"` | ✅ Confirmed |
| `MapPinActivity` does NOT have `EXTRA_CONTACT_ID` companion constant | ✅ Confirmed: absent from `MapPinActivity.kt` |
| `MapPinActivity` already implements all 7 MapLibre lifecycle callbacks | ✅ Confirmed |
| `item_history_event.xml` has `tv_history_date` with `layout_weight="1"` and `tv_history_time` with `wrap_content` | ✅ Confirmed |
| `item_history_event.xml` does NOT have a share button | ✅ Confirmed: share button absent |
| `activity_home.xml` does NOT have a `<ViewStub>` or `<include>` for calling overlay | ✅ Confirmed: no overlay element present |
| `AlertHistoryAdapter` does NOT have `onShareClick` or `onCardClick` callbacks | ✅ Confirmed: single-constructor, no callbacks |
| `SessionManager` has `getUserPhone()` but NOT `getUserId()` | ✅ Confirmed: `getUserPhone()` exists; `getUserId()` absent |
| `SupabaseManager.getUserId()` returns `null` (stub) | ✅ Confirmed in `SupabaseManager.kt` |
| `SupabaseConfig.isEnabled(context)` exists | ✅ Confirmed |
| `SupabaseSettings.kt` exists but does NOT call any `SosSupabaseHelper.reset()` | ✅ Confirmed |
| `home.kt` `triggerSOS()` uses raw `Thread` | ✅ Confirmed |
| `home.kt` `startContinuousVideoRecording()` uses `if (videoRecorder != null) return` guard | ✅ Confirmed |
| Ktor Android engine class is `io.ktor.client.engine.android.Android` | ✅ Verified from `ktor-client-android-jvm-2.3.11.jar` class listing |
| `contact.kt` has `getNumber()`, `getName()`, `getEmail()`, `getImageResource()` methods | ✅ Confirmed |

---

## Unverified / Wrong Assumptions

| Design claim | Actual finding |
|---|---|
| Supabase SDK import package: `io.github.jan_tennert.supabase` | **WRONG.** Actual package path is `io.github.jan.supabase` (no `tennert`, no underscore). Verified from compiled `supabase-kt-debug.aar` class paths. |
| `httpEngine = Android.create()` is a valid `SupabaseClientBuilder` property | **WRONG.** No `httpEngine` property exists on `SupabaseClientBuilder` in BOM 2.5.4. Ktor engine is auto-detected from classpath. |
| `SupabaseSettings.kt` is in "Files to Modify" | **WRONG / OMISSION.** `SupabaseSettings.kt` exists and needs modification (`SosSupabaseHelper.reset()` call) but is not listed in the "Files to Modify" table. |
| `activity_home.xml` has an existing `<include layout_calling_overlay>` to be replaced | **WRONG.** No such include exists. The overlay element must be added from scratch. |
| `resumePolling()` function is defined | **UNVERIFIED.** The function is referenced in the `ContactMapViewActivity.onStart()` snippet but never defined in the design. This would produce a compile error. |
| `app:cardCornerRadius` on `LinearLayout` is valid XML | **WRONG.** `cardCornerRadius` is a `CardView`-only attribute. Using it on `LinearLayout` will produce a build error. |

---

## Verdict

**Total HIGH findings: 7**  
**Total MEDIUM findings: 6**  
**Total NIT findings: 3**

HIGH + MEDIUM count: **13** — greater than zero.
