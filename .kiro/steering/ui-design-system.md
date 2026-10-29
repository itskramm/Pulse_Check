---
inclusion: always
---

# Project: PulseCheck — Mobile Safety App UI/UX

## Objective
Recreate the mobile application UI/UX demonstrated in the reference video. Use the video as the primary visual reference. Match its layout, color palette, typography, spacing, rounded components, navigation, and transitions as closely as possible.

Do not create a completely different design. Preserve the original visual identity while improving usability, responsiveness, accessibility, and code quality.

## 1. Visual Design System

### Color Palette
- Primary background: soft blush pink (#F6E0E2 or a visually similar shade).
- Primary accent: vibrant coral red (#F32246 or a visually similar shade).
- Component background: white.
- Primary text: near-black.
- Secondary text: muted gray.
- Map screen: dark navy-blue map styling.
- Use subtle pink gradients on the home screen.
- Maintain sufficient contrast for text and interactive elements.

### Design Language
- Minimalist, friendly, modern mobile interface.
- Rounded input fields, buttons, cards, and navigation elements.
- Smooth transitions and subtle animations.
- Consistent spacing and alignment.
- Heartbeat-themed branding.
- Use Material-style icons or a consistent icon library.
- Avoid unnecessary borders, shadows, and decorative elements.

## 2. Authentication Screens

### Create Account Screen
Reproduce the registration screen with:
- PulseCheck logo and application name at the top.
- Theme toggle icon in the upper-right corner.
- Large bold heading: "Create Account".
- Subtitle: "Set your personal safety profile".
- Full name input field.
- Phone number input with country code.
- Email address input.
- Password input with visibility toggle.
- Password requirement helper text.
- Full-width coral-red "Create Account" button.
- Footer text with a "Log In" link.

Use vertically stacked input fields with small leading icons, white backgrounds, rounded corners, and consistent spacing.

### Login Screen
Include:
- PulseCheck logo and theme toggle.
- Heading: "Welcome back!"
- Subtitle: "Sign in to access your personal safety network".
- Email input.
- Password input with visibility toggle.
- Right-aligned "Forgot password?" link.
- Full-width "Log In" button.
- Secondary "Biometrics Login" button with a fingerprint icon and optional label.
- Footer text with a "Sign up" link.

The login and registration screens should share the same visual design system.

## 3. Home / Emergency Screen

This is the main screen of the application.

### Emergency Contacts
At the top, create a horizontally aligned white rounded container containing:
- Contact profile pictures.
- Contact names beneath the pictures.
- A circular "+3" indicator for additional contacts.

Allow the contacts to be displayed in a horizontally scrollable list when necessary.

### Location Status
Display a small rounded status label above the main emergency control:
"Location sharing: ON"

Use clear visual states for enabled, disabled, and unavailable location sharing.

### Main Emergency Control
Create a large centered circular button featuring:
- White inner background.
- Thick coral-red circular outline.
- Heart-shaped outline containing an ECG heartbeat line.
- Multiple concentric circular borders.
- Subtle pulse animation when idle.
- Smooth press feedback when the user holds the button.

Under the button, display:
"Hold the button down to alert contacts"

The emergency control must be the primary visual focus of the screen.

Implement press-and-hold behavior with clear visual feedback, a configurable hold duration, and an explicit confirmation or cancellation step as appropriate. Connect it to the actual emergency-alert workflow only when that workflow is implemented. Never display a successful alert unless it has genuinely been sent.

## 4. Bottom Navigation Bar

Create a persistent floating white navigation bar positioned near the bottom of the screen.

Include five destinations:
1. Phone / emergency calling.
2. Location / map.
3. Home.
4. Notifications.
5. Profile.

Design requirements:
- Pill-shaped white background.
- Coral-red icons for inactive destinations.
- Dark or contrasting icon for the selected destination.
- Slightly raised circular background behind the active icon.
- Smooth transitions between selected states.
- Consistent positioning across the home, map, notifications, and profile screens.
- Respect mobile safe areas and system navigation insets.

The navigation must work, not just change the icon's appearance.

## 5. Map / Location Screen

Recreate the map screen shown in the reference:
- Dark navy-blue map appearance.
- Road labels and intersections.
- Current-user location marker.
- Relevant location controls.
- Persistent bottom navigation bar.
- Location tab highlighted when active.

Use a legitimate map SDK or map provider if live map functionality is required. Do not fabricate a working map using a static image. If a map service is not configured, provide a clearly identified placeholder rather than claiming live tracking works.

## 6. Notifications Screen

Create a notifications page consistent with the same visual system:
- Soft pink background.
- Notification bell icon in the bottom navigation.
- Clear page title and notification list.
- Rounded white notification cards.
- Read and unread visual states.
- Empty state when there are no notifications.

Use realistic sample data only for development previews.

## 7. Profile Screen

Recreate the profile destination from the video:
- Soft pink background.
- Persistent bottom navigation.
- Profile icon highlighted as the active destination.
- Settings gear icon near the upper-left area, as shown in the reference.

Improve the otherwise empty screen by adding useful profile details and settings only where appropriate, while preserving the original minimalist style.

## 8. Animations and Transitions

Implement polished, lightweight animations:
- Smooth fade or slide transitions between screens.
- Subtle pulse animation for the emergency button.
- Press-down scale and opacity feedback when interacting with the emergency control.
- Smooth active-icon transitions in the bottom navigation.
- Subtle hover or press states for buttons and input fields.
- Smooth map-screen transitions.
- Respect reduced-motion accessibility preferences.

Avoid excessive animations, unnecessary re-renders, layout shifts, and expensive effects that reduce performance on mobile devices.

Animations should use appropriate easing curves and durations. Keep transitions consistent rather than introducing unrelated animation styles.

## 9. Technical and Code Requirements

Before implementing:
1. Inspect the existing project and identify its framework, dependencies, routing, and component structure.
2. Reuse existing code and dependencies where appropriate.
3. Do not rewrite the entire project unnecessarily.
4. Separate reusable UI components from individual screens.
5. Centralize colors, typography, spacing, radii, and animation settings.
6. Implement proper screen navigation and interactive states.
7. Keep forms responsive and validate user input.
8. Handle loading, error, empty, and success states.
9. Avoid hardcoded secrets, fake API responses in production, and nonfunctional controls.
10. Preserve existing application functionality.

### Reusable Components (Android/Kotlin equivalents)
- `PulseCheckHeader` — top bar with logo + settings icon
- `AuthTextField` — rounded input with leading icon
- `PrimaryButton` — full-width coral-red button
- `BiometricLoginButton` — fingerprint button
- `EmergencyContactList` — horizontal scrollable contact carousel
- `LocationStatusBadge` — "Location sharing: ON/OFF" pill
- `EmergencyHoldButton` — pulsing heart SOS circle
- `FloatingBottomNavigation` — pill-shaped 5-tab nav bar
- `MapView` — dark navy MapLibre map
- `NotificationCard` — rounded white notification item
- `ProfileSettingsButton` — settings row item

### Android-Specific Notes
- Package: `com.example.pulsecheck`
- Language: Kotlin
- Min SDK: 24, Target SDK: 35
- Map SDK: MapLibre (`org.maplibre.gl:android-sdk:11.8.2`) with OpenFreeMap liberty style
- Colors defined in `res/values/colors.xml` using semantic tokens
- Dimensions defined in `res/values/dimens.xml` using 8dp grid
- Styles defined in `res/values/styles.xml`
- Animations in `res/anim/` — use AnimationHelper.kt for all view animations
- Navigation handled by `NavHelper.kt`
- Background: `@color/pulse_background` (#FFEEF0)
- Primary accent: `@color/pulse_primary` (#EF5350)
- All hardcoded hex colors are forbidden — use color tokens only

## 10. Quality Assurance

After implementation:
- Compare rendered screens with the reference design.
- Verify layout on different mobile screen sizes (use `match_parent` + `ConstraintLayout`).
- Test registration, login, password visibility, navigation, and form validation.
- Test emergency-button press, hold, release, and cancellation behavior.
- Verify location permissions and sharing status are represented accurately.
- Check animation smoothness — no GPU-intensive effects.
- Test accessibility: touch targets minimum 48dp, text contrast WCAG AA.
- Run `./gradlew assembleDebug` and fix all errors before marking done.

## Final Deliverable

A working, responsive PulseCheck interface that closely matches the reference design. Prioritize:
- Visual fidelity to the soft pink + coral design system
- Consistent reusable components
- Functional navigation (NavHelper.kt)
- Smooth animations (AnimationHelper.kt)
- Maintainable, token-based code
