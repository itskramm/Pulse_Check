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
| Simultaneous handset + server calls | 🟡 | Railway can request parallel Twilio calls to saved contacts using the handset's spoken script; disabled until Twilio credentials and a verified caller ID are configured |
| Twilio call eligibility | 🟡 | Uses authenticated contacts only, normalizes PH local numbers, escapes spoken text, and skips invalid/emergency service numbers; delivery depends on Twilio/carrier availability |

## 5. Video Evidence

| Feature | Status | Notes |
|---|---|---|
| Continuous 5s segment recording | ✅ | CameraX, background recording during SOS |
| Automatic compilation after SOS | ✅ | Segments merged without re-encoding (fast concat) |
| Background upload (WorkManager) | ✅ | Retry/backoff |
| Video gallery UI | ✅ | In-app playback |
| Auto-send compiled video to contacts | ✅ | WorkManager creates authorized, expiring server share links and sends SMS; Railway attempts recipient FCM/email when configured |
| Old clip cleanup | 🟡 | Keep-individual-clips setting now controls removal after successful compilation and database save; unrelated old recordings are retained |
| Post-compilation notifications | ✅ | `CompilationNotificationSender.kt` calls the Railway sharing API and sends contact SMS; server FCM/email delivery depends on Railway credentials |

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
| Firebase Messaging (pulsecheck-prod-2026-12-03) | 🟡 | Android app re-registered and rebuilt; dedicated FCM sender key is in Railway; install the new APK to register tokens and verify on two devices |
| Supabase | ✅ | Railway uses Supabase Postgres for accounts/app data, location, and upload jobs; legacy D1 rows were reconciled and verified by ID and source columns |
| Railway + Supabase + R2 | 🟡 | API health passes; Android targets Railway; R2 uploads and expiring authorized share links are implemented and API-tested; server email credentials and physical-device verification remain |

## 11. Known Blockers / Pending

1. **Production email credential** — Railway now has `FCM_SERVICE_ACCOUNT_JSON`; `SMTPFAST_API_KEY` and a provider-verified `SMTP_FROM_EMAIL` are still absent. Configure them for backend video email, or configure Gmail App Password in the app. Rotate the legacy FCM server key previously embedded in the old APK/project if you still control it.
2. **Email and push verification** — test SOS/video delivery on two registered devices
3. **Twilio voice credentials** — set `TWILIO_ACCOUNT_SID`, `TWILIO_API_KEY_SID`, `TWILIO_API_KEY_SECRET`, and `TWILIO_CALLER_ID` in Railway production, then test calls to verified contacts. Calls are usage billed; Philippines caller ID delivery is best effort.

## 12. Build

- `./gradlew assembleDebug` — SUCCESS
- Debug APK ~65 MB at `app/build/outputs/apk/debug/app-debug.apk`

## 13. Implementation plan

1. **Complete service credentials and database access.** Keep the pooler and R2 variables in Railway. The new Firebase FCM sender credential is configured. Add `SMTPFAST_API_KEY` and a provider-verified `SMTP_FROM_EMAIL` if video emails should send from Railway. Rotate the legacy FCM server credential from the old project if you still control it.
2. **Legacy data reconciliation.** D1 records were upserted into the private Supabase schema without deleting D1 data. The read-only verifier confirms all 10 tables match by row ID and source columns, including location history. Keep D1 as a rollback copy until the old Worker is retired.
3. **Verify the Railway app cutover.** Android now defaults to the Railway API; verify registration/login, contacts, alerts, authorized live location, notification history, R2 upload/progress/gallery, and expiring video shares with production accounts.
4. **Verify delivery on devices.** Install the rebuilt Android app so it registers tokens with the new Firebase project. The API sends SOS/video FCM through HTTP v1 using the Railway service account. Add SMTPfast credentials for server-side email or configure the user's Gmail App Password. Confirm each channel with two registered devices.
5. **Validate retention and reliability.** Exercise interrupted uploads, retry/backoff, stale-job recovery, upload idempotency and receiver authorization on physical devices with Wi-Fi and cellular connectivity.
6. **Enable cloud voice calling if needed.** Current Android calls remain sequential; optional Twilio calls can run in parallel from Railway once the caller ID and API credentials are configured.

## 14. Revised backend decision (December 3, 2026)

The user selected **R2 for gallery files**, **Supabase for accounts/app data and job
progress**, and **Railway for concurrent API requests**. Firebase Messaging remains
in use only as the mobile push transport; it is not an app database or backend.

The Railway API is deployed and its health check passes. The Android API URL is
configurable with `-PPULSECHECK_API_URL=https://...` and now defaults to Railway.
Location access is through authenticated API checks, and public Supabase location
table access has been revoked. All legacy D1 records were reconciled to the private
Supabase schema and row-verified; D1 is retained as rollback data. Video recipient
links expire after 72 hours.
