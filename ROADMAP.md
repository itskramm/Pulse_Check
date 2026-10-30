# PulseCheck Development Roadmap

This document outlines planned features and improvements for future versions of PulseCheck.

---

## v1.0 ✅ (Released: October 30, 2026)

**Status:** Production Ready

### Core Features
- [x] Multi-channel SOS alert system (6 parallel jobs)
- [x] SMS + Email + Push notifications
- [x] Auto-call with TTS voice message
- [x] Live GPS tracking (10s updates)
- [x] Video recording (5s segments)
- [x] Live location map for contacts with app
- [x] Contact name resolution
- [x] FCM push notifications
- [x] Dark mode support
- [x] Biometric authentication

---

## v1.1 (Planned: Q1 2027)

**Theme:** Emergency Video Sharing

### Primary Features

#### 1. Contact Video Viewer
- [ ] New `ContactVideoViewerActivity` for emergency contacts
- [ ] Grid layout showing all video segments from SOS event
- [ ] Tap video → download and play
- [ ] Video download progress indicator
- [ ] Cache downloaded videos for offline viewing

#### 2. Secure Video Links
- [ ] Generate signed URLs from Supabase storage (72-hour expiry)
- [ ] `SosSupabaseHelper.generateSignedUrl()` method
- [ ] `SosSupabaseHelper.fetchUserVideos()` for contacts
- [ ] `SosSupabaseHelper.downloadVideo()` with caching
- [ ] Automatic URL refresh before expiry

#### 3. Enhanced Notifications
- [ ] "View Videos" button in SOS notifications
- [ ] Video count badge (e.g., "3 videos available")
- [ ] Notification opens video viewer directly
- [ ] Deep link support: `pulsecheck://videos?uid=<userId>&alert=<alertId>`

#### 4. Video Sharing Controls
- [ ] Row Level Security (RLS) policies in Supabase
- [ ] Only sender + emergency contacts can view
- [ ] Video sharing log tracking
- [ ] Encryption for sensitive videos
- [ ] Manual share/unshare controls

### Technical Improvements
- [ ] Add missing imports (kotlinx.coroutines)
- [ ] Proper error handling for network failures
- [ ] Retry logic for failed downloads
- [ ] Thumbnail generation for video previews
- [ ] Video compression before upload

### UI/UX Enhancements
- [ ] Video player with playback controls
- [ ] Fullscreen video viewing
- [ ] Swipe between video segments
- [ ] Loading states and error messages
- [ ] Empty state when no videos available

---

## v1.2 (Planned: Q2 2027)

**Theme:** Enhanced Safety Features

### New Features

#### 1. Web Dashboard
- [ ] React web app for emergency contacts
- [ ] View live location on web browser
- [ ] Watch video segments online
- [ ] No app installation required
- [ ] Shareable dashboard link

#### 2. Panic Button Widget
- [ ] Android home screen widget
- [ ] One-tap SOS trigger (no 5s hold)
- [ ] Lock screen widget support
- [ ] Quick settings tile

#### 3. Check-In Timer
- [ ] "I'm safe" timer system
- [ ] Auto-alert if no check-in after X hours
- [ ] Configurable intervals (2h, 4h, 8h)
- [ ] Snooze and manual check-in

#### 4. Fall Detection
- [ ] Accelerometer-based fall detection
- [ ] Auto-trigger SOS after detected fall
- [ ] 30-second cancellation window
- [ ] Sensitivity settings

### Multi-Language Support
- [ ] Filipino/Tagalog translation
- [ ] Spanish translation
- [ ] Simplified Chinese translation
- [ ] Language selector in settings

### Performance Improvements
- [ ] Reduce APK size (target: <40 MB)
- [ ] Optimize video compression
- [ ] Faster map loading
- [ ] Battery optimization

---

## v2.0 (Planned: Q3-Q4 2027)

**Theme:** Platform Expansion

### iOS Version
- [ ] Swift/SwiftUI native iOS app
- [ ] Feature parity with Android version
- [ ] iMessage integration
- [ ] Apple Watch support
- [ ] FaceTime emergency calling

### Trusted Circle
- [ ] Create safety circles (family, friends, colleagues)
- [ ] Share location 24/7 within circle
- [ ] See all circle members on one map
- [ ] Group SOS alerts
- [ ] Circle chat feature

### Premium Features
- [ ] 24/7 monitoring service integration
- [ ] Professional emergency response
- [ ] Unlimited cloud video storage
- [ ] Priority customer support
- [ ] Advanced analytics

### Enterprise Features
- [ ] Company-wide deployment
- [ ] Admin dashboard
- [ ] Team safety monitoring
- [ ] Compliance reporting
- [ ] SSO integration

---

## v3.0 (Planned: 2028)

**Theme:** AI & Automation

### AI Features
- [ ] AI voice assistant for hands-free SOS
- [ ] Automatic threat detection (yelling, running, etc.)
- [ ] Predictive safety alerts
- [ ] Smart contact selection based on location
- [ ] Natural language SOS reasons

### Wearable Integration
- [ ] Smartwatch app (Wear OS, Apple Watch)
- [ ] Fitness tracker integration
- [ ] Smart ring support
- [ ] Bluetooth panic button

### Advanced Safety
- [ ] Geofencing with auto-alerts
- [ ] Safe route planning
- [ ] Crime data integration
- [ ] Weather-based safety alerts
- [ ] Travel safety mode

---

## Feature Requests

Want a feature not listed here? Open an issue on GitHub or contact the developer!

---

## Known Issues

### v1.0
- Videos not viewable by contacts in-app (fixed in v1.1)
- Voice message sounds robotic on some devices
- SMS delivery requires active carrier plan
- Location accuracy poor indoors

### Planned Fixes
- Improve TTS voice quality
- Add offline mode for SMS/Email
- Better indoor location tracking
- Optimize battery usage

---

## Contributing

This is a personal project, but feedback is welcome! If you'd like to contribute:
1. Fork the repository
2. Create a feature branch
3. Submit a pull request

Or open an issue with suggestions!

---

**Last Updated:** October 30, 2026  
**Current Version:** v1.0  
**Next Release:** v1.1 (Q1 2027)
