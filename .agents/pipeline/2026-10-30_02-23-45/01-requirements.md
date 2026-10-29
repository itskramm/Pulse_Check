# PulseCheck — SOS Feature Expansion: Requirements

## Summary

Expand PulseCheck's dead man's switch SOS mechanism with four coordinated safety features:
simultaneous multi-channel alerting, live location tracking visible to emergency contacts,
shareable alert history, and automatic sequential calling of contacts. The goal captured in
the original Filipino request ("sabay sabay" — all at once) is that every notification
channel fires at the same moment the switch is released, not in a blocking chain.

The existing app already has: `VideoRecorderHelper.kt` (5-second segments), `SosEmailSender.kt`
(Gmail SMTP), `home.kt` (SMS dispatch via `SmsManager`, `triggerSOS()` on a raw `Thread`),
`AlertHistoryDatabaseHelper.kt` / `AlertHistoryAdapter.kt`, `MapPinActivity.kt` (MapLibre map),
`SupabaseClient.kt` / `SupabaseManager.kt` (stubs — cloud not yet configured), coroutines
dependency already present (`kotlinx-coroutines-android:1.8.0`), and `CALL_PHONE` permission
already declared in the manifest.

---

## Functional Requirements

### Feature 1 — Simultaneous SOS Trigger

**FR-1.1** When the dead man's switch countdown completes (via `triggerSOS()` in `home.kt`),
the following operations must be launched concurrently as independent coroutine jobs, not
sequentially:
- Send SMS to every emergency contact's phone number (existing `sendSms()` logic).
- Send email to every emergency contact that has an email address (existing `SosEmailSender`).
- Begin 5-second video segment recording (existing `VideoRecorderHelper`).
- Start uploading each completed video segment to Supabase storage.
- Begin pushing location updates to the Supabase `location_updates` table every 10 seconds.

**FR-1.2** The existing `triggerSOS()` method must be replaced by a coroutine-based
`dispatchSOS(reason: String)` function. All network and I/O operations must run on
`Dispatchers.IO`; all UI state updates (status text, toast) must run on `Dispatchers.Main`.
No blocking calls may be made on the main thread (no `Thread` wrappers, no
`runOnUiThread` bridging blocking work).

**FR-1.3** Once each video segment upload to Supabase storage completes, the app must
generate a signed URL for that segment and send a follow-up SMS to all emergency contacts
containing that URL. This follow-up SMS is best-effort — a failure must be logged but must
not abort any other running job.

**FR-1.4** The SOS `CoroutineScope` must be tied to the Activity lifecycle
(`lifecycleScope` or a manually cancelled scope in `onDestroy`). Cancelling the scope
(e.g., activity destruction) must not silently swallow the signed-URL follow-up if segments
are mid-upload; the upload job must run to completion or time out within 60 seconds.

**FR-1.5** The `dispatchSOS()` function must update `AlertHistoryDatabaseHelper` with a
single log entry once the initial parallel burst has been dispatched (not after all jobs
complete), recording the trigger reason, contact count, and initial location.

---

### Feature 2 — Live Location Pin for Emergency Contacts

**FR-2.1** While SOS is active, the device's GPS location must be written to the Supabase
`location_updates` table (columns: `user_id`, `latitude`, `longitude`, `timestamp`,
`sos_alert_id`) at an interval of 10 seconds, using the `FusedLocationProviderClient`
already initialised in `home.kt`.

**FR-2.2** A new Activity `ContactMapViewActivity` must be created. It displays a full-screen
MapLibre map using the same style URL already used in `MapPinActivity`
(`https://tiles.openfreemap.org/styles/liberty`). The map shows a single animated pulsing
pin at the SOS user's most recent location.

**FR-2.3** The pin must animate (scale up / scale down in a repeating cycle) to
communicate "live". The animation must use Android `ObjectAnimator` or `ScaleAnimation` —
not a static marker. Coral color (`#FF6B6B`, the app's `pulse_primary` color) must be used.

**FR-2.4** The activity layout `activity_contact_map_view.xml` must include:
- Full-screen `MapView` as the base layer.
- A top info card (user name, SOS start time).
- A bottom info card (last updated timestamp).

**FR-2.5** `ContactMapViewActivity` must accept an Intent extra `EXTRA_USER_ID` (String).
On launch it reads the latest row for that `user_id` from `location_updates`, places the
pin, then subscribes to real-time updates (Supabase Realtime or polling every 10 seconds)
to reposition the pin without a full map reload.

**FR-2.6** The SMS sent during SOS (FR-1.1) must include a deep link or URL that opens
`ContactMapViewActivity` with the correct `user_id`. Because external contacts may not
have the app installed, the link format must be noted in the message body as a future web
portal URL (placeholder acceptable for v1: e.g., `https://pulsecheck.app/live/<user_id>`).
The in-app activity itself must be reachable via an Intent from within the app.

**FR-2.7** `MapPinActivity` must be extended with a secondary "contact view" mode: if the
launching Intent carries an extra `EXTRA_CONTACT_ID`, the activity switches to read-only
mode, disables long-press pin dropping, and continuously polls Supabase `location_updates`
for the SOS user's position, moving a single live-pin marker accordingly.

---

### Feature 3 — Alert History Shareable by Contacts

**FR-3.1** The `AlertHistoryAdapter` card for each alert must show a share icon button
(coral, positioned at the top-right corner of the card). Tapping it invokes a share action.

**FR-3.2** The share action must generate a unique passcode (8-character alphanumeric,
derived from alert row ID + timestamp hash) and copy a deep link string to the clipboard
AND show the Android system share sheet so the user can send it via any messaging app.

**FR-3.3** A new `AlertDetailActivity` must display the full detail for a single alert:
- Date/time (from existing `AlertHistoryItem` fields).
- Static map snippet showing the alert's recorded location (latitude/longitude from the
  `location` field in `AlertHistoryDatabaseHelper`).
- List of video segments recorded during that alert (file name, duration, thumbnail if
  available).
- Number of contacts notified.

**FR-3.4** `AlertHistoryDatabaseHelper` must gain a new method
`getAlertWithVideos(alertId: Long): AlertWithVideos` that returns the `AlertHistoryItem`
joined with all `VideoRecord` entries whose `notes` field contains the matching alert
string key (existing pattern: `"alert:<alertId>"`).

**FR-3.5** `AlertHistoryItem` must gain an `id: Long` field so individual alerts can be
addressed by `AlertDetailActivity`. `AlertHistoryDatabaseHelper.getAllHistory()` must
populate this field from the `_id` column.

**FR-3.6** `item_history_event.xml` must be updated to add a share `ImageButton` (coral
tint, 24dp, `@drawable/ic_share` or system vector equivalent) anchored to the top-right
of the card without disrupting the existing date/time row layout.

---

### Feature 4 — Auto Call Emergency Contacts

**FR-4.1** When `dispatchSOS()` is called (FR-1.2), the app must attempt to call the first
contact in the ordered list using `Intent.ACTION_CALL` immediately after checking for
`CALL_PHONE` runtime permission.

**FR-4.2** If the first call is not answered or is rejected, the app must attempt to call
the second contact after a 30-second wait. "Not answered / rejected" is approximated by
timer: after 30 seconds, regardless of call state, the second call Intent is fired.

> **Assumption A:** Android does not expose per-call state change events to third-party
> apps without `READ_PHONE_STATE` (already absent from the manifest). The 30-second
> timeout approximation is used; a `READ_PHONE_STATE` permission request may be added
> if the user later requests true call-state detection.

**FR-4.3** During auto-call, a calling overlay must be shown on top of `activity_home.xml`.
The overlay (`layout_calling_overlay.xml`, included as a `ViewStub` or hidden `FrameLayout`
within `activity_home.xml`) must display:
- Contact avatar (coral circle background, 72dp).
- Contact name (20sp bold, `pulse_text_primary`).
- Static "Calling…" label.
- Countdown label showing seconds until the next contact is called.
- "Cancel" button that cancels all auto-call jobs and hides the overlay.

**FR-4.4** The overlay must be hidden by default and shown only when auto-calling is active.
It must be dismissed automatically when all contacts have been attempted or the user taps
Cancel.

**FR-4.5** If fewer than two contacts exist, the auto-call sequence must gracefully complete
after calling whichever contacts are available (0, 1, or 2).

**FR-4.6** `CALL_PHONE` permission is already declared in `AndroidManifest.xml`. The code
must still perform a runtime `ContextCompat.checkSelfPermission` check and request it at
SOS dispatch time if not yet granted. If permission is denied, auto-call must be skipped
and a `Toast` shown; all other SOS channels must still fire.

---

## Non-Functional Requirements

**NFR-1 — No ANR.** No blocking operation (network, file I/O, SMS via `SmsManager`,
database writes) may occur on the Android main thread. All such work must run on
`Dispatchers.IO` inside a coroutine.

**NFR-2 — Coroutines.** `kotlinx-coroutines-android:1.8.0` is already in
`build.gradle.kts`. All new async logic must use Kotlin coroutines (`launch`, `async`,
`withContext`). Legacy `Thread` wrappers in the existing `triggerSOS()` must be removed
when that function is replaced.

**NFR-3 — Build must succeed.** `./gradlew assembleDebug` must complete without errors
after all changes. No new external dependencies may be introduced without being added to
`build.gradle.kts` and verified against the existing `packaging { resources { excludes } }`
block.

**NFR-4 — MapLibre lifecycle.** `ContactMapViewActivity` must implement all required
MapLibre lifecycle callbacks (`onStart`, `onResume`, `onPause`, `onStop`, `onLowMemory`,
`onDestroy`, `onSaveInstanceState`) matching the pattern in `MapPinActivity.kt`.

**NFR-5 — Supabase stubs.** `SupabaseManager` and `SupabaseClient` are currently stubs.
The implementation must code against the existing Supabase Kotlin SDK
(`io.github.jan-tennert.supabase:postgrest-kt`, `storage-kt`, `realtime-kt`) which is
already declared in `build.gradle.kts`. The actual table/bucket names are
`location_updates` and `sos_videos` (to be confirmed during design); calls must be guarded
so that if the SDK is not authenticated they log a warning and fail gracefully rather than
crashing.

**NFR-6 — Coroutine scope lifetime.** SOS jobs that must survive an accidental screen
rotation should use a `ViewModel`-scoped or `Service`-scoped coroutine. For v1 it is
acceptable to use `lifecycleScope` with the understanding that rotating the screen cancels
ongoing uploads; this trade-off must be documented in the design.

---

## Acceptance Criteria

1. Holding and releasing the dead man's switch button triggers a countdown; when the
   countdown ends, SMS, email, video recording, location upload, and auto-call all begin
   within 2 seconds of each other (observable via Logcat timestamps).
2. Logcat shows separate coroutine job IDs (or log tags) for SMS dispatch, email dispatch,
   video segment upload, location push, and auto-call, confirming they are not sequential.
3. After a 5-second video segment completes, a follow-up SMS is received by the test
   contact containing a non-empty URL string (signed URL or placeholder).
4. The Supabase `location_updates` table receives a new row every 10 ± 2 seconds while SOS
   is active, and stops receiving rows within 15 seconds of SOS cancellation.
5. `ContactMapViewActivity` launches from an Intent carrying `EXTRA_USER_ID`, renders a
   MapLibre map, and displays a pulsing coral pin at the coordinates stored in the latest
   `location_updates` row for that user.
6. The pin in `ContactMapViewActivity` moves to new coordinates within 15 seconds of a new
   `location_updates` row being inserted (polling or Realtime).
7. Each card in `AlertHistoryAdapter` shows a coral share icon button in the top-right
   corner that does not overlap the date or time text.
8. Tapping the share button on a history card copies a deep link string to the clipboard
   and opens the Android share sheet.
9. `AlertHistoryDatabaseHelper.getAlertWithVideos(alertId)` returns the correct
   `AlertHistoryItem` and the list of associated `VideoRecord` objects for a known test
   alert that has linked videos.
10. When SOS triggers with at least one contact, `Intent.ACTION_CALL` is fired within
    3 seconds for the first contact, and the calling overlay is visible.
11. The calling overlay displays the first contact's name and a countdown from 30.
12. After 30 seconds (or manually, via the Cancel button), the overlay updates to the
    second contact's name and fires `Intent.ACTION_CALL` for contact two (if it exists).
13. Tapping Cancel on the calling overlay dismisses it and prevents the second call.
14. `./gradlew assembleDebug` completes with `BUILD SUCCESSFUL` after all changes.
15. If `CALL_PHONE` permission is not granted at SOS time, auto-call is skipped, a Toast
    is shown, and SMS/email dispatch still completes.

---

## Out of Scope

- A web portal for emergency contacts to view the live location in a browser (FR-2.6
  notes a placeholder URL only; a real web front-end is a separate project).
- End-to-end encryption of video uploads (encryption IV scaffolding already exists in
  `VideoDatabaseHelper` but activating it is deferred).
- True call-state detection (answered / rejected) using `READ_PHONE_STATE`; the 30-second
  timer approximation is accepted for v1.
- Push notifications to emergency contacts (would require a backend, Firebase Cloud
  Messaging setup for contact devices, or a web service — out of scope).
- Supabase authentication / user account creation (stubs remain; the design will specify
  how to call Supabase operations when not authenticated, defaulting to graceful no-ops).
- In-app video playback for contacts (SharedGalleryActivity already exists; connecting it
  to the deep link from alert history is deferred beyond basic list display).
- UI/UX redesign of existing screens (prior work; only targeted additions per this request).

---

## Assumptions

- **A1:** The Supabase project is already provisioned and the URL / anon key are available
  in the app's configuration (env or `SupabaseConfig.kt`). If not, Supabase calls will no-op
  per NFR-5.
- **A2:** The `location_updates` table already exists in Supabase with at minimum the
  columns `user_id TEXT`, `latitude DOUBLE`, `longitude DOUBLE`, `timestamp BIGINT`,
  `sos_alert_id TEXT`. If it does not exist, the design phase will include the SQL migration.
- **A3:** Emergency contacts are returned in insertion order by
  `ContactDatabaseHelper.getAllContacts()`. "First contact" and "second contact" for
  auto-call refer to index 0 and index 1 of that list.
- **A4:** The `contact` class's `getEmail()` may return an empty string; email dispatch
  must skip contacts with empty or blank email addresses.
- **A5:** The share deep link in FR-3.2 is an Android `Intent` deep link using the app's
  package scheme (`pulsecheck://alert/<id>?code=<passcode>`), not an HTTP link, because
  there is no web server. The system share sheet will let the user copy/paste or send via
  any app.
- **A6:** Video upload to Supabase storage is best-effort; if the Supabase SDK is not
  authenticated, the upload job logs a warning and the follow-up SMS is not sent (no crash).
