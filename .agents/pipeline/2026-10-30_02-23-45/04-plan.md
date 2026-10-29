# PulseCheck SOS Expansion — Implementation Plan

**Based on:** `02-design.md` (Revision 2), approved for coding with outstanding review findings.  
**Review findings incorporated below:** 7 HIGH + 6 MEDIUM + 4 NIT = 17 total (see §0).  
**Verification command (used throughout):** `./gradlew assembleDebug` from `/Users/mark/Pulse_Check`

---

## §0 — Design-Review Fixes (ALL 17 findings — MUST implement before any feature work)

These fix items correspond exactly to the 17 named tasks in the planning prompt. They address real compile errors and data-integrity bugs confirmed in `03-design-review.md`. Implement every one of them. Do not proceed to §1 until `./gradlew assembleDebug` is clean.

---

- [ ] **F1. [HIGH] Replace all `io.github.jan_tennert.supabase` import paths with `io.github.jan.supabase`**

  The design's `SosSupabaseHelper.kt` code block uses `io.github.jan_tennert.supabase.*` (with underscore + `tennert`). The compiled BOM 2.5.4 AAR's actual Kotlin package is `io.github.jan.supabase` — no underscore, no `tennert` segment. Every `jan_tennert` import will fail with `Unresolved reference` at compile time.

  Apply to every new file written in this plan that touches Supabase imports:

  ```
  WRONG:   import io.github.jan_tennert.supabase.createSupabaseClient
  CORRECT: import io.github.jan.supabase.createSupabaseClient

  WRONG:   import io.github.jan_tennert.supabase.postgrest.Postgrest
  CORRECT: import io.github.jan.supabase.postgrest.Postgrest

  WRONG:   private var client: io.github.jan_tennert.supabase.SupabaseClient?
  CORRECT: private var client: io.github.jan.supabase.SupabaseClient?
  ```

  All affected new files: `SosSupabaseHelper.kt`, `ContactMapViewActivity.kt`, any future file using the SDK.

  Files: `SosSupabaseHelper.kt` (new, see §1), `ContactMapViewActivity.kt` (new, see §2)  
  Verify: `./gradlew assembleDebug` — no `Unresolved reference: jan_tennert` errors.

---

- [ ] **F2. [HIGH] Remove `httpEngine = Android.create()` from `SupabaseClientBuilder` in `SosSupabaseHelper.kt`**

  `SupabaseClientBuilder` in BOM 2.5.4 has no `httpEngine` direct property. The design's `createSupabaseClient { httpEngine = Android.create() }` produces a compile error `Unresolved reference: httpEngine`. The Ktor Android engine (`io.ktor:ktor-client-android:2.3.11`) is already in `build.gradle.kts` and is auto-detected from the classpath — no explicit configuration is needed.

  The correct `SosSupabaseHelper.getClient()` builder body:
  ```kotlin
  createSupabaseClient(
      supabaseUrl = SupabaseConfig.getUrl(context),
      supabaseKey = SupabaseConfig.getAnonKey(context)
  ) {
      install(Postgrest)
      install(Storage)
      install(Realtime)
      // No httpEngine line — auto-detected from ktor-client-android on classpath
  }
  ```

  Files: `SosSupabaseHelper.kt` (new)  
  Verify: `./gradlew assembleDebug` — no `Unresolved reference: httpEngine` error.

---

- [ ] **F3. [HIGH] Replace all `client.postgrest["tableName"]` bracket-operator calls with `client.postgrest.from("tableName")`**

  In BOM 2.5.4 the bracket operator `["tableName"]` is deprecated in favour of `.from("tableName")`. Use the non-deprecated API everywhere in this implementation.

  Affected call sites:
  - `SosSupabaseHelper.kt` / `pushLocationToSupabase()`:  
    `client.postgrest["location_updates"].insert(...)` → `client.postgrest.from("location_updates").insert(...)`
  - `ContactMapViewActivity.kt` / `fetchInitialLocation()` and `fetchAndUpdatePin()`:  
    any bracket access → `.from("location_updates").select(...)`

  Files: `SosSupabaseHelper.kt`, `ContactMapViewActivity.kt`  
  Verify: `./gradlew assembleDebug` — no deprecation errors on postgrest access.

---

- [ ] **F4. [HIGH] Remove the `jobCall` wrapper; call `autoCallContacts(contacts)` directly**

  The design nests `autoCallContacts(contacts)` inside `jobCall = lifecycleScope.launch(Dispatchers.Main)`. This creates a dangling parent-child coroutine relationship that can prevent `callJob` (created inside `autoCallContacts`) from being cancelled correctly by `cancelCountdown()`.

  Fix: in `dispatchSOS()`, call `autoCallContacts(contacts)` directly from the outer `lifecycleScope.launch(Dispatchers.Main)` shell — not inside a second `launch`. Since `autoCallContacts()` itself does `callJob = lifecycleScope.launch(Dispatchers.Main)`, calling it directly from a coroutine is safe. Remove the `jobCall` field entirely.

  ```kotlin
  // REMOVE:
  // val jobCall = lifecycleScope.launch(Dispatchers.Main) { autoCallContacts(contacts) }

  // REPLACE with direct call inside the outer lifecycleScope.launch(Dispatchers.Main):
  autoCallContacts(contacts)
  ```

  `cancelCountdown()` only needs to cancel `callJob` (the job inside `autoCallContacts`), which it already does.

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — `jobCall` field is absent; `autoCallContacts` is called directly.

---

- [ ] **F5. [HIGH] Add `SosSupabaseHelper.reset()` to `SupabaseSettings.kt` — this file MUST be modified**

  The design requires that when credentials are saved, the cached `SosSupabaseHelper` client is invalidated. `SupabaseSettings.kt` exists and has a `btn_save_credentials` click listener, but it does not call `SosSupabaseHelper.reset()`. This file is **not** in the design's "Files to Modify" table — that is the omission being fixed here.

  In `SupabaseSettings.kt`, inside the `btn_save_credentials` click listener, after `SupabaseConfig.saveCredentials(...)`:
  ```kotlin
  SupabaseConfig.saveCredentials(this, url.text.toString().trim(), key.text.toString().trim())
  SosSupabaseHelper.reset()   // ← ADD THIS LINE
  status.text = "Saved"
  Toast.makeText(this, "Supabase settings saved", Toast.LENGTH_SHORT).show()
  ```

  Files: `SupabaseSettings.kt`  
  Verify: `./gradlew assembleDebug` — `SupabaseSettings.kt` compiles; `SosSupabaseHelper` must be in scope (import if in different package; both are in `com.example.pulsecheck` so no import needed).

---

- [ ] **F6. [HIGH] Add `MapLibre.getInstance(this)` at the start of `AlertDetailActivity.onCreate()` before any `MapView` access**

  Without this call, the MapView in `AlertDetailActivity` throws a `MapLibre not initialized` runtime exception. `MapPinActivity` and `ContactMapViewActivity` both call it correctly — follow that pattern.

  In `AlertDetailActivity.onCreate()`:
  ```kotlin
  override fun onCreate(savedInstanceState: Bundle?) {
      super.onCreate(savedInstanceState)
      MapLibre.getInstance(this)   // ← MUST be first, before setContentView or MapView access
      setContentView(R.layout.activity_alert_detail)
      ...
  }
  ```

  Files: `AlertDetailActivity.kt` (new)  
  Verify: `./gradlew assembleDebug` — activity compiles; no `MapLibre not initialized` in the lint/build output.

---

- [ ] **F7. [HIGH] In `activity_home.xml`, ADD a `<ViewStub>` for the calling overlay — do NOT search for an existing `<include>` (there is none)**

  Verified: `activity_home.xml` currently has no `<ViewStub>` or `<include>` for a calling overlay. The design says "replace existing `<include>`" — that instruction is wrong. Add the `<ViewStub>` as a new element at the bottom of the root `ConstraintLayout`, after all existing views:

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

  This stub is inflated lazily on first call to `showCallingOverlay()` in `home.kt`.

  Files: `activity_home.xml`  
  Verify: `./gradlew assembleDebug` — layout inflates without error; `R.id.calling_overlay_stub` is resolvable in `home.kt`.

---

- [ ] **F8. [MEDIUM] Log alert with `status = "Dispatched"`; add `currentSosAlertId = ""` in `cancelCountdown()`; add blank-ID guard in `saveAndUploadSegment()`**

  Three related fixes for alert-ID lifecycle consistency:

  1. In `dispatchSOS()`, call `historyDb.logAlert(..., status = "Dispatched", ...)`. The status is set at pre-flight time and is never updated post-hoc (intentional v1 design decision — see §NIT-17 note).
  2. In `cancelCountdown()`, add `currentSosAlertId = ""` to signal that no alert row will be created for this press-hold cycle.
  3. In `saveAndUploadSegment()`, add the guard `if (currentSosAlertId.isBlank()) return@launch` as the first line inside the `lifecycleScope.launch(Dispatchers.IO)` block. This prevents orphaned video segment uploads when the user presses-and-releases without completing the countdown.

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — compiles cleanly; cancel path sets `currentSosAlertId = ""`; segment upload early-exits when ID is blank.

---

- [ ] **F9. [MEDIUM] In `ContactMapViewActivity.onStart()`, replace `resumePolling()` with an inline coroutine that restarts location polling; store `currentUserId` as a field**

  The design references `resumePolling()` in `onStart()` but this function is never defined anywhere — it would be an `Unresolved reference` compile error. Fix by replacing the call with an inline coroutine that recreates `locationPollJob`, guarded by `mapLibreMap != null && currentUserId.isNotBlank()`.

  Add the field:
  ```kotlin
  private var currentUserId: String = ""
  ```

  Assign it in `onCreate()` immediately after reading the intent extra.

  Implement `onStart()`:
  ```kotlin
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

  Files: `ContactMapViewActivity.kt` (new)  
  Verify: `./gradlew assembleDebug` — no `Unresolved reference: resumePolling` error.

---

- [ ] **F10. [MEDIUM] In `AlertDetailActivity`: add style-load-error fallback TextView; disable all map gestures; call `mapView.onDestroy()` in `onDestroy()`**

  Three fixes for the non-interactive 200dp MapView embed in `AlertDetailActivity`:

  1. **Offline fallback:** register a style-load-error callback on the map. On error, hide the `MapView` and show a `TextView` with text `"Map unavailable"` (use `android:id="@+id/tv_map_unavailable"`, initially `View.GONE`):
     ```kotlin
     mapLibreMap.setStyle(MAP_STYLE) { style ->
         // style loaded — map is ready
     }
     // Register error fallback:
     mapView.addOnDidFailLoadingMapListener {
         mapView.visibility = View.GONE
         findViewById<View>(R.id.tv_map_unavailable).visibility = View.VISIBLE
     }
     ```
  2. **Gestures disabled:** after map is ready, call:
     ```kotlin
     mapLibreMap.uiSettings.setAllGesturesEnabled(false)
     ```
  3. **Lifecycle:** override `onDestroy()` to call `mapView.onDestroy()` (and `super.onDestroy()`). Without this, MapLibre leaks GL resources.

  Files: `AlertDetailActivity.kt` (new), `activity_alert_detail.xml` (new)  
  Verify: `./gradlew assembleDebug` — compiles without error; `uiSettings` and `addOnDidFailLoadingMapListener` are valid MapLibre 11.8.2 API calls.

---

- [ ] **F11. [MEDIUM] In `layout_calling_overlay.xml`: remove `app:cardCornerRadius="20dp"` from the inner `LinearLayout`; add `xmlns:app` to the root `FrameLayout`**

  Two fixes in the overlay layout:

  1. `app:cardCornerRadius` is a `CardView`-only attribute — using it on a plain `LinearLayout` causes a build error. Remove it. The background drawable `@drawable/bg_card_white` already handles rounded corners via its own shape definition.
  2. The root `<FrameLayout>` is missing `xmlns:app="http://schemas.android.com/apk/res-auto"`. Without it the `app:` namespace is undefined and the file won't compile.

  Corrected root element:
  ```xml
  <FrameLayout
      xmlns:android="http://schemas.android.com/apk/res/android"
      xmlns:app="http://schemas.android.com/apk/res-auto"
      android:layout_width="match_parent"
      android:layout_height="match_parent"
      android:background="#CC000000">
  ```

  The inner `LinearLayout` must have **no** `app:cardCornerRadius` attribute.

  Files: `layout_calling_overlay.xml` (new)  
  Verify: `./gradlew assembleDebug` — no `CardView attribute on non-CardView` lint error; layout inflates cleanly.

---

- [ ] **F12. [MEDIUM] Wrap `readableDatabase` access in `AlertHistoryDatabaseHelper.getAlertWithVideos()` with `.use { db -> ... }`**

  The design's `getAlertWithVideos()` opens `readableDatabase` but does not wrap it in `.use { }`, leaving the database connection open (minor resource leak). The existing methods `getAllHistory()`, `clearHistory()`, and `getTotalAlertCount()` all use `.use { }` — be consistent.

  Correct pattern:
  ```kotlin
  fun getAlertWithVideos(alertId: Long): AlertWithVideos? {
      val item = readableDatabase.use { db ->
          db.query(TABLE_HISTORY, null, "$COL_ID = ?", arrayOf(alertId.toString()),
                   null, null, null)
            .use { cursor ->
                if (!cursor.moveToFirst()) return null
                // ... build AlertHistoryItem with all 10 fields
            }
      }
      // item is AlertHistoryItem?
      val videoDb = VideoDatabaseHelper(context)
      val videos = videoDb.getVideosByAlert(alertId.toString())
      videoDb.close()
      return AlertWithVideos(item ?: return null, videos)
  }
  ```

  Note: `context` is the stored field added in §1-D below.

  Files: `AlertHistoryDatabaseHelper.kt`  
  Verify: `./gradlew assembleDebug` — consistent `.use {}` pattern matches `getAllHistory()`.

---

- [ ] **F13. [NIT] Contact ordering: `name ASC`, not insertion order — supersedes Requirement Assumption A3**

  Requirement Assumption A3 states "Emergency contacts are returned in insertion order." This is wrong. `ContactDatabaseHelper.getAllContacts()` uses `ORDER BY name ASC` (confirmed in source). The design correctly documents `name ASC` order.

  **Plan note (no code change needed):** All plan items that reference "first contact" or "second contact" for auto-call (FR-4.1, FR-4.2) refer to index 0 and index 1 of the `name ASC`-ordered list, not insertion order. Assumption A3 is superseded by the verified `name ASC` behaviour. The coder must not rely on A3.

  Files: none (documentation note only)  
  Verify: confirm `ContactDatabaseHelper.getAllContacts()` uses `ORDER BY name ASC` — no code change.

---

- [ ] **F14. [NIT] Add comment above email filter in `sendEmailsSuspend()` explaining why null-check is unnecessary**

  `contact.getEmail()` always returns `String` (never `null`) because `ContactDatabaseHelper` defaults email to `""`. The `isNotBlank()` filter is correct and safe. Add a comment to prevent future confusion:

  ```kotlin
  // email is always String (never null): ContactDatabaseHelper defaults to ""
  recipientEmails = contacts.filter { it.getEmail().isNotBlank() }.map { it.getEmail() },
  ```

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — comment in place, no logic change.

---

- [ ] **F15. [NIT] In `AlertDetailActivity`, document that the `code` query parameter is not validated in v1 — intentional**

  The deep link format `pulsecheck://alert/<id>?code=<passcode>` carries a `code` parameter. `AlertDetailActivity` opens the alert detail regardless of whether `code` is present or valid. This is intentional for v1 (the code is for the sharer's record, not enforced by the receiver). Add a comment at the relevant parse point:

  ```kotlin
  // v1: the 'code' query parameter is not validated — intentional, not an oversight.
  // Future: validate code against a stored hash before showing alert detail.
  val alertId = intent.getLongExtra(EXTRA_ALERT_ID, -1L)
  ```

  Files: `AlertDetailActivity.kt` (new)  
  Verify: `./gradlew assembleDebug` — comment in place.

---

- [ ] **F16. [MEDIUM] Update `generateShareCode()` to use Base64URL encoding so the 8-character code is truly alphanumeric**

  The design's current implementation produces 8 hex characters (`[0-9A-F]` — 16-symbol alphabet). FR-3.2 requires "8-character alphanumeric" (`[0-9A-Za-z]` — 62-symbol alphabet). Use Base64URL encoding of the first 6 SHA-256 bytes to produce a true alphanumeric 8-character code:

  ```kotlin
  fun generateShareCode(alertId: Long, timestampMs: Long): String {
      val raw = "$alertId:$timestampMs"
      val hash = java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
      return android.util.Base64.encodeToString(
          hash.copyOfRange(0, 6),
          android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP
      ).take(8)
  }
  ```

  `android.util.Base64` is built-in (no new dependency). `URL_SAFE` replaces `+`/`/` with `-`/`_`; `take(8)` trims to exactly 8 characters. No existing code calls this function yet (it is new), so there are no call-site changes.

  Files: `AlertShareHelper.kt` (new)  
  Verify: `./gradlew assembleDebug` — `generateShareCode(1L, 1000L)` compiles and produces exactly 8 characters.

---

- [ ] **F17. [MEDIUM→NIT] Verify `logAlert()` status string is `"Dispatched"` and document that no post-hoc status update is done**

  In `dispatchSOS()`, `historyDb.logAlert()` must be called with `status = "Dispatched"` (not `"Sent"`, `"Partial"`, or any other string). The existing `triggerSOS()` used `"Sent"` / `"Partial"` — those strings must not be reused.

  Add a comment at the `logAlert()` call site:
  ```kotlin
  // Status is "Dispatched" — recorded at pre-flight time before outcomes are known.
  // No post-hoc status update is performed in v1 (intentional: jobs are fire-and-forget).
  val rowId = withContext(Dispatchers.IO) {
      historyDb.logAlert(reason, contacts.size, "Dispatched", locationText(lastKnownLocation))
  }
  ```

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — `logAlert` is called with the string literal `"Dispatched"`.

---

## §1 — Foundation: Data Layer and Helpers

These items have no UI dependencies. Complete and verify each before moving to §2.

---

- [ ] **1-A. Add `id: Long = 0L` as the 10th parameter of `AlertHistoryItem`; add `getId()`**

  Add `id: Long = 0L` as the **last** (10th) positional constructor parameter with default `0L`. Do not insert it before position 9 — that would shift all existing positional call sites in `getAllHistory()` and cause type-mismatch compile errors. Add the accessor:

  ```kotlin
  private val id: Long = 0L
  fun getId() = id
  ```

  Update `getAllHistory()` in `AlertHistoryDatabaseHelper` to pass `id` as a named trailing argument:
  ```kotlin
  id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID))
  ```

  No other call sites construct `AlertHistoryItem` directly — the existing call in `getAllHistory()` is the only one.

  Files: `AlertHistoryItem.kt`, `AlertHistoryDatabaseHelper.kt`  
  Verify: `./gradlew assembleDebug` — all existing `AlertHistoryItem(...)` constructions compile without type errors.

---

- [ ] **1-B. Add `private val context: Context` field to `AlertHistoryDatabaseHelper`**

  The existing constructor passes `context` to `SQLiteOpenHelper` only — it is not stored. The new `getAlertWithVideos()` method needs a `Context` to instantiate `VideoDatabaseHelper`. Add the stored field:

  ```kotlin
  class AlertHistoryDatabaseHelper(context: Context) :
      SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

      private val context: Context = context.applicationContext  // ← ADD THIS LINE
      ...
  }
  ```

  This does not change any existing method signatures.

  Files: `AlertHistoryDatabaseHelper.kt`  
  Verify: `./gradlew assembleDebug` — field is present; existing methods still compile.

---

- [ ] **1-C. Add `AlertWithVideos` data class and `getAlertWithVideos()` method to `AlertHistoryDatabaseHelper`**

  The data class lives at the top of `AlertHistoryDatabaseHelper.kt`:
  ```kotlin
  data class AlertWithVideos(val alert: AlertHistoryItem, val videos: List<VideoRecord>)
  ```

  Implement `getAlertWithVideos(alertId: Long): AlertWithVideos?` following the `.use { db -> ... }` pattern established in F12. It constructs an `AlertHistoryItem` with all 10 parameters (including `id`), then queries `VideoDatabaseHelper.getVideosByAlert(alertId.toString())`. Returns `null` if no matching history row exists; returns `AlertWithVideos(item, emptyList())` if no videos match.

  Files: `AlertHistoryDatabaseHelper.kt`  
  Verify: `./gradlew assembleDebug` — method compiles; `VideoRecord` type is in scope from `VideoDatabaseHelper.kt` in the same package.

---

- [ ] **1-D. Create `AlertShareHelper.kt` with `generateShareCode()` (Base64URL) and `buildAlertDeepLink()`**

  This is a pure-function file — no Android context required, making it unit-testable.

  ```kotlin
  package com.example.pulsecheck

  // See F16: Base64URL encoding for true alphanumeric 8-char code (FR-3.2)
  fun generateShareCode(alertId: Long, timestampMs: Long): String {
      val raw = "$alertId:$timestampMs"
      val hash = java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
      return android.util.Base64.encodeToString(
          hash.copyOfRange(0, 6),
          android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP
      ).take(8)
  }

  fun buildAlertDeepLink(alertId: Long, code: String): String =
      "pulsecheck://alert/$alertId?code=$code"
  ```

  Files: `app/src/main/kotlin/com/example/pulsecheck/AlertShareHelper.kt` (new)  
  Verify: `./gradlew assembleDebug` — file compiles; `generateShareCode` and `buildAlertDeepLink` are callable from `History.kt`.

---

- [ ] **1-E. Create `SosSupabaseHelper.kt` with correct imports (F1), no `httpEngine` (F2), `from()` API (F3)**

  New singleton object for Supabase client lifecycle. Incorporates review fixes F1, F2, and F3.

  ```kotlin
  package com.example.pulsecheck

  import android.content.Context
  import android.util.Log
  import io.github.jan.supabase.SupabaseClient          // F1: correct package
  import io.github.jan.supabase.createSupabaseClient    // F1: correct package
  import io.github.jan.supabase.postgrest.Postgrest
  import io.github.jan.supabase.storage.Storage
  import io.github.jan.supabase.realtime.Realtime

  object SosSupabaseHelper {
      private var client: SupabaseClient? = null

      fun getClient(context: Context): SupabaseClient? {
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
                  // F2: No httpEngine line — auto-detected from ktor-client-android classpath
              }.also { client = it }
          } catch (e: Exception) {
              Log.e("SosSupabase", "Failed to create Supabase client", e)
              null
          }
      }

      /** Call from SupabaseSettings after saveCredentials() to invalidate the cached client. */
      fun reset() { client = null }
  }
  ```

  Files: `app/src/main/kotlin/com/example/pulsecheck/SosSupabaseHelper.kt` (new)  
  Verify: `./gradlew assembleDebug` — no `Unresolved reference` errors; `SosSupabaseHelper.reset()` is callable from `SupabaseSettings.kt`.

---

- [ ] **1-F. Apply F5: add `SosSupabaseHelper.reset()` to `SupabaseSettings.kt`**

  In `SupabaseSettings.kt` `btn_save_credentials` click listener, after `SupabaseConfig.saveCredentials(...)`:
  ```kotlin
  SupabaseConfig.saveCredentials(this, url.text.toString().trim(), key.text.toString().trim())
  SosSupabaseHelper.reset()   // ← F5: invalidate cached client after credential change
  status.text = "Saved"
  Toast.makeText(this, "Supabase settings saved", Toast.LENGTH_SHORT).show()
  ```

  Both classes are in `com.example.pulsecheck` — no import needed.

  Files: `SupabaseSettings.kt`  
  Verify: `./gradlew assembleDebug` — `SupabaseSettings.kt` compiles with `SosSupabaseHelper.reset()` call.

---

- [ ] **1-G. Create `res/drawable/ic_share.xml` (Material Design share vector icon)**

  ```xml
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

  Replaces the legacy `@android:drawable/ic_menu_share` which has inconsistent appearance across API levels.

  Files: `app/src/main/res/drawable/ic_share.xml` (new)  
  Verify: `./gradlew assembleDebug` — `@drawable/ic_share` resolves without error.

---

## §2 — Feature 1: Simultaneous SOS Dispatcher

Depends on §1. Replaces `triggerSOS()` in `home.kt` entirely.

---

- [ ] **2-A. Add new fields to `home.kt` for SOS dispatcher state**

  Add the following fields to the `home` class (alongside existing `videoRecorder`, `countdownTimer`, etc.):

  ```kotlin
  // F4: no jobCall field — autoCallContacts() is called directly
  private var locationPushJob: kotlinx.coroutines.Job? = null
  private var callJob: kotlinx.coroutines.Job? = null
  private var overlayCountdown: android.os.CountDownTimer? = null
  private var callingOverlayView: android.view.View? = null
  private var pendingContacts: List<contact>? = null
  private var currentSosAlertId: String = ""  // F8: cleared in cancelCountdown()
  private var currentSosRowId: Long = -1L
  private const val REQ_CALL_PERM = 101       // add to companion object
  ```

  Also add the required coroutines import (if not already present):
  ```kotlin
  import androidx.lifecycle.lifecycleScope
  import kotlinx.coroutines.*
  ```

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — all fields compile; no import errors.

---

- [ ] **2-B. Add `setupDeadMansSwitch()` changes: generate `currentSosAlertId` on `ACTION_DOWN`; replace `saveSegmentToGallery()` callback with `saveAndUploadSegment()`**

  In `setupDeadMansSwitch()`, in the `ACTION_DOWN` branch, before `startContinuousVideoRecording()`:
  ```kotlin
  currentSosAlertId = "SOS_${System.currentTimeMillis()}"  // generated before countdown
  ```

  In `startContinuousVideoRecording()`, replace the `onSegmentComplete` callback body (currently calls `saveSegmentToGallery()`) with:
  ```kotlin
  override fun onSegmentComplete(file: java.io.File, segmentNumber: Int) {
      saveAndUploadSegment(file, segmentNumber, currentSosAlertId)
  }
  ```

  The `sosAlertId` local variable inside `startContinuousVideoRecording()` can be removed — `currentSosAlertId` field is the single source.

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — `saveAndUploadSegment` reference compiles after 2-C is done.

---

- [ ] **2-C. Implement `saveAndUploadSegment()` in `home.kt`**

  Replaces `saveSegmentToGallery()`. Uses `lifecycleScope.launch(Dispatchers.IO)`.

  Steps inside the coroutine:
  1. **Blank-ID guard (F8):** `if (currentSosAlertId.isBlank()) return@launch`
  2. Copy file to `Movies/PulseCheck` (existing logic from `saveSegmentToGallery()`).
  3. `videoDb.addVideo(filePath, fileName, durationMs = 5000L, fileSizeBytes, alertId = null, ...)` — `alertId = null` because `addVideo()` takes `Int?` and alert ID is a String.
  4. `videoDb.linkVideoToAlert(videoId, currentSosAlertId)` — stores `"alert:<alertId>"` in the `notes` field.
  5. Guard: `if (!SupabaseConfig.isEnabled(this)) { Log.w(TAG, "Supabase disabled"); return@launch }`.
  6. Upload to `sos-videos` bucket via `SosSupabaseHelper.getClient(this)?.storage`, wrapped in `withTimeout(60_000L)`.
  7. On upload success: generate signed URL, call `sendFollowUpSms(phones, signedUrl)`.
  8. `videoDb.updateVideoCloudStatus(videoId, signedUrl)`.
  9. All exceptions caught and logged; do not rethrow.
  10. Add comment: `// v1 trade-off: rotation cancels uploads (lifecycleScope)`

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — method compiles; `withTimeout` and storage API are in scope.

---

- [ ] **2-D. Implement `dispatchSOS(reason: String)` in `home.kt`; remove `triggerSOS()`**

  Replace `triggerSOS()` entirely. `CountDownTimer.onFinish()` must call `dispatchSOS(...)` instead.

  Structure (inside `lifecycleScope.launch(Dispatchers.Main)`):
  1. **Pre-flight:** `val contacts = dbHelper.getAllContacts()`. If empty: log to `historyDb` with status `"Dispatched"` (F17), show Toast, return.
  2. **Snapshot state:** capture `lastKnownLocation`, `session.getUserName()`, reuse `currentSosAlertId` (already set on `ACTION_DOWN`), build `message` and `mapsLink` strings.
  3. **Log alert (F17):** `val rowId = withContext(Dispatchers.IO) { historyDb.logAlert(reason, contacts.size, "Dispatched", locationText(lastKnownLocation)) }` — see F8 and F17. Add comment: `// Status is "Dispatched" — recorded at pre-flight time; no post-hoc update in v1`.
  4. `currentSosRowId = rowId`.
  5. **UI:** `tvSosStatus.text = "SOS SENT!"`; `session.setSosActive(true)`.
  6. **Launch parallel jobs (no awaitAll — fire-and-forget):**
     - `jobSms = lifecycleScope.launch(Dispatchers.IO) { contacts.forEach { sendSms(...) } }`
     - `jobEmail = lifecycleScope.launch(Dispatchers.IO) { sendEmailsSuspend(contacts, ...) }`
     - `jobLocation = lifecycleScope.launch(Dispatchers.IO) { startSosLocationUpdates(currentSosAlertId) }`
     - Call `autoCallContacts(contacts)` **directly** (F4 — no wrapper launch).
  7. Log empty-contacts path with `Log.d("SOS_SMS", "No phone numbers found in contact list")` when all contacts have blank phones.

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — `triggerSOS` is gone; `dispatchSOS` replaces it; `CountDownTimer.onFinish()` calls `dispatchSOS(...)`.

---

- [ ] **2-E. Implement `sendEmailsSuspend()`, `sendFollowUpSms()`, and `startSosLocationUpdates()` in `home.kt`**

  **`sendEmailsSuspend()`:** `suspendCancellableCoroutine<Unit>` bridge for `SosEmailSender.sendSosEmails()` with all 8 required arguments. `onFailure` calls `cont.resume(Unit)` (non-fatal). Add comment from F14 above the email filter. Runs on `Dispatchers.IO`.

  **`sendFollowUpSms(phones: List<String>, signedUrl: String)`:** best-effort, each failure is logged with `Log.e("SOS_SMS", ...)` but does not rethrow. Calls existing `sendSms()` helper.

  **`startSosLocationUpdates(sosAlertId: String)`:** sets `locationPushJob = lifecycleScope.launch(Dispatchers.IO)` with `while (isActive) { loc?.let { pushLocationToSupabase(it, sosAlertId) }; delay(10_000L) }`. Implement `pushLocationToSupabase()` using `SosSupabaseHelper.getClient(this)?.postgrest?.from("location_updates")?.insert(...)` (F3). User identifier: `session.getUserPhone().ifBlank { Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) }`.

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — all three methods compile; Supabase `.from()` API is used (F3).

---

- [ ] **2-F. Update `cancelCountdown()` to cancel new jobs and clear `currentSosAlertId` (F8)**

  In the existing `cancelCountdown()`:
  ```kotlin
  private fun cancelCountdown() {
      countdownTimer?.cancel()
      countdownTimer = null
      countdownDialog?.dismiss()
      countdownDialog = null
      isCountingDown = false
      // New additions:
      locationPushJob?.cancel()
      callJob?.cancel()
      overlayCountdown?.cancel()
      currentSosAlertId = ""   // F8: orphaned alert ID cleared on cancel
      session.setSosActive(false)
      pulseAnimation?.startIdlePulse()
      if (::tvSosStatus.isInitialized) {
          tvSosStatus.setTextColor(getColor(R.color.text_primary))
          updateSosContactCount()
      }
  }
  ```

  Also update `onDestroy()` to cancel `locationPushJob`, `callJob`, and `overlayCountdown`.

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — no dangling job references; `currentSosAlertId = ""` is present in `cancelCountdown()`.

---

## §3 — Feature 4: Auto Call Emergency Contacts

Depends on §2 (needs `home.kt` refactored). Can be developed concurrently with §4 since neither shares files with the other.

---

- [ ] **3-A. Create `layout_calling_overlay.xml` (with F11 fixes)**

  Incorporates F11 fixes: `xmlns:app` on root `FrameLayout`; no `app:cardCornerRadius` on `LinearLayout`.

  Structure:
  - Root: `FrameLayout` with `xmlns:android`, `xmlns:app`, semi-transparent black background `#CC000000`, `match_parent` × `match_parent`.
  - Child: `LinearLayout` (260dp wide, `wrap_content` tall, centered via `layout_gravity="center"`, vertical orientation, `@drawable/bg_card_white` background, 24dp padding). **No `app:cardCornerRadius` attribute.**
  - Inside the LinearLayout: `iv_call_avatar` (72×72dp, `@drawable/bg_avatar_circle` background, `@color/pulse_primary` tint), `tv_call_name` (20sp bold, `@color/pulse_text_primary`), `tv_call_status` ("Calling…", 14sp), `tv_call_countdown` (13sp, `@color/pulse_text_hint`), `btn_cancel_call` (`Button`, 48dp height, `@drawable/bg_button_primary`, white text "Cancel").
  - All IDs must match exactly: `iv_call_avatar`, `tv_call_name`, `tv_call_status`, `tv_call_countdown`, `btn_cancel_call`.

  Files: `app/src/main/res/layout/layout_calling_overlay.xml` (new)  
  Verify: `./gradlew assembleDebug` — layout compiles; all IDs resolve.

---

- [ ] **3-B. Apply F7: add `<ViewStub>` to `activity_home.xml`**

  At the bottom of the root `<ConstraintLayout>` in `activity_home.xml`, after the last existing view (the `profileSection` hidden `LinearLayout`), add:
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

  Do **not** search for or replace any existing include tag — there is none.

  Files: `activity_home.xml`  
  Verify: `./gradlew assembleDebug` — `R.id.calling_overlay_stub` resolves; `layout_calling_overlay` is valid reference.

---

- [ ] **3-C. Implement `autoCallContacts()`, `placeCall()`, `showCallingOverlay()`, `hideCallingOverlay()`, and `startCountdownInOverlay()` in `home.kt`**

  **`autoCallContacts(contacts: List<contact>)`:** runtime permission check for `CALL_PHONE`; if denied, store `pendingContacts = contacts` and request permission; if granted, assign `callJob = lifecycleScope.launch(Dispatchers.Main)` that iterates contacts with `forEachIndexed`, calling `showCallingOverlay()`, `startCountdownInOverlay(30)`, `placeCall()`, `delay(30_000L)`, `overlayCountdown?.cancel()` (timer sync), then `hideCallingOverlay()` at the end.

  **`placeCall(c: contact)`:** `Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone"))`; exceptions caught and logged.

  **`showCallingOverlay(contact, isLast)`:** inflate `R.id.calling_overlay_stub` on first call; cache result in `callingOverlayView`; guard against double-inflate; wire `btn_cancel_call` once; set `tv_call_name`, `iv_call_avatar`; call `AnimationHelper.fadeIn(overlay)`. `visibility = View.VISIBLE`.

  **`hideCallingOverlay()`:** `AnimationHelper.fadeOut(callingOverlayView ?: return)`.

  **`startCountdownInOverlay(seconds: Int)`:** `CountDownTimer` updates `tv_call_countdown` with `"Next contact in ${(ms/1000)+1}s"`. Cancel previous timer first.

  Add `onRequestPermissionsResult` override handling `REQ_CALL_PERM = 101`.

  Files: `home.kt`  
  Verify: `./gradlew assembleDebug` — all methods compile; `autoCallContacts` is callable directly from `dispatchSOS()` (F4).

---

## §4 — Feature 2: Live Location Map for Emergency Contacts

Depends on §1 (`SosSupabaseHelper` must exist). Independent of §3.

---

- [ ] **4-A. Create `activity_contact_map_view.xml`**

  Root: `FrameLayout` (`match_parent` × `match_parent`).
  Children (in order, z-stacked):
  1. `MapView` (`match_parent` × `match_parent`, `android:id="@+id/mapView"`).
  2. `FrameLayout` overlay wrapper (`match_parent` × `match_parent`, `android:id="@+id/map_overlay_frame"`).
  3. Top info `CardView` (constrained to top, 16dp margin, coral-accented): contains `tv_contact_user_id` (user ID label) and `tv_contact_sos_time` (SOS start time).
  4. Bottom info `CardView` (constrained to bottom, 16dp margin + 24dp bottom): contains `tv_last_updated` ("Last updated: …").

  Use `@color/pulse_background` for card backgrounds, `@color/pulse_primary` for accent text, `@color/white` card backgrounds for the info cards.

  Files: `app/src/main/res/layout/activity_contact_map_view.xml` (new)  
  Verify: `./gradlew assembleDebug` — layout inflates without error; all IDs resolve.

---

- [ ] **4-B. Create `ContactMapViewActivity.kt`**

  Incorporates F9 (store `currentUserId` as field; inline poll restart in `onStart()`), F1 (correct Supabase imports), F3 (`.from()` API).

  Key implementation points:
  - `companion object { const val EXTRA_USER_ID = "extra_user_id" }`
  - `MapLibre.getInstance(this)` before `setContentView` (following `MapPinActivity` pattern).
  - `currentUserId: String = ""` field (F9).
  - All 7 MapLibre lifecycle callbacks delegated to `mapView` (NFR-4).
  - `onCreate`: read `EXTRA_USER_ID`; if blank/absent, `Toast` + `finish()`.
  - `getMapAsync`: set style `MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"`; call `fetchInitialLocation()`; start `locationPollJob`; register `addOnCameraChangeListener` + `addOnCameraIdleListener` → `repositionOverlayView()`.
  - `fetchInitialLocation()` and `fetchAndUpdatePin()`: query `location_updates` for `user_id = currentUserId` ordered by `timestamp DESC LIMIT 1` using `SosSupabaseHelper.getClient(this)?.postgrest?.from("location_updates")` (F3).
  - **Pin animation**: `@drawable/bg_avatar_circle` `View` (72×72dp coral, `@color/pulse_primary` tint) added programmatically to `map_overlay_frame`. Animated with `ObjectAnimator` scaleX/scaleY/alpha (infinite, 1200ms). See design for exact animator parameters.
  - `repositionOverlayView()`: uses `mapLibreMap?.projection?.toScreenLocation(latlng)` to position the overlay `View`.
  - `onStop()`: `mapView.onStop()`; `locationPollJob?.cancel()`.
  - `onStart()` (F9 fix): inline poll restart coroutine (not `resumePolling()`).
  - Error handling: Supabase disabled → show "Live location unavailable (cloud sync off)" in bottom card; empty result → "Waiting for SOS user location…"; SDK exception → log + update card.

  Files: `app/src/main/kotlin/com/example/pulsecheck/ContactMapViewActivity.kt` (new)  
  Verify: `./gradlew assembleDebug` — no `Unresolved reference: resumePolling` error; all MapLibre lifecycle delegates compile.

---

- [ ] **4-C. Add `EXTRA_CONTACT_ID` and contact-view polling mode to `MapPinActivity.kt`**

  Add to companion object:
  ```kotlin
  const val EXTRA_CONTACT_ID: String = "extra_contact_id"
  ```

  In `onCreate()`, after `mapView.getMapAsync` callback setup, read the extra:
  ```kotlin
  val contactId = intent.getStringExtra(EXTRA_CONTACT_ID)
  if (contactId != null) {
      btnRecord.visibility = View.GONE
      btnGallery.visibility = View.GONE
      startContactViewPolling(contactId)
  }
  ```

  Add `private var contactPollJob: kotlinx.coroutines.Job? = null`.

  Implement `startContactViewPolling(contactId: String)` using `lifecycleScope.launch(Dispatchers.IO)` + `while (isActive) { delay(10_000L); fetchAndPlaceLivePin(contactId) }`. `fetchAndPlaceLivePin()` queries `location_updates` via `SosSupabaseHelper.getClient(this)?.postgrest?.from("location_updates")` (F3), repositions a single `Marker` on the map.

  Cancel `contactPollJob` in `onStop()`; restart in `onStart()` (guard `mapLibreMap != null`).

  Files: `MapPinActivity.kt`  
  Verify: `./gradlew assembleDebug` — `EXTRA_CONTACT_ID` constant exists; no regression in existing MapPinActivity functionality.

---

- [ ] **4-D. Register `ContactMapViewActivity` and `AlertDetailActivity` in `AndroidManifest.xml`**

  Add inside `<application>`:
  ```xml
  <activity android:name=".ContactMapViewActivity" android:exported="false" />
  <activity android:name=".AlertDetailActivity"    android:exported="false" />
  ```

  Files: `AndroidManifest.xml`  
  Verify: `./gradlew assembleDebug` — no `Activity not declared` build error.

---

## §5 — Feature 3: Alert History Share and Detail View

Depends on §1 (data layer) and §4-D (manifest). Independent of §2–3 for compilation but logically follows them.

---

- [ ] **5-A. Update `item_history_event.xml` to add share button after `tv_history_time`**

  In the existing date/time row `LinearLayout`, append an `ImageButton` after the `tv_history_time` `TextView`:

  ```xml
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
  ```

  Verify the `app:` namespace is already declared on the root `CardView` (it is — confirmed from existing file).

  Files: `item_history_event.xml`  
  Verify: `./gradlew assembleDebug` — `R.id.btn_share_alert` resolves; `@drawable/ic_share` resolves (added in 1-G).

---

- [ ] **5-B. Update `AlertHistoryAdapter.kt` to add `onShareClick` and `onCardClick` callbacks**

  Add optional callbacks to the constructor (default `{}`  to avoid breaking the existing call in `History.kt`):
  ```kotlin
  class AlertHistoryAdapter(
      private val items: List<AlertHistoryItem>,
      private val onShareClick: (AlertHistoryItem) -> Unit = {},
      private val onCardClick: (AlertHistoryItem) -> Unit = {}
  )
  ```

  Add `val btnShare: ImageButton = itemView.findViewById(R.id.btn_share_alert)` to `HistoryViewHolder`.

  In `onBindViewHolder`:
  ```kotlin
  holder.btnShare.setOnClickListener { onShareClick(item) }
  holder.itemView.setOnClickListener { onCardClick(item) }
  ```

  Files: `AlertHistoryAdapter.kt`  
  Verify: `./gradlew assembleDebug` — adapter compiles; `History.kt` existing `AlertHistoryAdapter(items)` call still compiles due to default lambdas.

---

- [ ] **5-C. Update `History.kt` to pass `onShareClick` and `onCardClick` to the adapter**

  In `loadHistory()`, replace:
  ```kotlin
  recyclerView.adapter = AlertHistoryAdapter(items)
  ```
  With:
  ```kotlin
  recyclerView.adapter = AlertHistoryAdapter(
      items,
      onShareClick = { item ->
          val code = generateShareCode(item.getId(), System.currentTimeMillis())
          val link = buildAlertDeepLink(item.getId(), code)
          val cm = getSystemService(ClipboardManager::class.java)
          cm.setPrimaryClip(android.content.ClipData.newPlainText("Alert Link", link))
          val shareIntent = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_TEXT, "PulseCheck alert details: $link")
          }
          startActivity(Intent.createChooser(shareIntent, "Share alert"))
          Toast.makeText(this, "Link copied to clipboard", Toast.LENGTH_SHORT).show()
      },
      onCardClick = { item ->
          startActivity(
              Intent(this, AlertDetailActivity::class.java)
                  .putExtra(AlertDetailActivity.EXTRA_ALERT_ID, item.getId())
          )
      }
  )
  ```

  Add required imports: `android.content.ClipboardManager`, `generateShareCode`, `buildAlertDeepLink` (same package, no import needed for top-level functions).

  Files: `History.kt`  
  Verify: `./gradlew assembleDebug` — `History.kt` compiles; `AlertDetailActivity.EXTRA_ALERT_ID` must be resolvable (depends on 5-D).

---

- [ ] **5-D. Create `activity_alert_detail.xml`**

  Root: `NestedScrollView` (`match_parent` × `match_parent`, `@color/pulse_background`).
  Child `ConstraintLayout` with:
  1. Back button `ImageButton` (top-left, `@drawable/ic_back` or standard `<` arrow).
  2. Date/time `TextView` pair (header).
  3. `MapView` (200dp height, `android:id="@+id/map_alert_detail"`, `layout_width="match_parent"`).
  4. `TextView` `android:id="@+id/tv_map_unavailable"` ("Map unavailable", initially `visibility="gone"`, same 200dp height slot).
  5. `TextView` for contacts notified count.
  6. `RecyclerView` `android:id="@+id/rv_video_segments"` for video list.
  7. `TextView` empty state for no videos ("No video segments recorded").

  Use `@color/white` card backgrounds, `@color/pulse_primary` accent text, 16dp margins, `@style/Theme.PulseCheck` theme.

  Files: `app/src/main/res/layout/activity_alert_detail.xml` (new)  
  Verify: `./gradlew assembleDebug` — layout compiles; all IDs resolve.

---

- [ ] **5-E. Create `AlertDetailActivity.kt` (incorporates F6, F10, F15)**

  ```kotlin
  companion object {
      const val EXTRA_ALERT_ID = "extra_alert_id"
      private const val MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"
  }
  ```

  `onCreate()` sequence:
  1. `MapLibre.getInstance(this)` — **first line** (F6).
  2. `setContentView(R.layout.activity_alert_detail)`.
  3. Read `alertId = intent.getLongExtra(EXTRA_ALERT_ID, -1L)`.
  4. Comment: `// v1: the 'code' query parameter is not validated — intentional (F15).`
  5. `val historyDb = AlertHistoryDatabaseHelper(this)`.
  6. `val data = withContext(Dispatchers.IO) { historyDb.getAlertWithVideos(alertId) }` (use `lifecycleScope.launch`).
  7. If `data == null`: Toast "Alert not found" + `finish()`.
  8. Populate date/time TextViews from `data.alert`.
  9. Set up `MapView` (call `mapView.onCreate(savedInstanceState)`; call `mapView.getMapAsync`).
  10. In `getMapAsync` callback: set style; on style load success, move camera to alert's location coordinates; call `mapLibreMap.uiSettings.setAllGesturesEnabled(false)` (F10).
  11. Register `mapView.addOnDidFailLoadingMapListener` (F10): hide mapView, show `tv_map_unavailable`.
  12. Set up `rv_video_segments` RecyclerView with a simple adapter showing `VideoRecord` file names and durations.
  13. Show/hide empty state based on `data.videos.isEmpty()`.

  `onDestroy()`: `mapView.onDestroy()` (F10) + `super.onDestroy()`.
  All 7 MapLibre lifecycle callbacks delegated to `mapView` (onStart/onResume/onPause/onStop/onLowMemory/onDestroy/onSaveInstanceState).

  If `alertId == -1L` (old pre-feature row with default `0L` getId): `getAlertWithVideos(-1L)` returns null → "Alert not found" Toast + finish (graceful).

  Files: `app/src/main/kotlin/com/example/pulsecheck/AlertDetailActivity.kt` (new)  
  Verify: `./gradlew assembleDebug` — activity compiles; F6 and F10 fixes present; `EXTRA_ALERT_ID` constant is accessible from `History.kt`.

---

## §6 — Integration and Build Verification

Depends on all previous sections being complete.

---

- [ ] **6-A. Final `./gradlew assembleDebug` clean build**

  Run `./gradlew assembleDebug` from the project root `/Users/mark/Pulse_Check`. Fix any remaining compilation errors before marking this item done. Common issues to watch for:
  - Any remaining `io.github.jan_tennert` import (F1).
  - Any `httpEngine =` line (F2).
  - Any `postgrest["..."]` bracket access (F3).
  - `resumePolling()` Unresolved reference in `ContactMapViewActivity` (F9).
  - `app:cardCornerRadius` on `LinearLayout` (F11).
  - Missing `xmlns:app` on `layout_calling_overlay.xml` root (F11).
  - `EXTRA_ALERT_ID` unresolved in `History.kt` (depends on 5-E completing before 5-C).
  - Missing activity registrations in `AndroidManifest.xml` (4-D).

  Expected output: `BUILD SUCCESSFUL`

  Files: none (verification only)  
  Verify: `./gradlew assembleDebug` → `BUILD SUCCESSFUL` with no errors, no unresolved references.

---

- [ ] **6-B. Smoke-test the SOS dispatch flow on a device or emulator**

  Confirm via Logcat (not UI alone):
  1. Hold SOS button → `currentSosAlertId` is set (log on `ACTION_DOWN`).
  2. Release → countdown dialog shown.
  3. Countdown completes → `dispatchSOS()` fires: check for log tags `SOS_SMS`, `SOS_EMAIL`, `SOS_LOC`, `SOS_CALL` appearing within 2 seconds of each other (AC-2).
  4. `historyDb.logAlert()` is called with status `"Dispatched"` (F17).
  5. Cancel path: `cancelCountdown()` sets `currentSosAlertId = ""`; no segment upload proceeds.

  Files: none (runtime verification)  
  Verify: Logcat shows parallel job start tags; `History` screen shows a new row with status "Dispatched" after SOS.

---

- [ ] **6-C. Verify calling overlay lifecycle**

  1. SOS triggers with ≥1 contact.
  2. Overlay appears with contact name and 30-second countdown.
  3. Tapping Cancel dismisses overlay, cancels `callJob`, stops countdown.
  4. `ViewStub` is not inflated twice (second SOS on the same screen instance reuses `callingOverlayView`).

  Files: none (runtime verification)  
  Verify: No `IllegalStateException: ViewStub must have a non-null ViewGroup viewParent` in Logcat.

---

- [ ] **6-D. Verify `ContactMapViewActivity` poll lifecycle**

  1. Open `ContactMapViewActivity` via `Intent` with a valid `EXTRA_USER_ID`.
  2. Map renders with pulsing coral pin at the latest `location_updates` row.
  3. Background the app (`HOME` button) → `onStop()` → Logcat shows no further poll queries.
  4. Resume the app → `onStart()` → polling restarts.
  5. No `resumePolling` Unresolved reference in build (F9).

  Files: none (runtime verification)  
  Verify: Logcat shows `fetchAndUpdatePin` log entries stopping on `onStop` and restarting on `onStart`.

---

## Dependency Order Summary

```
§0 (F1–F17 fixes)
    └─► §1 (foundation data/helpers)
            ├─► §2 (Feature 1: SOS dispatcher)
            │       └─► §3 (Feature 4: auto call — depends on home.kt from §2)
            ├─► §4 (Feature 2: live map)
            │       └─► §4-D (manifest)
            └─► §5 (Feature 3: history share/detail — depends on §1 and §4-D)
                        └─► §6 (integration verification)
```

§3 and §4 are independent of each other and may be worked in parallel if desired, but each depends on §2 completing first. §5 depends on §1 and §4-D (manifest registration) but not on §2/§3 for compilation.

---

## Files Created (new)

| File | Purpose |
|---|---|
| `SosSupabaseHelper.kt` | Supabase client singleton (F1, F2 fixes built-in) |
| `ContactMapViewActivity.kt` | FR-2.2–2.6 live map; F9 fix built-in |
| `activity_contact_map_view.xml` | Layout for ContactMapViewActivity |
| `AlertDetailActivity.kt` | FR-3.3 alert detail; F6, F10, F15 fixes built-in |
| `activity_alert_detail.xml` | Layout for AlertDetailActivity |
| `layout_calling_overlay.xml` | FR-4.3 calling overlay; F11 fix built-in |
| `AlertShareHelper.kt` | `generateShareCode()` (Base64URL, F16) + `buildAlertDeepLink()` |
| `res/drawable/ic_share.xml` | Material Design share vector icon |

## Files Modified (existing)

| File | Changes |
|---|---|
| `home.kt` | Remove `triggerSOS()`; add `dispatchSOS()`, all SOS helper methods, auto-call methods, overlay methods; F4, F8, F14, F17 fixes |
| `AlertHistoryItem.kt` | Add `id: Long = 0L` (10th param) + `getId()` |
| `AlertHistoryDatabaseHelper.kt` | Add `context` field, `AlertWithVideos` data class, `getAlertWithVideos()`; F12 fix |
| `AlertHistoryAdapter.kt` | Add `onShareClick` + `onCardClick` callbacks; add `btnShare` to ViewHolder |
| `History.kt` | Pass both callbacks to adapter; import `ClipboardManager` |
| `item_history_event.xml` | Add `btn_share_alert` ImageButton after `tv_history_time` |
| `activity_home.xml` | Add `<ViewStub>` for calling overlay (F7) |
| `AndroidManifest.xml` | Register `ContactMapViewActivity`, `AlertDetailActivity` |
| `MapPinActivity.kt` | Add `EXTRA_CONTACT_ID`; add contact-view polling mode |
| `SupabaseSettings.kt` | Add `SosSupabaseHelper.reset()` call after `saveCredentials()` (F5) |
