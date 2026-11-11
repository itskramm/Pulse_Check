# PulseCheck - Pre-Presentation Tasks

**Priority:** HIGH  
**Deadline:** Before Presentation  
**Status:** In Progress

---

## 🔴 Critical Changes (Must Complete)

### 1. Remove Hold Button Requirement
**Current:** User must hold emergency button for 3-5 seconds  
**Required:** Single tap/press triggers SOS immediately

**Files to Modify:**
- `app/src/main/kotlin/com/example/pulsecheck/home.kt`

**Implementation:**
```kotlin
// BEFORE (REMOVE):
emergencyButton.setOnLongClickListener {
    // Hold logic
}

// AFTER (CHANGE TO):
emergencyButton.setOnClickListener {
    // Instant trigger
    triggerSOS()
}
```

**Testing:**
- [ ] Single tap activates SOS
- [ ] No delay in activation
- [ ] Immediate feedback to user
- [ ] All alert channels fire

---

### 2. Update SMS Content (Remove Links)
**Current:** SMS includes tracking link that updates every 30s (redundant)  
**Required:** Brief SMS with coordinates only

**Files to Modify:**
- `app/src/main/kotlin/com/example/pulsecheck/SosEmailSender.kt` (SMS logic)
- Or relevant SMS sender class

**New SMS Template:**
```
🚨 EMERGENCY ALERT from [Name]
Time: [HH:MM AM/PM]
Location: [Latitude], [Longitude]
Type: Panic Button
Open PulseCheck app for live tracking
```

**Requirements:**
- < 160 characters
- No HTTP links
- GPS coordinates only
- Clear, concise message
- No spam-like content

**Testing:**
- [ ] SMS sends without link
- [ ] Coordinates included
- [ ] Message under 160 chars
- [ ] Readable format

---

### 3. Update Email Content
**Current:** May have redundant links like SMS  
**Required:** Formatted email without tracking links

**Files to Modify:**
- `app/src/main/kotlin/com/example/pulsecheck/SosEmailSender.kt`
- `app/src/main/kotlin/com/example/pulsecheck/SmtpFastEmailSender.kt`

**New Email Template:**
```html
Subject: 🚨 Emergency Alert from [User Name]

<!DOCTYPE html>
<html>
<body style="background-color:#FFEEF0; padding:20px;">
  <div style="background-color:#FFFFFF; border-radius:12px; padding:20px; max-width:600px;">
    <h1 style="color:#EF5350;">🚨 EMERGENCY ALERT</h1>
    
    <p><strong>User:</strong> [Full Name]</p>
    <p><strong>Phone:</strong> [Phone Number]</p>
    <p><strong>Time:</strong> [Timestamp]</p>
    <p><strong>Location:</strong> [Latitude], [Longitude]</p>
    <p><strong>Alert Type:</strong> Panic Button</p>
    
    <hr>
    
    <p><strong>Next Steps:</strong></p>
    <ul>
      <li>Open PulseCheck app to view real-time location</li>
      <li>Contact [Name] immediately</li>
      <li>Alert local authorities if needed</li>
    </ul>
    
    <p style="color:#666; font-size:12px;">
      This is an automated emergency alert from PulseCheck Safety App.
    </p>
  </div>
</body>
</html>
```

**Testing:**
- [ ] Email sends with new format
- [ ] No tracking links
- [ ] Proper HTML rendering
- [ ] All info included

---

### 4. Update Auto-Call Voice Script
**Current:** May be too long or unclear  
**Required:** Clear, concise TTS message

**Files to Modify:**
- Auto-call TTS implementation file

**New Voice Script:**
```
"This is an automated emergency call from PulseCheck.
[User Name] has activated an emergency alert at [Time].
Their current location is [Address or Coordinates].
Please check the PulseCheck app for real-time tracking.
This is an emergency. Please respond immediately.
I repeat, [User Name] needs help at [Address].
Thank you."
```

**Requirements:**
- 25-30 seconds duration
- Clear pronunciation
- Repeat critical info
- Professional tone
- No background noise

**Testing:**
- [ ] Call connects successfully
- [ ] TTS is clear and understandable
- [ ] Message duration under 30s
- [ ] All info included

---

### 5. Disable Rate Limiting (Testing Only)
**Current:** May have rate limits enabled  
**Required:** Unlimited alerts for testing/demo

**Files to Check:**
- API rate limiting config
- App-side throttling logic
- SMS/Email send limits

**Implementation:**
```kotlin
// In testing/demo mode
const val ENABLE_RATE_LIMITING = false
const val MAX_ALERTS_PER_HOUR = Int.MAX_VALUE
const val MAX_SMS_PER_HOUR = Int.MAX_VALUE
const val MAX_EMAIL_PER_HOUR = Int.MAX_VALUE
```

**Testing:**
- [ ] Can send multiple alerts rapidly
- [ ] No throttling delays
- [ ] All channels send unlimited
- [ ] Demo mode confirmed

---

### 6. Multi-Device Map Demo Setup
**Current:** Single device tracking  
**Required:** Multiple devices visible on same map

**Files to Modify:**
- `app/src/main/kotlin/com/example/pulsecheck/Location.kt`
- Map display logic
- Supabase real-time listener

**Requirements:**
- [ ] Display all active SOS alerts on map
- [ ] Different color markers per user
- [ ] Update every 30 seconds
- [ ] Show user names on markers
- [ ] Auto-zoom to fit all devices

**Implementation:**
```kotlin
// Listen to location_updates table
supabase.from("location_updates")
    .select()
    .eq("alert_id", activeAlertId)
    .order("timestamp", ascending = false)
    .limit(1)
    .onValue { locations ->
        updateMapMarkers(locations)
    }
```

**Testing:**
- [ ] Two devices trigger SOS
- [ ] Both appear on contact's map
- [ ] Locations update every 30s
- [ ] No marker overlap issues

---

## 🟡 Important Changes (Should Complete)

### 7. Video Gallery Page
**Current:** Videos may be scattered or in system gallery  
**Required:** Dedicated in-app gallery organized by alert

**Files to Create:**
- `app/src/main/kotlin/com/example/pulsecheck/VideoGallery.kt`
- `app/src/main/res/layout/activity_video_gallery.xml`
- `app/src/main/res/layout/item_video_segment.xml`

**UI Requirements:**
- List of alerts (grouped by date)
- Each alert shows video segments (10s each)
- Thumbnails with duration overlay
- Play, share, delete actions
- Sort by date (newest first)

**Database Query:**
```kotlin
SELECT v.*, a.trigger_type, a.timestamp 
FROM videos v
JOIN alert_history a ON v.alert_id = a.id
WHERE v.user_id = ?
ORDER BY a.timestamp DESC
```

**Testing:**
- [ ] Gallery page accessible from nav
- [ ] Videos grouped by alert
- [ ] Thumbnails load correctly
- [ ] Playback works smoothly
- [ ] Can share/delete videos

---

### 8. Video Segmentation (10s Chunks)
**Current:** May record long continuous video  
**Required:** Auto-split into 10-second segments

**Files to Modify:**
- Video recording implementation
- `MediaRecorder` configuration

**Implementation:**
```kotlin
mediaRecorder.apply {
    setMaxDuration(10000) // 10 seconds
    setOnInfoListener { mr, what, extra ->
        if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
            stopRecording()
            saveSegment()
            if (alertStillActive) {
                startNewSegment()
            }
        }
    }
}
```

**Testing:**
- [ ] Records in 10s chunks
- [ ] Seamless segment transitions
- [ ] All segments saved
- [ ] No dropped frames

---

### 9. Camera Selection Toggle
**Current:** May default to one camera  
**Required:** User can switch front/rear during recording

**Recommendation:** Start with **rear camera** (captures scene)

**UI Addition:**
```xml
<ImageButton
    android:id="@+id/btnSwitchCamera"
    android:layout_width="48dp"
    android:layout_height="48dp"
    android:src="@drawable/ic_switch_camera"
    android:contentDescription="Switch Camera" />
```

**Testing:**
- [ ] Defaults to rear camera
- [ ] Can switch to front
- [ ] Switch during recording works
- [ ] No recording interruption

---

## 🟢 Nice to Have (Optional)

### 10. Presentation Demo Mode
**Goal:** Special mode for demo with fake/test data

**Features:**
- Pre-loaded demo contacts
- Simulated GPS movement
- Instant alerts (no real SMS)
- Demo banner on screen

**Testing:**
- [ ] Demo mode toggle works
- [ ] Uses test data only
- [ ] No real alerts sent
- [ ] Easy to enable/disable

---

### 11. Offline Indicator
**Goal:** Show user when app is offline

**UI Element:**
```xml
<TextView
    android:id="@+id/offlineIndicator"
    android:text="📴 Offline - Alerts queued"
    android:background="@color/warning_background"
    android:visibility="gone" />
```

**Testing:**
- [ ] Shows when no network
- [ ] Hides when online
- [ ] Queue status visible

---

## 📋 Pre-Presentation Testing Checklist

### Device Setup
- [ ] Install latest APK on all demo devices
- [ ] Configure Supabase credentials
- [ ] Add demo contacts
- [ ] Enable demo/testing mode
- [ ] Charge all devices to 100%
- [ ] Clear old test data

### Feature Testing
- [ ] **Emergency Button:** Single tap triggers SOS
- [ ] **SMS:** Sends without links, includes coordinates
- [ ] **Email:** Formatted correctly, no links
- [ ] **Auto-Call:** Clear TTS voice message
- [ ] **Multi-Device Map:** All devices visible, updating every 30s
- [ ] **Video Recording:** 10s segments, gallery accessible
- [ ] **Offline Mode:** Alerts queue and send when online
- [ ] **Rate Limits:** Disabled for unlimited testing

### Demo Scenarios
- [ ] **Scenario 1:** Single device SOS → all alerts sent
- [ ] **Scenario 2:** Multi-device tracking on map
- [ ] **Scenario 3:** Offline → online recovery
- [ ] **Scenario 4:** Video gallery review

### Backup Plans
- [ ] Recorded demo video (if live demo fails)
- [ ] Screenshots of all features
- [ ] Presentation slides ready
- [ ] Extra charged devices
- [ ] Hotspot backup (if WiFi fails)

---

## 🛠️ Quick Implementation Guide

### Step 1: Remove Hold Button (5 minutes)
```bash
# Edit home.kt
# Change setOnLongClickListener → setOnClickListener
# Test: Tap button, verify instant SOS
```

### Step 2: Update SMS Content (10 minutes)
```bash
# Edit SMS sender
# Remove link generation code
# Add coordinate formatting
# Test: Send SMS, verify content
```

### Step 3: Update Email Content (10 minutes)
```bash
# Edit email sender
# Update HTML template
# Remove tracking link
# Test: Send email, verify format
```

### Step 4: Disable Rate Limits (5 minutes)
```bash
# Set ENABLE_RATE_LIMITING = false
# Set MAX_* = Int.MAX_VALUE
# Test: Send multiple rapid alerts
```

### Step 5: Multi-Device Map (20 minutes)
```bash
# Update Location.kt
# Add Supabase listener
# Render multiple markers
# Test: Two devices, both visible
```

### Step 6: Build & Deploy (10 minutes)
```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
# Test on all devices
```

**Total Estimated Time:** ~1 hour for critical changes

---

## 📞 Emergency Contacts (If Issues During Presentation)

- **Backup Device:** Have 2-3 extra phones ready
- **Screen Recording:** Pre-record demo as backup
- **Presentation Mode:** Have slides without live demo
- **Support Person:** Someone to troubleshoot off-stage

---

**Document Created:** November 2024  
**Priority:** URGENT  
**Completion Target:** Before Presentation Date

