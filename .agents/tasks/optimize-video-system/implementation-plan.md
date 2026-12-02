# Implementation Plan: Optimize PulseCheck Video System

## Overview
This plan modernizes the PulseCheck video recording, compilation, and upload system using current Android best practices. The work is decomposed into 5 separable features (FEAT-001 through FEAT-005) that will be implemented sequentially by dedicated coder steps in a restructured workflow.

## Task Context
- **Worktree:** c:\Users\Stryder\Documents\pulsecheck\Pulse_Check\.worktrees\optimize-video-system
- **Branch:** optimize/video-system (based on fix/debug-apk-branch)
- **Last commit:** ff53e44 "Fix compilation errors + add video settings button to UI"
- **Current state:** BUILD SUCCESSFUL, all 8 tasks complete, ready for optimization

## Architecture Discovery

### Current Implementation
- **Database:** Raw SQLite with SQLiteOpenHelper (VideoDatabaseHelper, v2 schema, 10 tables)
- **Video Recording:** MediaRecorder + Camera2 API (VideoRecorderHelper) for 5-second segments
- **Upload:** Manual coroutines with OkHttpClient retry logic (CompilationUploader)
- **Architecture:** Activity-centric with 900+ line home.kt containing all business logic
- **Network:** Ktor 2.3.x for API calls, OkHttp for video uploads

### Key Files
- `VideoDatabaseHelper.kt` - 500+ lines SQLite helper with 17 columns in videos table
- `VideoRecorderHelper.kt` - MediaRecorder wrapper with continuous 5-second segments
- `CompilationUploader.kt` - OkHttp uploader with exponential backoff
- `home.kt` - Main activity with SOS logic, video recording, compilation triggers
- `SessionManager.kt` - 5 video settings flags (auto-compilation, auto-upload, auto-send, wifi-only, keep-clips)

## Feature Implementation Order

### FEAT-001: Room Database Migration (High Priority - Data Layer)
**Rationale:** Database is the foundation. Migrate first to establish type-safe data access before other features depend on it.

**Changes:**
- Add Room dependencies (room-runtime, room-ktx, room-compiler with kapt)
- Create VideoEntity (@Entity), VideoDao (@Dao), VideoDatabase (@Database v3)
- Implement MIGRATION_2_3 to preserve all existing video records (CRITICAL)
- Refactor VideoDatabaseHelper to use Room while maintaining API compatibility
- Keep VideoRecord data class for backward compatibility with 50+ call sites

**Verification:**
- Build succeeds with kapt annotation processing
- Database migration preserves all existing records
- Existing videos still appear in gallery after APK upgrade

### FEAT-002: WorkManager Background Uploads (High Priority - Reliability)
**Rationale:** Background upload reliability is critical for emergency video evidence. Must work across app closure and device reboot.

**Changes:**
- Add WorkManager dependency (work-runtime-ktx:2.9.0)
- Create UploadVideoWorker (CoroutineWorker) with exponential backoff
- Create VideoUploadScheduler with WiFi-only constraint support
- Refactor home.kt and RecordVideoActivity.kt to schedule uploads via WorkManager
- Remove manual network checks (now handled by constraints)

**Verification:**
- Uploads queue when offline, execute when online
- WiFi-only setting respected (uploads wait for WiFi)
- Uploads survive app closure and reboot

### FEAT-003: Media3 Video Encoding (Medium Priority - Quality)
**Rationale:** Better compression and quality, but existing MediaRecorder works. Implement after data layer and reliability improvements.

**Changes:**
- Add Media3 dependencies (media3-exoplayer, media3-transformer)
- Refactor VideoRecorderHelper.kt to use Media3 Transformer instead of MediaRecorder
- Maintain 5-second segment duration and all callback interfaces
- Ensure backward compatibility with existing MediaRecorder files

**Verification:**
- 5-second segments still record correctly
- File sizes smaller with same/better quality
- Existing videos still playable
- Compilation works with mixed old/new segments

### FEAT-004: MVVM Architecture (Medium Priority - Maintainability)
**Rationale:** home.kt is 900+ lines. Extract business logic to ViewModel for testability and configuration change handling.

**Changes:**
- Add lifecycle-viewmodel-ktx dependency
- Create HomeViewModel with StateFlow<HomeUiState>
- Move SOS logic, video recording, location tracking to ViewModel
- Refactor home.kt to under 400 lines (UI binding only)
- Preserve SOS state across configuration changes (rotation)

**Verification:**
- home.kt under 400 lines
- SOS countdown survives device rotation
- Video recording continues through rotation
- Contacts still notified after rotation

### FEAT-005: Ktor Optimization + Compose Documentation (Low Priority)
**Rationale:** Existing Ktor works. Optimize configuration for better debugging and reliability. Document Compose migration as future work (do not implement).

**Changes:**
- Add Ktor plugins: HttpRequestRetry, HttpTimeout, Logging
- Configure connection pooling (maxConnectionsCount = 10)
- Add structured logging with request correlation IDs
- Review CompilationUploader OkHttp vs Ktor decision
- Create COMPOSE_MIGRATION.md documenting Phase 2 approach

**Verification:**
- Retry logic visible in logcat with structured logging
- Poor network conditions handled gracefully
- COMPOSE_MIGRATION.md exists with detailed approach

## Critical Requirements

### Database Migration (FEAT-001)
**MUST preserve all existing video records.** Users may have emergency evidence in their database. Data loss is unacceptable.

**Migration Test:**
1. Create test APK with v2 database populated with sample videos
2. Install v3 APK upgrade
3. Verify all videos present in gallery
4. Verify no crashes or errors

### Existing Functionality
**MUST maintain ALL existing features:**
- 5-second video recording during SOS button hold
- Automatic compilation after recording ends
- Cloud upload with retry logic
- 5 video settings in SessionManager (auto-compilation, auto-upload, auto-send, wifi-only, keep-clips)
- Compatibility with existing video files
- Shared gallery access for emergency contacts

### Build Verification
After EACH feature:
- Run `.\\gradlew.bat assembleDebug` from worktree root
- Verify APK generates at `app\build\outputs\apk\debug\app-debug.apk`
- Check logcat for errors during manual testing

## Dependencies Added

### FEAT-001 (Room)
```gradle
implementation("androidx.room:room-runtime:2.6.1")
implementation("androidx.room:room-ktx:2.6.1")
kapt("androidx.room:room-compiler:2.6.1")
```

### FEAT-002 (WorkManager)
```gradle
implementation("androidx.work:work-runtime-ktx:2.9.0")
```

### FEAT-003 (Media3)
```gradle
implementation("androidx.media3:media3-exoplayer:1.2.1")
implementation("androidx.media3:media3-transformer:1.2.1")
```

### FEAT-004 (ViewModel)
```gradle
// May already exist - verify versions
implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
```

## Manual Testing Protocol

### After FEAT-001 (Room)
1. Install APK on device with existing videos
2. Open SharedGalleryActivity
3. Verify all videos appear
4. Record new 5-second segment
5. Verify new video appears in gallery

### After FEAT-002 (WorkManager)
1. Enable "WiFi only" setting
2. Trigger SOS with cellular connection
3. Verify upload queued (toast notification)
4. Connect to WiFi
5. Check logcat for upload completion

### After FEAT-003 (Media3)
1. Record 15-second SOS (3 segments)
2. Compare file sizes to previous MediaRecorder files
3. Verify quality by playing in gallery
4. Trigger compilation
5. Verify compilation merges all segments

### After FEAT-004 (MVVM)
1. Hold SOS button (countdown starts)
2. Rotate device during countdown
3. Verify countdown continues
4. Release after rotation
5. Verify contacts notified correctly

### After FEAT-005 (Ktor)
1. Trigger upload
2. Check logcat for structured logs with request IDs
3. Disable WiFi mid-upload
4. Verify retry attempts logged
5. Re-enable WiFi
6. Verify upload completes

## Jetpack Compose Migration (Future - Phase 2)

**NOT IMPLEMENTED in this task.** FEAT-005 creates COMPOSE_MIGRATION.md documenting the approach:
- 40+ XML layouts need conversion
- Start with HomeScreen composable
- Estimate 2-3 weeks effort
- Do after current optimizations are tested and stable

## Digest

### VideoDatabaseHelper.kt
**Block to change:** Entire class (lines 1-700+), migrate from SQLiteOpenHelper to Room  
**Test coverage:** No unit tests exist yet  
**Verified:** Build succeeds with `.\gradlew.bat assembleDebug`, APK generates at app\build\outputs\apk\debug\app-debug.apk

### VideoRecorderHelper.kt
**Block to change:** setupMediaRecorder (lines 100-120), startRecordingSession (lines 200-250), cleanup (lines 300-320)  
**Test coverage:** No unit tests exist yet  
**Verified:** Build succeeds, manual test: 5-second recording works via SOS button hold

### CompilationUploader.kt
**Block to change:** uploadWithRetry (lines 50-80), entire file refactored for WorkManager integration  
**Test coverage:** No unit tests exist yet  
**Verified:** Build succeeds, manual test: compilation uploads after SOS recording ends

### home.kt
**Block to change:** dispatchSOS (lines 300-400), startContinuousVideoRecording (lines 800-850), triggerAutomaticCompilation (lines 900-1000)  
**Test coverage:** No unit tests exist yet  
**Verified:** Build succeeds, manual test: SOS button triggers all 6 emergency jobs

### RecordVideoActivity.kt
**Block to change:** startCamera (lines 50-100), uploadToGallery (lines 150-180)  
**Test coverage:** No unit tests exist yet  
**Verified:** Build succeeds, manual test: separate video recording activity works

## Notes
- No test framework configured yet - all verification is manual APK testing
- Windows environment requires `.\gradlew.bat` not `./gradlew`
- Worktree is at c:\Users\Stryder\Documents\pulsecheck\Pulse_Check\.worktrees\optimize-video-system
- Do not modify main repository
- Current minSdk 24, targetSdk 35 must remain unchanged
- All 5 SessionManager video settings must continue working
