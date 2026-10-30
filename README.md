# PulseCheck v1.0

**The Safety App That Never Leaves You Alone**

PulseCheck is a comprehensive Android safety app designed for solo travel, personal security, and emergency response. When you need help, it alerts your emergency contacts through **6 simultaneous channels**: SMS, Email, Push Notification, Auto-Call with Voice Message, Live GPS Tracking, and Video Recording.

> **Safety Notice:** This app is production-ready but should be tested with consenting contacts first. Always call 911 or your local emergency services for life-threatening situations.

---

## 🎯 Core Features

### 🚨 Multi-Channel Emergency Alert System
When you hold the SOS button for 5 seconds, PulseCheck triggers **6 parallel emergency jobs**:

1. **📱 SMS Alerts** — Instant text messages to all emergency contacts with your location and map link
2. **📧 Email Alerts** — HTML-formatted emails via JavaMail with emergency details
3. **🔔 Push Notifications** — In-app alerts with "View Live Location" button (for contacts using PulseCheck)
4. **📞 Auto-Call with Voice Message** — Sequential calls to contacts with automated TTS message:
   > *"This is an automated emergency alert from [Your Name]. I need immediate help. My current location is: [Location]. Please respond to this emergency."*
5. **📍 Live GPS Tracking** — Location updates pushed to Supabase every 10 seconds
6. **🎥 Video Recording** — Continuous 5-second segments saved to gallery and cloud

### 🗺️ Live Location Map
**For contacts who also use PulseCheck:**
- Tap notification → Opens live map showing your real-time location
- Dark navy MapLibre map with pulsing red emergency pin
- Updates every 10 seconds during active SOS
- Shows contact's name (resolved from local contacts)
- Works on both Android phones

**For contacts without the app:**
- Receive SMS/Email with Google Maps link
- Opens in browser or Google Maps app

### 🎙️ Automated Emergency Calling
- Calls each contact sequentially (30-second intervals)
- Monitors phone state — when contact answers, plays voice message automatically
- Message plays through call audio using Android Text-to-Speech
- Includes your name, "emergency alert", and current location
- Call stays active after message (can talk normally)
- Visual overlay shows progress: "Calling John... Contact 1 of 3"
- Cancel button stops remaining calls

### 🎥 Video Evidence System
- **Continuous 5-second segments** recorded during SOS hold
- **AES-256-GCM encryption** using Android KeyStore
- Saved to `Movies/PulseCheck/` for gallery access
- Automatically uploaded to Supabase `sos-videos` bucket
- Metadata tracked in local SQLite + Supabase
- Viewable by emergency contacts in SharedGalleryActivity

### 📍 Location Tracking
- Uses Google Play Services FusedLocationProviderClient
- High-accuracy GPS (updates every 10 seconds during SOS)
- Location data stored in Supabase `location_updates` table
- Columns: `text_user_id`, `latitude`, `longitude`, `sos_alert_id`, `timestamp_ms`
- Dark navy MapLibre maps (OpenFreeMap tiles — no API key required)

### 👥 Emergency Contacts Management
- Add unlimited contacts with name, phone, email, relationship
- Edit and delete contacts
- Horizontal scrollable carousel on home screen
- Search bar for quick access
- SQLite database with full CRUD operations

### 🔐 Security & Authentication
- Local registration and login (SQLite database)
- Salted SHA-256 password hashing
- Biometric authentication (fingerprint/face)
- Session persistence across app restarts
- No passwords stored in plain text

### 🎨 Modern UI/UX Design
- **Soft pink (#FFEEF0) + Coral red (#EF5350) design system**
- Rounded inputs, buttons, cards, navigation
- Pulse animation on SOS button
- Smooth transitions and subtle animations
- Dark mode support
- Material 3 components
- Accessibility compliant (48dp touch targets, WCAG AA contrast)

### 🔔 Notifications
- In-app notifications screen with alert history
- System push notifications via Firebase Cloud Messaging
- "View Live Location" button on SOS notifications
- Notification database with sender ID tracking
- Auto-subscribe to FCM topics on register/login

### 📊 Alert History
- SQLite database tracks all SOS events
- Shows timestamp, reason, location, contacts notified
- Shareable alert summaries
- Alert history screen with visual timeline

---

## 🏗️ Tech Stack

### Language & Platform
- **Language:** Kotlin
- **Platform:** Android
- **Min SDK:** 24 (Android 7.0)
- **Target SDK:** 35 (Android 15)
- **Build System:** Gradle with Kotlin DSL

### Core Android Components
- **UI Framework:** Material 3, AndroidX, ConstraintLayout
- **Local Storage:** SQLite + SharedPreferences
- **Location:** Google Play Services Location API
- **Video:** CameraX with Camera2 backend
- **Encryption:** Android KeyStore (AES-256-GCM)
- **Biometrics:** AndroidX Biometric library
- **TTS:** Android TextToSpeech for voice messages

### Cloud & Networking
- **Backend:** Supabase (PostgreSQL + REST API)
- **Storage:** Supabase Storage (`sos-videos` bucket)
- **Push:** Firebase Cloud Messaging
- **HTTP Client:** OkHttp3
- **Email:** JavaMail (com.sun.mail:android-mail)

### Maps
- **MapLibre GL Native** (OpenFreeMap tiles)
- No API key required
- Dark navy map theme

### Key Dependencies
```gradle
// Supabase SDK
implementation("io.github.jan-tennert.supabase:postgrest-kt")
implementation("io.github.jan-tennert.supabase:storage-kt")
implementation("io.github.jan-tennert.supabase:realtime-kt")

// Firebase
implementation("com.google.firebase:firebase-messaging")
implementation("com.google.firebase:firebase-auth")

// Maps
implementation("org.maplibre.gl:android-sdk:11.8.2")

// Location
implementation("com.google.android.gms:play-services-location:21.3.0")

// CameraX
implementation("androidx.camera:camera-camera2:1.3.4")
implementation("androidx.camera:camera-video:1.3.4")

// Email
implementation("com.sun.mail:android-mail:1.6.7")

// HTTP
implementation("com.squareup.okhttp3:okhttp:4.12.0")
```

---

## 📦 Installation

### Download APK
**Current Release:** [PulseCheck_v1.0.apk](app/build/outputs/apk/debug/PulseCheck_v1.0.apk) (61 MB)

### Install on Android
1. Download `PulseCheck_v1.0.apk` to your phone
2. Enable "Install from Unknown Sources" in Settings
3. Tap the APK file to install
4. Grant permissions when prompted

### Build from Source
```bash
git clone https://github.com/yourusername/Pulse_Check.git
cd Pulse_Check
./gradlew assembleDebug
```

APK will be at: `app/build/outputs/apk/debug/app-debug.apk`

---

## 🚀 Quick Start

### First Time Setup
1. **Launch app** → Splash screen → Onboarding (3 slides)
2. **Create Account:**
   - Full name
   - Phone number (used as user ID)
   - Email address
   - Password (8+ characters)
3. **Login** (subsequent launches):
   - Phone number
   - Password
   - Optional: Biometric authentication

### Add Emergency Contacts
1. Home screen → Tap **"+ Add Contacts"**
2. Enter contact details:
   - Name
   - Phone number
   - Email (optional)
   - Relationship
3. Contacts appear in horizontal carousel on home screen

### Trigger SOS Emergency Alert
1. **Hold the red SOS button for 5 seconds**
2. Countdown dialog appears (5, 4, 3, 2, 1...)
3. **Release after 5 seconds** → SOS triggered
4. All 6 alert jobs start immediately:
   - ✅ SMS sent to all contacts
   - ✅ Email sent to all contacts
   - ✅ Push notifications sent (if contacts have app)
   - ✅ Auto-calling starts (30s intervals)
   - ✅ Live GPS tracking begins (10s updates)
   - ✅ Video recording starts (5s segments)
5. **Calling overlay** shows contact being called
6. **Cancel button** stops remaining calls

### View Notifications
1. Home screen → Tap **bell icon** (top right)
2. See all SOS alerts from emergency contacts
3. Tap **"📍 View Live Location"** → Opens map
4. See real-time GPS updates every 10 seconds

---

## 🗂️ Project Structure

```
PulseCheck/
├── app/
│   ├── src/main/kotlin/com/example/pulsecheck/
│   │   ├── home.kt                          # Main SOS screen with 6-job dispatch
│   │   ├── ContactMapViewActivity.kt        # Live location map viewer
│   │   ├── SosCallHandler.kt                # TTS voice message during calls
│   │   ├── SosPhoneStateReceiver.kt         # Monitors call state (OFFHOOK)
│   │   ├── PulseCheckMessagingService.kt    # FCM push notification handler
│   │   ├── SosSupabaseHelper.kt             # Live GPS push to Supabase
│   │   ├── FcmNotificationSender.kt         # Send push via FCM REST API
│   │   ├── SmtpFastEmailSender.kt           # Email via SMTPfast
│   │   ├── SosEmailSender.kt                # Email via JavaMail (fallback)
│   │   ├── VideoRecorderHelper.kt           # 5s continuous video segments
│   │   ├── ContactDatabaseHelper.kt         # Emergency contacts SQLite
│   │   ├── NotificationDatabaseHelper.kt    # In-app notifications SQLite
│   │   ├── AlertHistoryDatabaseHelper.kt    # SOS event log SQLite
│   │   ├── Login.kt / Registration.kt       # Authentication
│   │   ├── Contacts.kt / add_contact.kt     # Contact management
│   │   ├── Notification.kt                  # Notifications screen
│   │   └── ... (30+ more activities)
│   ├── src/main/res/
│   │   ├── layout/                          # XML layouts (50+ screens)
│   │   ├── drawable/                        # Icons, backgrounds, shapes
│   │   ├── values/
│   │   │   ├── colors.xml                   # Soft pink + coral palette
│   │   │   ├── dimens.xml                   # 8dp grid spacing
│   │   │   └── styles.xml                   # Reusable UI styles
│   │   └── anim/                            # Slide, fade, scale animations
│   ├── src/main/AndroidManifest.xml         # Permissions + activities
│   ├── build.gradle.kts                     # App-level Gradle config
│   └── google-services.json                 # Firebase config
├── supabase/
│   └── migrations/
│       ├── 20261030000000_live_location_and_videos.sql
│       └── 20261030000001_fix_location_updates_constraints.sql
├── gradle/                                  # Gradle wrapper
├── build.gradle.kts                         # Root Gradle config
├── settings.gradle.kts                      # Project settings
├── README.md                                # This file
├── SETUP.md                                 # Detailed setup guide
└── .gitignore
```

---

## 🔐 Permissions

Required at runtime:
```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
<uses-permission android:name="android.permission.SEND_SMS" />
<uses-permission android:name="android.permission.CALL_PHONE" />
<uses-permission android:name="android.permission.READ_PHONE_STATE" />
<uses-permission android:name="android.permission.CAMERA" />
<uses-permission android:name="android.permission.RECORD_AUDIO" />
<uses-permission android:name="android.permission.VIBRATE" />
<uses-permission android:name="android.permission.WAKE_LOCK" />
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
<uses-permission android:name="android.permission.USE_BIOMETRIC" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

**Why each permission is needed:**
- **INTERNET** → Supabase API, FCM push, map tiles
- **LOCATION** → GPS tracking during SOS
- **SEND_SMS** → Send emergency SMS to contacts
- **CALL_PHONE** → Auto-dial contacts during SOS
- **READ_PHONE_STATE** → Detect when call connects (play voice message)
- **CAMERA + RECORD_AUDIO** → Video evidence recording
- **POST_NOTIFICATIONS** → Show SOS alerts from contacts

---

## ☁️ Supabase Setup

### Database Schema
```sql
-- Location updates table (live GPS tracking)
CREATE TABLE location_updates (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  text_user_id TEXT NOT NULL,        -- Phone number or ANDROID_ID
  latitude DOUBLE PRECISION NOT NULL,
  longitude DOUBLE PRECISION NOT NULL,
  sos_alert_id TEXT,                 -- Links to SOS event
  timestamp_ms BIGINT,               -- Millisecond precision
  created_at TIMESTAMPTZ DEFAULT NOW()
);

-- Video recordings table
CREATE TABLE video_recordings (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  file_name TEXT NOT NULL,
  file_size_bytes BIGINT,
  duration_ms BIGINT,
  uploaded_at TIMESTAMPTZ DEFAULT NOW(),
  sos_alert_id TEXT
);

-- Video sharing log
CREATE TABLE video_sharing_log (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  video_id UUID REFERENCES video_recordings(id),
  shared_via TEXT,                   -- 'email' or 'sms'
  recipient TEXT,
  shared_at TIMESTAMPTZ DEFAULT NOW()
);
```

### Storage Bucket
- **Bucket name:** `sos-videos`
- **Max file size:** 100 MB
- **RLS policies:** Only sender + emergency contacts can view
- **Public access:** Disabled (time-limited signed URLs only)

### Configuration
Update `SupabaseConfig.kt`:
```kotlin
object SupabaseConfig {
    const val SUPABASE_URL = "https://YOUR_PROJECT.supabase.co"
    const val SUPABASE_ANON_KEY = "YOUR_ANON_KEY"
    const val FCM_SERVER_KEY = "YOUR_FCM_SERVER_KEY"
}
```

---

## 🔥 Firebase Setup

### Enable Services
1. Go to [Firebase Console](https://console.firebase.google.com/)
2. Create Android app with package `com.example.pulsecheck`
3. Download `google-services.json` → place in `app/`
4. Enable **Cloud Messaging**
5. Copy **Server Key** → add to `SupabaseConfig.kt`

### FCM Topics
Users auto-subscribe to topic: `sos_contacts_<phone_number>`

Example: User with phone `+1234567890` subscribes to `sos_contacts_1234567890`

When they trigger SOS, app sends push to this topic → all their contacts receive notification.

---

## 🧪 Testing Guide

### Test on 2 Real Phones

**Phone 1 (Sender):**
1. Install `PulseCheck_v1.0.apk`
2. Register with real phone number + email
3. Add Phone 2 as emergency contact

**Phone 2 (Contact):**
1. Install `PulseCheck_v1.0.apk`
2. Register with real phone number + email

**Trigger SOS from Phone 1:**
1. Hold red SOS button for 5 seconds
2. Release → SOS triggered
3. Grant CALL_PHONE permission if prompted

**Verify on Phone 2:**
- ✅ SMS received with map link
- ✅ Email received (check inbox)
- ✅ Push notification received (if app installed)
- ✅ Phone rings → answer → hear voice message
- ✅ Tap push notification → see live map
- ✅ Map shows Phone 1's location updating every 10s

---

## 📱 App Flow

### First Launch
```
Splash Screen (2s)
  ↓
Onboarding (3 slides)
  ↓
Login Screen
  → Tap "Sign up" → Registration Screen
```

### Main Navigation (Bottom Nav Bar)
```
┌─────────────────────────────────────────┐
│  📞 Call  |  📍 Map  |  🏠 Home  |  🔔  |  👤  │
└─────────────────────────────────────────┘
```

1. **Call** → Emergency calling screen
2. **Map** → Your current location map
3. **Home** → SOS button + contacts carousel
4. **Notifications** → SOS alerts from contacts
5. **Profile** → Settings, logout, about

### Home Screen Layout
```
┌─────────────────────────────────────┐
│  ⚙️  Settings         🔔 Notifications │
├─────────────────────────────────────┤
│                                     │
│   Emergency Contacts                │
│  ┌───┐ ┌───┐ ┌───┐                 │
│  │ J │ │ M │ │ D │  +3             │
│  └───┘ └───┘ └───┘                 │
│                                     │
│  📍 Location sharing: ON            │
│                                     │
│         ┌───────────┐               │
│         │   ◯◯◯◯◯   │  <-- Pulse    │
│         │  ◯     ◯  │      animation│
│         │ ◯   ♥   ◯ │               │
│         │  ◯     ◯  │               │
│         │   ◯◯◯◯◯   │               │
│         └───────────┘               │
│                                     │
│  Hold the button down to alert      │
│  contacts                           │
│                                     │
└─────────────────────────────────────┘
```

---

## 🎨 Design System

### Colors
```kotlin
// Primary palette
pulse_background = #FFEEF0  // Soft blush pink
pulse_primary    = #EF5350  // Vibrant coral red
white            = #FFFFFF
pulse_text_primary = #212121
pulse_text_hint    = #9E9E9E
```

### Typography
- **Headings:** Bold, 24sp
- **Body:** Regular, 14sp
- **Captions:** Light, 11sp

### Components
- **Buttons:** 44dp height, 16dp corner radius, coral background
- **Inputs:** 48dp height, 12dp corner radius, white background
- **Cards:** 16dp corner radius, 2dp elevation
- **Icons:** 24dp size, coral or gray tint

### Spacing (8dp Grid)
- **Extra small:** 4dp
- **Small:** 8dp
- **Medium:** 16dp
- **Large:** 24dp
- **Extra large:** 32dp

---

## 🐛 Known Issues & Limitations

### Current Limitations
- **SMS delivery** requires real device with active carrier plan
- **Voice message** may sound robotic (Android TTS quality varies by device)
- **Push notifications** require FCM server key configured
- **Location accuracy** depends on GPS signal (may be poor indoors)
- **Video upload** requires WiFi or mobile data (uses bandwidth)

### Not Included
- ❌ International SMS (only tested in Philippines)
- ❌ Web dashboard for viewing contacts' SOS history
- ❌ iOS version
- ❌ Multi-language support (English only)

---

## 🚀 Roadmap (Future Features)

- [ ] Web dashboard for emergency contacts
- [ ] iOS version (Swift/SwiftUI)
- [ ] Multi-language support (Tagalog, Spanish, Mandarin)
- [ ] Panic button widget (home screen shortcut)
- [ ] Fall detection using accelerometer
- [ ] Check-in timer ("I'm safe" every 4 hours)
- [ ] Trusted circle sharing (see each other's location)
- [ ] 24/7 monitoring service integration

---

## 📄 License

This project is currently **All Rights Reserved**. No license file is included. Contact the repository owner for usage permissions.

---

## 🤝 Contributing

This is a personal project, but feedback and suggestions are welcome! Open an issue on GitHub if you find bugs or have feature requests.

---

## 📞 Support

For questions or support:
- Open an issue on GitHub
- Email: [your-email@example.com]

---

## ⚠️ Disclaimer

**PulseCheck is a safety tool, not a replacement for professional emergency services.**

- Always call 911 (or your local emergency number) for life-threatening situations
- Test with consenting contacts only
- Do not rely solely on this app in actual emergencies
- Location accuracy may vary based on GPS signal
- SMS/Email delivery is not guaranteed
- The app is provided "as is" without warranty

---

## 🏆 Credits

**Developer:** Mark  
**Version:** 1.0  
**Release Date:** October 30, 2026  
**Built with:** Kotlin, Android Studio, Supabase, Firebase, MapLibre

---

**Stay safe. PulseCheck is always watching your back.** ❤️
