# PulseCheck v1.1 - Presentation & Development Objectives

**Date:** November 2024  
**Version:** 1.1 (D1 Migration + UI Redesign)  
**Status:** Pre-Presentation Testing Phase

---

## 📋 Presentation Requirements

### 1. Multi-Device Live Tracking Demo
**Objective:** Demonstrate simultaneous device tracking on map

**Requirements:**
- [ ] Multiple devices appearing on the same map view in real-time
- [ ] Mock test setup for presentation demonstration
- [ ] Live GPS updates every 30 seconds from each device
- [ ] Contact devices can view sender's real-time location

**Technical Implementation:**
- Use Supabase for real-time location sync
- Display all active SOS alerts on map
- Color-code different users/devices
- Show last update timestamp per device

---

### 2. SOS Alert System Refinements

#### 2.1 Emergency Button Behavior
**Change:** Remove hold-down requirement

**Old Behavior:**
- User must press and hold emergency button
- Hold for 3-5 seconds to trigger alert

**New Behavior:**
- Single tap/press triggers SOS immediately
- No holding required
- Faster emergency response time

**Rationale:** In emergency situations, users need instant activation without complex interactions.

---

#### 2.2 SMS Alert Content
**Issue:** Currently sends link in SMS - may become redundant

**Requirements:**
- SMS content should be brief and direct
- **No tracking link** (to avoid redundancy since links update every 30 seconds)
- Include: User name, emergency type, timestamp, GPS coordinates
- Keep message concise to avoid spam filters

**Sample SMS Format:**
```
🚨 EMERGENCY ALERT from [Name]
Time: [Timestamp]
Location: [Lat, Long]
Type: Panic Button
View live location in PulseCheck app
```

---

#### 2.3 Email Alert Content
**Requirements:**
- Email content similar to SMS but can be more detailed
- Include formatted location information
- Add map snapshot (optional)
- Contact details of sender
- **No rate limiting for testing phase**

**Sample Email Format:**
```
Subject: 🚨 Emergency Alert from [Name]

EMERGENCY SITUATION

User: [Full Name]
Phone: [Number]
Time: [Timestamp]
Location: [Address or Coordinates]
Alert Type: Panic Button Activated

To view real-time location:
Open PulseCheck app and check live tracking.

This is an automated emergency alert from PulseCheck Safety App.
```

---

#### 2.4 Auto-Call Voice Message
**Requirement:** Different content from SMS/Email

**Voice Message Script:**
```
"This is an automated emergency call from PulseCheck. 
[User Name] has activated an emergency alert at [Time].
Their current location is [Address or Coordinates].
Please check the PulseCheck app for real-time tracking.
This is an emergency. Please respond immediately."
```

**Technical Notes:**
- Use Text-to-Speech (TTS)
- Clear, calm voice
- Repeat important information twice
- Keep under 30 seconds

---

### 3. Rate Limiting Configuration

**Testing Phase Settings:**
- **Users:** Unlimited alerts (for testing purposes)
- **SMS:** Unlimited sends (no throttling)
- **Email:** Unlimited sends (no throttling)
- **Auto-call:** Unlimited calls (no throttling)

**Future Production Limits (v2.0):**
- SMS: Max 10 per hour per user
- Email: Max 20 per hour per user
- Auto-call: Max 5 per hour per user
- Alerts: Max 1 active alert per user at a time

---

### 4. Video Recording System

#### 4.1 Camera Selection
**Question:** Front or rear camera for emergency recording?

**Decision Required:**
- [ ] Front camera (user-facing) - captures user + surroundings
- [ ] Rear camera (environment-facing) - captures scene/threat
- [ ] Toggle option - user can switch during recording
- [ ] Dual camera - record both simultaneously (if hardware supports)

**Recommendation:** Start with **rear camera** as default (captures the emergency scene), with option to switch.

---

#### 4.2 Video Gallery System
**Objective:** App has its own dedicated video gallery

**Requirements:**
- [ ] Separate gallery page for emergency videos
- [ ] Videos spliced/segmented by alert event
- [ ] Organized by date and alert type
- [ ] Each alert has its own video collection
- [ ] Thumbnails with timestamp and duration
- [ ] Play, share, delete functionality
- [ ] Secure viewing (password/biometric protection)

**Gallery Structure:**
```
Emergency Videos
├── Alert 1 (Nov 5, 2024 10:30 AM)
│   ├── Video Segment 1 (10s)
│   ├── Video Segment 2 (10s)
│   └── Video Segment 3 (8s)
├── Alert 2 (Nov 4, 2024 3:15 PM)
│   ├── Video Segment 1 (10s)
│   └── Video Segment 2 (10s)
└── Alert 3 (Nov 3, 2024 8:45 AM)
    └── Video Segment 1 (10s)
```

---

#### 4.3 Video Splicing
**Requirement:** Videos spliced into segments

**Splicing Strategy:**
- **Duration per segment:** 10 seconds
- **Reason:** Avoid spam-like behavior, easier to process
- **Format:** MP4 with H.264 encoding
- **Storage:** Supabase Storage bucket

**Implementation:**
```kotlin
// Record in 10-second chunks
MediaRecorder.setMaxDuration(10000) // 10 seconds
MediaRecorder.setOnInfoListener { mr, what, extra ->
    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
        stopCurrentSegment()
        startNewSegment()
    }
}
```

---

### 5. Database Strategy

#### SQLite vs Cloud Storage
**Question:** Tanggalin ang SQLite? (Remove SQLite?)

**Decision:** **Keep SQLite + Supabase Hybrid Approach**

**Rationale:**
- SQLite for offline access (contacts, user data, settings)
- Supabase for cloud sync (videos, location updates, alerts)
- No need to remove SQLite - nothing wrong with it
- Provides offline functionality
- Reduces network dependency

**Hybrid Architecture:**
```
Local (SQLite):
- User credentials
- Emergency contacts
- App settings
- Cached data

Cloud (Supabase):
- Video recordings
- Location tracking history
- Alert history
- Shared emergency data
```

---

### 6. Network Reliability

#### Problem Statement
**Issue:** Relying too much on network connectivity

**Concerns:**
- No livestream due to data usage
- Can't depend on constant network connection
- Need offline functionality

**Solution:** **Use Supabase for sync, not real-time streaming**

**Implementation:**
- **GPS Updates:** Every 30 seconds (not continuous)
- **Video Upload:** Background sync when WiFi available
- **Alerts:** Immediate send, retry queue if offline
- **Location:** Store locally, batch upload

**Offline Mode Features:**
- Store alerts locally if no network
- Queue SMS/email for sending when online
- Cache map tiles for offline viewing
- Auto-retry failed uploads

---

## 🎯 Updated Project Objectives

### Primary Objective
**Create a reliable emergency response app that works both online and offline, with minimal network dependency while providing critical safety features.**

### Secondary Objectives

1. **Multi-Device Tracking**
   - Display multiple devices on shared map
   - Real-time location updates (30-second intervals)
   - Contact synchronization across devices

2. **Instant Emergency Response**
   - One-tap SOS activation (no hold required)
   - Multi-channel alerts (SMS, Email, Call, Push)
   - Automatic location sharing

3. **Video Evidence Collection**
   - Automatic 10-second segmented recording
   - Dedicated emergency video gallery
   - Secure cloud backup (Supabase)
   - Offline storage with background sync

4. **Offline Reliability**
   - Works without constant network
   - Local data storage (SQLite)
   - Background sync when online
   - Queue-based alert delivery

5. **Contact Management**
   - Easy contact addition/editing
   - Contact grouping (Family, Friends, Emergency Services)
   - Contact verification
   - Auto-sync across devices

6. **Testing & Demo Ready**
   - Unlimited rate limits for testing
   - Multi-device mock demonstration
   - Stable presentation demo mode
   - Clear, professional UI

---

## 📊 Technical Specifications

### GPS Tracking
- **Update Interval:** 30 seconds
- **Accuracy:** Best available (GPS + Network)
- **Battery Impact:** Optimized for long-duration tracking
- **Storage:** Supabase location_updates table

### Video Recording
- **Segment Length:** 10 seconds per file
- **Resolution:** 720p (HD)
- **Format:** MP4 (H.264)
- **Storage:** Supabase Storage + local cache
- **Upload:** Background sync over WiFi

### Alert System
- **SMS:** Plain text, no links, <160 characters
- **Email:** Formatted HTML, detailed info
- **Call:** TTS voice message, <30 seconds
- **Push:** FCM with silent data payload

### Performance Targets
- **SOS Activation:** < 1 second
- **First Alert Send:** < 5 seconds
- **Location Update:** Every 30 seconds
- **Video Upload:** Background (non-blocking)
- **App Launch:** < 2 seconds

---

## 🔄 Development Roadmap

### Phase 1: Pre-Presentation (Current)
- [x] D1 Migration completed
- [x] UI Redesign completed
- [ ] Remove hold-button requirement
- [ ] Update SMS/Email content
- [ ] Configure unlimited rate limits for testing
- [ ] Setup multi-device demo
- [ ] Test video gallery
- [ ] Finalize presentation build

### Phase 2: Post-Presentation (v1.2)
- [ ] Implement video segmentation (10s chunks)
- [ ] Build dedicated video gallery page
- [ ] Add camera selection toggle
- [ ] Optimize offline mode
- [ ] Add background sync manager
- [ ] Implement retry queue for failed alerts

### Phase 3: Production Ready (v2.0)
- [ ] Add rate limiting
- [ ] Implement spam prevention
- [ ] Add video compression
- [ ] Optimize battery usage
- [ ] Add analytics dashboard
- [ ] Multi-language support
- [ ] End-to-end encryption

---

## ✅ Pre-Presentation Checklist

### Technical Setup
- [ ] Install app on multiple test devices
- [ ] Configure Supabase credentials
- [ ] Test simultaneous location tracking
- [ ] Verify SMS/Email content (no links)
- [ ] Test auto-call voice message
- [ ] Disable rate limiting
- [ ] Test offline → online sync
- [ ] Prepare demo data

### Demo Preparation
- [ ] Create demo accounts
- [ ] Add test contacts
- [ ] Practice multi-device scenario
- [ ] Test all alert channels
- [ ] Record video segments
- [ ] Check gallery functionality
- [ ] Prepare backup demo video
- [ ] Test presentation mode

### Content Preparation
- [ ] Presentation slides
- [ ] Demo script
- [ ] Feature highlights
- [ ] Technical architecture diagram
- [ ] Q&A preparation
- [ ] Backup plans

---

## 📝 Key Messages for Presentation

1. **Instant Emergency Response**
   - One-tap activation (no holding)
   - Multi-channel alerts in seconds
   - Works offline with sync

2. **Multi-Device Tracking**
   - All contacts see your location
   - Real-time map updates
   - No link redundancy issues

3. **Video Evidence**
   - Automatic recording
   - Segmented for efficiency
   - Secure cloud backup

4. **Reliable Architecture**
   - Hybrid local + cloud storage
   - Minimal network dependency
   - Background sync when online

5. **User-Friendly Design**
   - Soft pink + coral aesthetic
   - Simple, intuitive interface
   - Accessible for all ages

---

## 🔍 Testing Scenarios for Demo

### Scenario 1: Basic SOS Alert
1. User taps emergency button (no hold)
2. Alert sent via SMS, Email, Call
3. Location shared immediately
4. Video recording starts automatically

### Scenario 2: Multi-Device Tracking
1. Device A activates SOS
2. Device B (contact) receives alert
3. Device B opens map
4. Sees Device A's location updating every 30s
5. Both devices visible on same map

### Scenario 3: Offline → Online Recovery
1. Device in airplane mode
2. User triggers SOS
3. Data stored locally
4. Turn on network
5. All alerts send automatically
6. Videos upload in background

### Scenario 4: Video Gallery Review
1. Open emergency video gallery
2. View segmented videos by alert
3. Play 10-second segments
4. Review timeline of event
5. Share/delete functionality

---

**Document Version:** 1.0  
**Last Updated:** November 2024  
**Status:** Ready for Implementation

