# PulseCheck — Feature Status Documentation

> Base branch: `fix/debug-apk-build` | Last updated: December 3, 2026
> Status legend: ✅ Complete · 🟡 Partial · ❌ Not started

## 1. SOS Core Dispatch

| Feature | Status | Notes |
|---|---|---|
| SOS trigger with countdown | ✅ | Configurable 3/5/10s countdown, cancellable |
| Simultaneous multi-channel dispatch | ✅ | SMS, Email, FCM, Calls, live-location push all launch in parallel |
| Alert history logging | ✅ | Room DB, per-alert records |
| In-app notification feed | ✅ | Local notification database |

## 2. SMS Alerts

| Feature | Status | Notes |
|---|---|---|
| SMS to all contacts on SOS | ✅ | Includes name, location text, Google Maps link, live-track deep link |
| PH number formatting | ✅ | 09xx → +63xx |
| Works for non-registered contacts | ✅ | No app needed |

## 3. Email Alerts (SMTP)

| Feature | Status | Notes |
|---|---|---|
| Gmail SMTP sender (JavaMail) | 🟡 | Setup dialog now saves encrypted credentials; live Gmail delivery still needs device verification |
| SMTPfast API sender | 🟡 | `SmtpFastEmailSender.kt` implemented, key blank, falls back to JavaMail |
| Email setup dialog | ✅ | Gmail address + App Password, configured status, self-addressed test-send button; encrypted storage excluded from backup |

## 4. Automated Voice Calls

| Feature | Status | Notes |
|---|---|---|
| Auto-dial contacts on SOS | ✅ | Sequential, via `ACTION_CALL` from the user's phone |
| Robot (TTS) voice message | ✅ | Name + location spoken when contact answers; 2s connect delay; retry logic |
| Call-state management | ✅ | OFFHOOK detection, 60s timeout, resource cleanup (6 blocker fixes) |
| Simultaneous multi-number calls | ❌ | Not possible from a single phone (Android telephony = 1 call at a time). Requires a cloud calling service (e.g., Twilio) — pending decision |
| No-load calling | ❌ | Requires server-side bot caller — pending decision + budget |

## 5. Video Evidence

| Feature | Status | Notes |
|---|---|---|
| Continuous 5s segment recording | ✅ | CameraX, background recording during SOS |
| Automatic compilation after SOS | ✅ | Segments merged without re-encoding (fast concat) |
| Background upload (WorkManager) | ✅ | Retry/backoff |
| Video gallery UI | ✅ | In-app playback |
| Auto-send compiled video to contacts | 🟡 | UploadVideoWorker already enforces auto-send; notification stubs and authenticated video links still prevent complete recipient delivery |
| Old clip cleanup | 🟡 | Keep-individual-clips setting now controls removal after successful compilation and database save; unrelated old recordings are retained |
| Post-compilation notifications | 🟡 | `CompilationNotificationSender.kt` has TODO stubs — FCM/email functions log "would send" only |

## 6. Live Location Tracking

| Feature | Status | Notes |
|---|---|---|
| Location updates every 3 minutes | ✅ | Changed from 10s → 180s per lead requirement (HomeViewModel) |
| Live map for registered contacts | ✅ | `ContactMapViewActivity` |
| Local map pins | ✅ | `MapPinActivity` |
| Cloud push of location | 🟡 | Implemented; depends on backend key (see Section 10) |

## 7. Registered vs Non-Registered Contacts

| Contact type | Receives |
|---|---|
| Non-registered (no app) | SMS + Email + automated voice call ✅ |
| Registered (app user) | Everything above + FCM push + live map tracking + in-app video gallery ✅ |

## 8. Architecture & Optimizations (all ✅)

- MVVM refactor (`home.kt` 900+ → ~400 lines, `HomeViewModel` + factory)
- Room database (migration v2→v3)
- WorkManager background uploads
- CameraX video quality improvements

## 9. UI/UX Fixes (all ✅)

- Contact avatars: 64dp with density conversion, circular clipping via `outlineProvider`
- Navigation tab order fixed (TAB_HOME=2, TAB_CONTACTS=0, TAB_LOCATION=1)
- Coral-themed settings/notification icons
- Home button heart icon
- Video settings dialog

## 10. Backend Services

| Service | Status | Notes |
|---|---|---|
| Firebase (pulsecheck-2264d) | ✅ | FCM working; Firebase retained for push notifications; backend decision superseded below |
| Supabase | 🟡 | URL set, anon key missing. Selected for accounts/app data and job progress via private Postgres schema |
| Railway + Supabase + R2 | 🟡 | Railway Node API, Supabase Postgres accounts/data/jobs, private R2 gallery files implemented; deployment/cutover pending |

## 11. Known Blockers / Pending

1. **Email delivery verification** — setup implemented; test with Gmail App Password on device (Section 3)
2. **Firebase migration** — uploads use Cloudflare; location/user paths still include Supabase (Section 10)
3. **Cloud-calling decision** — Twilio go/no-go from lead (Section 4)
4. **Two-device E2E test** — never run on real devices
5. **CompilationNotificationSender TODOs** — video alert sends not wired (Section 5)

## 12. Build

- `./gradlew assembleDebug` — SUCCESS
- Debug APK ~65 MB at `app/build/outputs/apk/debug/app-debug.apk`

## 13. Implementation plan and current work

1. **Email setup** — implemented dialog, validation, self-addressed test email, encrypted credential migration, and backup exclusions. Verify on a device with user-provided Gmail credentials.
2. **Clip retention** — implemented cleanup only after a compilation is saved; preserve originals on compilation failure and never delete the replacement. Test missing/empty replacements and self-deletion protection.
3. **Recipient delivery** — replace logging-only notification helpers with actual delivery, track failures accurately, and grant recipient access before sending video links. Existing Cloudflare file URLs require authentication and cannot be treated as public links.
4. **Firebase migration** — first resolve account continuity: Firebase uses anonymous identities while Cloudflare uses separate account IDs. Preserve/link existing identities or explicitly choose a fresh-account migration; then implement Storage, Firestore user/location/video records, contact authorization rules, gallery readers, and upload retries together. Do not switch writers without switching readers.
5. **Cloud calling** — needs provider and budget decision; retain current sequential calling until then.
6. **Validation** — Kotlin compilation and unit tests passed, including three clip-retention tests. Next exercise email, compilation/retention, recipient access, offline retries, and live tracking on two physical devices. Do not mark remote services verified based on compilation alone.

## 14. Revised backend decision (December 3, 2026)

The user selected **R2 for gallery files**, **Supabase for accounts/app data and job
progress**, and **Railway for concurrent API requests**. This supersedes the Firebase
migration plan in Section 13. “Multiple calls” means API requests, not voice calls.

Implementation and CLI cutover steps are in `pulsecheck-api/server/README.md`.
Existing IDs and login contracts are retained through a private Postgres schema.
The Android API URL is configurable with `-PPULSECHECK_API_URL=https://...`.
The old endpoint remains the default until deployment and data migration are verified.
