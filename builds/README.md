# PulseCheck Builds

This directory contains release APK builds of the PulseCheck application.

## 📦 Available Builds

### PulseCheck_v1.1_D1.apk
- **Version:** 1.1
- **Release Date:** November 2024
- **Size:** ~60 MB
- **Features:**
  - Cloudflare D1 database integration
  - Updated UI with soft pink + coral design system
  - Multi-channel SOS alerts (SMS, Email, Call, Push, GPS, Video)
  - Live location tracking
  - Video recording with encryption
  - Emergency contact management
  
**Status:** ✅ Production Ready

---

### PulseCheck_v1.1_Presentation.apk (Pending)
- **Version:** 1.1 Presentation Build
- **Target Date:** Before Presentation
- **New Features:**
  - Single-tap SOS (no hold required)
  - Updated SMS/Email content (no redundant links)
  - Multi-device map display
  - 10-second video segmentation
  - Video gallery page
  - Camera toggle (front/rear)
  - Demo mode
  - Offline indicator

**Status:** 🔄 In Development

---

## 📥 Installation Instructions

### Android Device
1. Enable "Install from Unknown Sources" in Settings
2. Download APK to device
3. Open file manager, tap APK
4. Follow installation prompts
5. Grant required permissions

### ADB (Development)
```bash
# Install via ADB
adb install PulseCheck_v1.1_D1.apk

# Install and replace existing
adb install -r PulseCheck_v1.1_D1.apk

# Install on specific device
adb -s <device-id> install PulseCheck_v1.1_D1.apk
```

---

## 🔐 Build Verification

### SHA-256 Checksums

**PulseCheck_v1.1_D1.apk:**
```bash
# Generate checksum
sha256sum PulseCheck_v1.1_D1.apk
```

---

## 📋 Build Notes

### v1.1 - D1 Migration + UI Redesign
**Released:** November 2024

**Major Changes:**
- Migrated from local SQLite to Cloudflare D1 cloud database
- Complete UI redesign with soft pink + coral color palette
- All hardcoded colors replaced with semantic tokens
- Bottom navigation on all main screens
- Improved animations and transitions

**Database:**
- API: `https://pulsecheck-api.pulsecheck-mark.workers.dev`
- D1 Database ID: `4bbb6c23-3994-45f9-abce-9b2fc906f21b`

**Testing:**
- 17/18 API tests passed (94% success rate)
- Build verified on Android 8.0+ devices
- All core features functional

**Known Issues:**
- 1 alert history endpoint needs documentation update
- 25 deprecation warnings (non-critical)

---

## 🚀 Release Process

### Building from Source
```bash
# Clean build
./gradlew clean

# Debug build (unsigned)
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Release build (requires signing)
./gradlew assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

### Moving to Builds Directory
```bash
# Copy and rename
cp app/build/outputs/apk/debug/app-debug.apk builds/PulseCheck_v1.1_D1.apk
```

---

## 📱 System Requirements

### Minimum Requirements
- Android 7.0 (API 24) or higher
- 100 MB free storage
- Location services
- Camera
- Internet connection (for cloud features)

### Recommended
- Android 10.0 (API 29) or higher
- 200 MB free storage
- GPS enabled
- WiFi or mobile data
- Google Play Services

---

## 🔒 Permissions Required

The app requires the following permissions:
- **Location** - GPS tracking during SOS
- **Camera** - Emergency video recording
- **Contacts** - Emergency contact management
- **Phone** - Auto-call feature
- **SMS** - Send emergency text messages
- **Storage** - Save videos and photos
- **Internet** - Cloud sync and push notifications

All permissions are requested at runtime with clear explanations.

---

## 📊 Build Comparison

| Feature | v1.0 | v1.1 |
|---------|------|------|
| Database | SQLite | Cloudflare D1 |
| UI Design | Basic | Redesigned (Pink+Coral) |
| Multi-device sync | ❌ No | ✅ Yes |
| Cloud API | ❌ No | ✅ Yes |
| Color tokens | ❌ Hardcoded | ✅ Semantic |
| Bottom nav | Partial | ✅ All screens |
| APK Size | ~55 MB | ~60 MB |

---

## 🆘 Support

For build issues or installation problems:
1. Check [Troubleshooting Guide](../docs/deployment/DEPLOYMENT.md)
2. Review [API Documentation](../docs/api/API_DOCUMENTATION.md)
3. Contact development team

---

**Build Directory Maintained By:** Development Team  
**Last Updated:** November 2024
