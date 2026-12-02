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
| Gmail SMTP sender (JavaMail) | 🟡 | `SosEmailSender.kt` fully implemented, but **credentials UI is a stub** — `showEmailSetupDialog()` in `home.kt` only shows a Toast; `saveSenderCredentials()` is never called |
| SMTPfast API sender | 🟡 | `SmtpFastEmailSender.kt` implemented, key blank, falls back to JavaMail |
| Email setup dialog | ❌ | Needs real dialog: Gmail address + App Password, configured status, test-send button |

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
| Auto-send compiled video to contacts | 🟡 | Setting exists but NOT ENFORCED; sharing is manual via `SharedGalleryActivity`. Needs server-side sharing API |
| Old clip cleanup | 🟡 | Setting exists, cleanup logic not implemented (storage grows unbounded) |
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
| Firebase (pulsecheck-2264d) | ✅ | FCM working; **lead decision: stay on Firebase for the backend** |
| Supabase | 🟡 | URL set, anon key missing. Superseded by the Firebase decision — Supabase usage to be migrated/deprecated |
| Firebase migration | ❌ | Video upload → Firebase Storage; location + user sync → Firestore. NOT STARTED |

## 11. Known Blockers / Pending

1. **Email setup UI stub** — blocks all email alerts (Section 3)
2. **Firebase migration** — video upload, location push, user sync still point at Supabase (Section 10)
3. **Cloud-calling decision** — Twilio go/no-go from lead (Section 4)
4. **Two-device E2E test** — never run on real devices
5. **CompilationNotificationSender TODOs** — video alert sends not wired (Section 5)

## 12. Build

- `./gradlew assembleDebug` — SUCCESS
- Debug APK ~65 MB at `app/build/outputs/apk/debug/app-debug.apk`
