# Jetpack Compose Migration Plan - Phase 2

**Status**: Planned for future implementation  
**Type**: chore (documentation only)  
**Current Phase**: Phase 1 (Optimization) - Testing and stability required before UI migration  

---

## Overview

This document outlines the approach for migrating PulseCheck's XML-based UI to Jetpack Compose. The migration will occur in **Phase 2**, after current video system optimizations are tested and stable.

## Why Jetpack Compose?

### Benefits
- **Modern declarative UI**: Easier to maintain and reason about
- **Less boilerplate**: No findViewById, ViewBinding, or DataBinding needed
- **Better state management**: Built-in state hoisting and recomposition
- **Material Design 3**: Native support for latest design guidelines
- **Easier testing**: Compose UI tests are more reliable than Espresso
- **Better performance**: Optimized recomposition and reduced overdraw
- **Kotlin-first**: Seamless integration with Kotlin coroutines and flows

### Current State
- **~40+ XML layouts** including activity_home.xml, fragment_gallery.xml, activity_settings.xml, etc.
- Complex nested layouts with ConstraintLayout, RecyclerView, ViewPager2
- Custom views and animations that need Compose equivalents
- Heavy reliance on fragments for navigation

---

## Migration Strategy: Incremental Bottom-Up Approach

### Phase 2.1: Setup and Simple Screens (1-2 weeks)
**Goal**: Establish Compose infrastructure and migrate simple screens

#### Tasks:
1. **Add Compose dependencies** (build.gradle.kts):
   ```kotlin
   implementation("androidx.compose.ui:ui:1.6.0")
   implementation("androidx.compose.material3:material3:1.2.0")
   implementation("androidx.compose.ui:ui-tooling-preview:1.6.0")
   implementation("androidx.activity:activity-compose:1.8.2")
   implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
   implementation("androidx.navigation:navigation-compose:2.7.6")
   debugImplementation("androidx.compose.ui:ui-tooling:1.6.0")
   ```

2. **Enable Compose** in android block:
   ```kotlin
   buildFeatures {
       compose = true
   }
   composeOptions {
       kotlinCompilerExtensionVersion = "1.5.8"
   }
   ```

3. **Create theme and design system**:
   - `ui/theme/Color.kt` - Define PulseCheck color palette
   - `ui/theme/Type.kt` - Typography definitions
   - `ui/theme/Theme.kt` - Material3 theme setup
   - Match existing colors and styles from `res/values/colors.xml` and `styles.xml`

4. **Migrate simple screens first** (low complexity, minimal state):
   - `AboutActivity` → `AboutScreen` composable
   - `PrivacyPolicyActivity` → `PrivacyPolicyScreen` composable
   - Splash screen (if exists)

5. **Create reusable components**:
   - `PulseCheckButton` - Custom button matching current design
   - `PulseCheckTextField` - Text input with validation
   - `LoadingIndicator` - Consistent loading UI
   - `ErrorMessage` - Error display component

---

### Phase 2.2: Settings Screen (1 week)
**Goal**: Migrate settings with preferences and toggles

#### Tasks:
1. **Create SettingsScreen composable**:
   - Convert `activity_settings.xml` to Compose
   - Use `LazyColumn` for scrollable settings list
   - Implement switches, sliders, and preference items

2. **State management**:
   - Create `SettingsViewModel` (if not exists)
   - Use `collectAsState()` for reactive updates
   - Integrate with existing `SessionManager` for persistence

3. **Components to build**:
   - `SettingsSection` - Section header with divider
   - `SwitchPreference` - Toggle with label and description
   - `SliderPreference` - For video duration, quality settings
   - `ListPreference` - Dropdown selection (e.g., upload quality)

---

### Phase 2.3: Gallery/Video List (2 weeks)
**Goal**: Migrate video listing with RecyclerView equivalent

#### Tasks:
1. **Create GalleryScreen composable**:
   - Convert `fragment_gallery.xml` to Compose
   - Use `LazyVerticalGrid` for video thumbnails
   - Implement item click handling

2. **Video item composable**:
   - `VideoCard` - Display thumbnail, duration, date
   - Glide/Coil integration for thumbnail loading:
     ```kotlin
     implementation("io.coil-kt:coil-compose:2.5.0")
     ```
   - Selection mode for batch operations (delete, share)

3. **State management**:
   - Create `GalleryViewModel` (or adapt existing)
   - Handle pagination if large video lists
   - Implement search/filter functionality

4. **Navigation**:
   - Set up Navigation Compose graph
   - Define destinations and arguments
   - Handle back stack properly

---

### Phase 2.4: Home Screen (3-4 weeks) ⚠️ MOST COMPLEX
**Goal**: Migrate main activity with SOS button and camera preview

#### Challenges:
- `activity_home.xml` is **900+ lines** of Kotlin in `home.kt`
- Real-time camera preview integration
- SOS button with animation and haptic feedback
- Location tracking and map display
- Notification permissions and settings
- Complex state machine (idle → recording → uploading → sharing)

#### Tasks:
1. **Break down into sub-screens**:
   - `HomeScreen` - Main composable orchestrator
   - `CameraPreviewComposable` - AndroidView wrapper for Camera2/CameraX
   - `SosButton` - Animated emergency button with ripple effect
   - `LocationDisplay` - Current location with MapLibre integration
   - `SessionStatus` - Recording status indicator

2. **Camera integration**:
   - Use `AndroidView` to embed existing Camera2/CameraX view:
     ```kotlin
     @Composable
     fun CameraPreview(
         modifier: Modifier = Modifier,
         onCameraReady: (PreviewView) -> Unit
     ) {
         AndroidView(
             factory = { context ->
                 PreviewView(context).apply {
                     onCameraReady(this)
                 }
             },
             modifier = modifier
         )
     }
     ```
   - Keep existing `VideoRecorderHelper` logic unchanged
   - Bridge Camera2 callbacks to Compose state

3. **State management** (critical):
   - Create comprehensive `HomeViewModel`
   - States: `Idle`, `Recording`, `Processing`, `Uploading`, `Sharing`
   - Use `StateFlow` for reactive UI updates
   - Handle lifecycle events (pause/resume recording)

4. **Permissions handling**:
   - Use `accompanist-permissions` library:
     ```kotlin
     implementation("com.google.accompanist:accompanist-permissions:0.34.0")
     ```
   - Request camera, location, notifications at appropriate times

5. **Animation**:
   - SOS button pulse animation with `animateFloatAsState`
   - Recording indicator with `rememberInfiniteTransition`
   - Smooth state transitions

---

### Phase 2.5: Remaining Screens (2-3 weeks)
**Goal**: Complete migration of all remaining activities

#### Screens to migrate:
- `LoginActivity` → `LoginScreen`
- `SignupActivity` → `SignupScreen`
- `ContactsActivity` → `ContactsScreen` (with LazyColumn)
- `VideoPlayerActivity` → `VideoPlayerScreen` (ExoPlayer in Compose)
- `RecordVideoActivity` → May be absorbed into HomeScreen refactor

#### Tasks:
1. Convert each activity to composable screen
2. Update navigation graph with all destinations
3. Test deep linking and back navigation
4. Ensure all features work (forms, validation, API calls)

---

### Phase 2.6: Testing and Refinement (1-2 weeks)
**Goal**: Ensure feature parity and stability

#### Tasks:
1. **Compose UI tests**:
   ```kotlin
   androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.6.0")
   ```
   - Write tests for critical user flows (SOS trigger, video upload, login)
   - Test state changes and navigation
   - Verify accessibility (TalkBack support)

2. **Performance testing**:
   - Profile recomposition counts
   - Optimize list scrolling performance
   - Check memory usage vs. XML version

3. **Bug fixes**:
   - Address layout issues on different screen sizes
   - Fix any navigation edge cases
   - Ensure proper state restoration

4. **Remove XML files**:
   - Once Compose is stable, delete old XML layouts
   - Remove ViewBinding/DataBinding dependencies
   - Clean up legacy UI code

---

## Estimated Effort

| Phase | Duration | Complexity |
|-------|----------|------------|
| 2.1 - Setup & Simple Screens | 1-2 weeks | Low |
| 2.2 - Settings Screen | 1 week | Medium |
| 2.3 - Gallery/Video List | 2 weeks | Medium |
| 2.4 - Home Screen | 3-4 weeks | **High** |
| 2.5 - Remaining Screens | 2-3 weeks | Medium |
| 2.6 - Testing & Refinement | 1-2 weeks | Medium |
| **Total** | **10-14 weeks** | - |

---

## Migration Checklist

### Prerequisites ✅
- [ ] Phase 1 optimizations tested and stable
- [ ] No critical bugs in video recording/upload
- [ ] User acceptance testing passed for current features
- [ ] Backup branch created before starting Compose work

### During Migration
- [ ] Compose dependencies added to build.gradle.kts
- [ ] Material3 theme matches existing design
- [ ] All screens migrated to composables
- [ ] Navigation Compose integrated
- [ ] ViewModels use StateFlow/State for Compose
- [ ] Camera preview working in Compose
- [ ] All features tested in Compose version

### Post-Migration
- [ ] XML layouts removed
- [ ] Legacy UI code cleaned up
- [ ] Performance benchmarks meet targets
- [ ] No regressions in functionality
- [ ] User documentation updated
- [ ] APK size checked (Compose adds ~5-7MB)

---

## Risks and Mitigations

### Risk 1: Camera Preview Issues
- **Risk**: Camera2/CameraX may not integrate smoothly with Compose
- **Mitigation**: Use `AndroidView` wrapper to embed existing preview. Test on multiple devices early.

### Risk 2: Performance Degradation
- **Risk**: Compose recomposition could impact recording performance
- **Mitigation**: Profile early, use `remember`, `derivedStateOf`, and `key` properly. Keep camera logic in separate layer.

### Risk 3: Increased APK Size
- **Risk**: Compose adds ~5-7MB to APK size
- **Mitigation**: Enable R8 shrinking, use ProGuard rules, consider dynamic delivery for older devices.

### Risk 4: Learning Curve
- **Risk**: Team needs time to learn Compose paradigm
- **Mitigation**: Start with simple screens, do code reviews, reference official samples and documentation.

### Risk 5: Regression Bugs
- **Risk**: New UI framework could introduce unexpected issues
- **Mitigation**: Thorough testing, gradual rollout (beta track), keep XML version in git history for rollback.

---

## Success Criteria

✅ **Phase 2 is complete when:**
1. All screens migrated to Compose with feature parity
2. No XML layouts remain in `res/layout/` (except legacy widgets if needed)
3. All manual tests pass (SOS trigger, video recording, upload, sharing)
4. Performance metrics meet or exceed XML version
5. APK size increase is acceptable (<10MB)
6. No critical bugs reported in beta testing
7. Code is cleaner and more maintainable than XML version

---

## References

- [Jetpack Compose Documentation](https://developer.android.com/jetpack/compose)
- [Compose Migration Guide](https://developer.android.com/jetpack/compose/migrate)
- [Material Design 3 in Compose](https://developer.android.com/jetpack/compose/designsystems/material3)
- [Camera in Compose (AndroidView)](https://developer.android.com/jetpack/compose/migrate/interoperability-apis/views-in-compose)
- [Navigation Compose](https://developer.android.com/jetpack/compose/navigation)
- [State Management in Compose](https://developer.android.com/jetpack/compose/state)

---

**Next Steps**: Complete Phase 1 optimizations and testing before starting Compose migration. This document will be refined as we approach Phase 2 implementation.
