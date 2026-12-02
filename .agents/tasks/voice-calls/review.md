# Code Review: Automated Voice Calls for SOS Emergency Alerts

## Review Summary
**Verdict**: CHANGES_REQUESTED  
**Date**: 2026-12-03  
**Commit Reviewed**: 50652fc

---

## Task Requirements Verification

### ✅ Requirement 1: Request CALL_PHONE permission at runtime
**Status**: APPROVED  
**Location**: `app/src/main/kotlin/com/example/pulsecheck/home.kt:308-309`

**Verification**:
- ✅ CALL_PHONE permission added to requestPermissionsIfNeeded() (line 308)
- ✅ READ_PHONE_STATE permission added (line 309)
- ✅ Both declared in AndroidManifest.xml (lines 11-12)
- ✅ Requested together with other runtime permissions
- ✅ Permission checks present before call initiation (HomeViewModel.kt:195-203)

---

### ✅ Requirement 2: Integrate call initiation into dispatchSOS() as Job 5
**Status**: APPROVED  
**Location**: `app/src/main/kotlin/com/example/pulsecheck/HomeViewModel.kt:367-390`

**Verification**:
- ✅ Job 5 added after Job 4 (locationPushJob) in dispatchSOS()
- ✅ Launches in viewModelScope with Dispatchers.IO
- ✅ Cancels previous callJob before starting new one (line 368)
- ✅ Logs start and completion of call sequence (lines 372, 388)
- ✅ Proper job reference stored in class field (line 72)

---

### ✅ Requirement 3: Monitor call state and play TTS message when call connects
**Status**: IMPLEMENTED WITH BLOCKERS  
**Location**: `app/src/main/kotlin/com/example/pulsecheck/HomeViewModel.kt:214-237`

**Verification**:
- ✅ PhoneStateListener implemented to monitor call state
- ✅ Handles IDLE, RINGING, and OFFHOOK states (lines 216-236)
- ✅ Plays TTS message when OFFHOOK detected (line 226)
- ✅ Uses 2-second delay for call stabilization (line 227)
- ❌ **BLOCKER**: PhoneStateListener not unregistered in failure cases (see Blocker 1)
- ❌ **BLOCKER**: Listener fires for ALL calls, not just SOS calls (see Blocker 3)

---

### ✅ Requirement 4: Handle sequential calling with delays between contacts
**Status**: IMPLEMENTED WITH BLOCKERS  
**Location**: `app/src/main/kotlin/com/example/pulsecheck/HomeViewModel.kt:367-390`

**Verification**:
- ✅ 2-second delay before starting call sequence (line 371)
- ✅ Loops through all contacts (line 374)
- ✅ 30-second delay between calls (line 379)
- ✅ Skips contacts without phone numbers (lines 375, 382-383)
- ✅ Error handling with try-catch per contact (lines 376-384)
- ❌ **BLOCKER**: Calls overlap if contact answers (see Blocker 5)

---

### ✅ Requirement 5: Use existing SosCallHandler.kt for TTS functionality
**Status**: APPROVED  
**Location**: `app/src/main/kotlin/com/example/pulsecheck/HomeViewModel.kt:211`

**Verification**:
- ✅ SosCallHandler instantiated with correct parameters (userName, locationText)
- ✅ playEmergencyMessage() called when call connects (line 226)
- ✅ shutdown() called after 30 seconds (line 232)
- ✅ SosCallHandler.kt properly implements TTS (reviewed separately)
- ❌ **BLOCKER**: Multiple SosCallHandler instances created without cleanup (see Blocker 2)
- ❌ **BLOCKER**: TTS may not be ready when playEmergencyMessage() called (see Blocker 6)

---

## Build Verification
**Status**: SUCCESS (per commit message)
- Build command: `gradlew.bat assembleDebug`
- Result: SUCCESS in 27s
- 40 tasks: 11 executed, 29 up-to-date
- Warnings: PhoneStateListener deprecation (acceptable for API 24+ compatibility)
- No compilation errors

---

## Blockers Found

### BLOCKER 1: Resource Leak - PhoneStateListener Not Unregistered
**Severity**: HIGH  
**Category**: resource_management  
**File**: `app/src/main/kotlin/com/example/pulsecheck/HomeViewModel.kt:242, 214-237`

**Issue**:
The `phoneStateListener` is registered at line 242 but only unregistered in the OFFHOOK state after 30 seconds (line 233). It is **never unregistered** if:
- Call fails to connect (exception thrown)
- Contact doesn't answer (stays in RINGING then IDLE)
- Call goes to voicemail
- Phone number is invalid

Code evidence:
```kotlin
// Line 242: Listener registered
telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)

// Line 244-249: Call placed, but no cleanup if it fails
val callIntent = Intent(Intent.ACTION_CALL).apply {
    data = Uri.parse("tel:$phoneNumber")
    flags = Intent.FLAG_ACTIVITY_NEW_TASK
}
context.startActivity(callIntent)

// Lines 254-257: Exception handler doesn't unregister listener
} catch (e: SecurityException) {
    Log.e("SOS_CALL", "Permission denied for call to ${contact.getName()}", e)
} catch (e: Exception) {
    Log.e("SOS_CALL", "Failed to initiate call to ${contact.getName()}", e)
}
// No cleanup here - listener still active!
```

**User-visible consequence**:
- Memory leak accumulating with each failed call attempt
- Multiple listeners fire simultaneously on subsequent calls
- TTS messages play multiple times or at incorrect times
- Battery drain from active telephony listeners
- Potential app crash after many failed SOS calls during emergency

**Correction**:
Store listener reference and ensure cleanup in all code paths:
```kotlin
val phoneStateListener = object : PhoneStateListener() {
    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
        when (state) {
            TelephonyManager.CALL_STATE_IDLE -> {
                Log.d("SOS_CALL", "Call ended or failed")
                // Cleanup when call ends
                Handler(Looper.getMainLooper()).postDelayed({
                    telephonyManager.listen(this, PhoneStateListener.LISTEN_NONE)
                    callHandler.shutdown()
                }, 1000)
            }
            // ... other states
        }
    }
}

try {
    telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
    
    // Safety timeout to unregister if call never connects
    Handler(Looper.getMainLooper()).postDelayed({
        telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
        callHandler.shutdown()
        Log.d("SOS_CALL", "Call timeout - listener unregistered")
    }, 60000)
    
    // Place call...
} catch (e: Exception) {
    // Ensure cleanup on failure
    telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
    callHandler.shutdown()
    throw e
}
```

---

### BLOCKER 2: Multiple SosCallHandler Instances Without Cleanup
**Severity**: HIGH  
**Category**: resource_management  
**File**: `app/src/main/kotlin/com/example/pulsecheck/HomeViewModel.kt:211`

**Issue**:
A new `SosCallHandler` is created for each contact (line 211), but previous instances are never cleaned up before the next call. Each handler:
- Initializes TextToSpeech (heavy system resource)
- Allocates AudioManager
- Consumes memory and system resources

Code evidence:
```kotlin
// Line 374-379: Loop creates multiple handlers
contacts.forEach { contact ->
    if (contact.getNumber().isNotBlank()) {
        try {
            withContext(Dispatchers.Main) {
                // Line 211: New handler created each iteration
                val callHandler = SosCallHandler(context, userName, locationText)
                // ... handler used but never stored or cleaned up
            }
            kotlinx.coroutines.delay(30000) // Next iteration starts, old handler still exists
```

The previous handler's TTS and audio resources remain active during the 30-second delay and subsequent calls.

**User-visible consequence**:
- Memory exhaustion after several calls
- TTS initialization failures: "maximum instances exceeded"
- Audio routing conflicts between multiple handlers
- App slowdown or crash during emergency
- Excessive battery drain during critical SOS situation
- May prevent later calls from working properly

**Correction**:
Store handler reference at class level and ensure cleanup:
```kotlin
class HomeViewModel(...) {
    private var currentCallHandler: SosCallHandler? = null
    
    private suspend fun initiateAutomatedCall(...) {
        // Clean up previous handler first
        currentCallHandler?.shutdown()
        currentCallHandler = null
        
        val callHandler = SosCallHandler(context, userName, locationText)
        currentCallHandler = callHandler
        
        // ... rest of implementation
    }
    
    // Also cleanup in cancelCountdown():
    fun cancelCountdown() {
        // ... existing code
        currentCallHandler?.shutdown()
        currentCallHandler = null
    }
}
```

---

### BLOCKER 3: Call State Listener Fires for ALL Calls
**Severity**: HIGH  
**Category**: correctness  
**File**: `app/src/main/kotlin/com/example/pulsecheck/HomeViewModel.kt:215`

**Issue**:
The `PhoneStateListener.onCallStateChanged()` callback receives a nullable/empty `phoneNumber` parameter and **does not filter** which call triggered it. The listener will fire for:
- The intended SOS emergency call
- ANY other incoming call the user receives
- ANY outgoing call the user makes
- System background calls

Code evidence:
```kotlin
// Line 215: phoneNumber parameter is ignored
override fun onCallStateChanged(state: Int, phoneNumber: String?) {
    when (state) {
        // No validation of phoneNumber
        TelephonyManager.CALL_STATE_OFFHOOK -> {
            // This fires for ANY call that connects, not just our SOS call!
            callHandler.playEmergencyMessage()
        }
    }
}
```

Scenario: User triggers SOS, automated calls start. During the 30-second wait between calls, user's spouse calls them back. The OFFHOOK state fires, and the emergency TTS message plays to the spouse instead of (or in addition to) the intended emergency contact.

**User-visible consequence**:
- Emergency message plays to wrong recipients
- User's personal calls disrupted by robot voice during emergency
- Confusion and potential embarrassment 
- Intended emergency contacts may not receive proper alert
- Privacy breach (location information shared with wrong person)
- Breaks trust in emergency system

**Correction**:
Android's PhoneStateListener API limitations make this difficult to solve perfectly. Options:

1. **Track expected call with flag**:
```kotlin
private var expectingCallConnection = false

// Before placing call:
expectingCallConnection = true
Handler(Looper.getMainLooper()).postDelayed({
    expectingCallConnection = false
}, 10000) // Expire after 10 seconds

// In listener:
override fun onCallStateChanged(state: Int, phoneNumber: String?) {
    if (state == TelephonyManager.CALL_STATE_OFFHOOK && expectingCallConnection) {
        expectingCallConnection = false
        callHandler.playEmergencyMessage()
    }
}
```

2. **Use TelecomManager API** (Android 10+) for better call tracking
3. **Document this limitation** and advise users not to answer incoming calls during SOS

---

### BLOCKER 4: No Call Termination Mechanism
**Severity**: MEDIUM  
**Category**: functionality  
**File**: `app/src/main/kotlin/com/example/pulsecheck/HomeViewModel.kt:244-249`

**Issue**:
The implementation places calls and plays TTS messages, but **has no way to end the call programmatically**. After calling `callHandler.shutdown()` at line 232, the voice call remains active. The user must manually hang up each call.

Code evidence:
```kotlin
// Line 231-234: Shutdown called but call not terminated
Handler(Looper.getMainLooper()).postDelayed({
    callHandler.shutdown()  // Only shuts down TTS, not the call
    telephonyManager.listen(this, PhoneStateListener.LISTEN_NONE)
    Log.d("SOS_CALL", "Call handler shutdown")
}, 30000)
// Call remains active after this point
```

Sequential call flow with 5 contacts:
1. Call Contact 1 → connects → plays message → 30s elapses → handler shutdown → **call still active**
2. Try to call Contact 2 → **FAILS: phone line busy**
3. Contacts 3-5 never called

**User-visible consequence**:
- User must manually hang up each of 5+ emergency calls
- If user is incapacitated, calls stay connected indefinitely
- Phone line blocked, preventing incoming calls from helpers/emergency services
- Excessive call charges during emergency situation
- Sequential calling fails (phone busy) after first answered call
- Only first contact receives call, defeating multi-contact safety design

**Correction**:
Android does not allow apps to end calls programmatically without system privileges. Options:

1. **Document limitation prominently**:
```kotlin
/**
 * IMPORTANT: Calls are NOT automatically terminated. User must hang up each call manually.
 * If user is incapacitated, calls will remain active, blocking the phone line.
 * Consider using shorter TTS messages to encourage contacts to hang up quickly.
 */
```

2. **Use accessibility services** (requires BIND_ACCESSIBILITY_SERVICE permission and user setup)
3. **Shorten TTS message** and hope contacts hang up quickly
4. **Re-evaluate approach**: Consider using CallScreeningService or prioritize SMS/push notifications over voice calls

---

### BLOCKER 5: Sequential Calls Block on First Connected Call
**Severity**: MEDIUM  
**Category**: correctness  
**File**: `app/src/main/kotlin/com/example/pulsecheck/HomeViewModel.kt:378-379`

**Issue**:
The code waits 30 seconds **after initiating** each call, not after the call ends. If a contact answers and stays on the line, the next call is attempted while the first call is still active, causing a "line busy" failure.

Code evidence:
```kotlin
// Lines 374-380: Delay happens after initiation, not after call completion
contacts.forEach { contact ->
    if (contact.getNumber().isNotBlank()) {
        try {
            withContext(Dispatchers.Main) {
                initiateAutomatedCall(context, contact, userName, locText)
            }
            kotlinx.coroutines.delay(30000) // Delay starts immediately after call placed
            // But call is still active! Next iteration will fail.
        }
    }
}
```

Timeline:
- T=0s: Call Contact 1
- T=2s: Contact 1 answers, TTS plays (30s duration)
- T=30s: Delay complete, attempt to call Contact 2
- **Call fails: "line busy"** (Contact 1 still connected)
- Contacts 2-5 all fail with "line busy"

**User-visible consequence**:
- Only first emergency contact receives call if they answer
- Remaining contacts never called
- Incomplete emergency notification reduces safety
- False sense of security (logs show "calls completed" but most failed)
- Defeats purpose of multiple emergency contacts
- Contact 1 may not be able to help, but Contacts 2-5 never reached

**Correction**:
Track call completion state and wait until call actually ends:

```kotlin
private data class CallCompletionTracker(
    var isComplete: Boolean = false
)

private suspend fun initiateAutomatedCall(
    context: Context,
    contact: contact,
    userName: String,
    locationText: String,
    completionTracker: CallCompletionTracker
) {
    // ... existing code ...
    
    val phoneStateListener = object : PhoneStateListener() {
        override fun onCallStateChanged(state: Int, phoneNumber: String?) {
            when (state) {
                TelephonyManager.CALL_STATE_IDLE -> {
                    if (wasConnected) {
                        completionTracker.isComplete = true
                        // cleanup...
                    }
                }
                // ... other states
            }
        }
    }
}

// In Job 5:
contacts.forEach { contact ->
    if (contact.getNumber().isNotBlank()) {
        val tracker = CallCompletionTracker()
        withContext(Dispatchers.Main) {
            initiateAutomatedCall(context, contact, userName, locText, tracker)
        }
        
        // Wait for call to actually complete (with timeout)
        var elapsed = 0L
        while (!tracker.isComplete && elapsed < 60000) {
            kotlinx.coroutines.delay(1000)
            elapsed += 1000
        }
        
        // Brief delay between calls
        kotlinx.coroutines.delay(5000)
    }
}
```

Alternatively, given BLOCKER 4 (no call termination), document that only one contact can be called per SOS and prioritize the primary contact.

---

### BLOCKER 6: TTS Not Ready Before Use
**Severity**: MEDIUM  
**Category**: error_handling  
**File**: `app/src/main/kotlin/com/example/pulsecheck/SosCallHandler.kt:51-56`

**Issue**:
TextToSpeech initialization is asynchronous (SosCallHandler.kt:35-46), but `playEmergencyMessage()` can be called only 2 seconds after OFFHOOK (HomeViewModel.kt:226-227). On slow devices or during resource constraints (common in emergency situations), TTS may not initialize within 2 seconds.

Code evidence from SosCallHandler.kt:
```kotlin
// Line 35: TTS init is async
tts = TextToSpeech(context) { status ->
    if (status == TextToSpeech.SUCCESS) {
        // ... setup
        isReady = true
        Log.d("SosCallHandler", "TTS initialized successfully")
    }
}

// Line 51: playEmergencyMessage() checks but only logs warning
fun playEmergencyMessage() {
    if (!isReady) {
        Log.w("SosCallHandler", "TTS not ready yet")
        return  // Silently fails!
    }
    // ... play message
}
```

From HomeViewModel.kt:
```kotlin
// Line 226: Called only 2 seconds after OFFHOOK
Handler(Looper.getMainLooper()).postDelayed({
    callHandler.playEmergencyMessage()  // May fail silently if TTS not ready
}, 2000)
```

**User-visible consequence**:
- No voice message plays to emergency contact
- Contact answers phone to silence, may hang up thinking it's a pocket dial
- Failed emergency notification without any error indication
- No retry mechanism or fallback
- Emergency contact unaware of situation
- Critical safety feature fails silently

**Correction**:
Implement retry logic with timeout:

```kotlin
// In SosCallHandler.kt:
fun playEmergencyMessage(retriesRemaining: Int = 5) {
    if (!isReady) {
        if (retriesRemaining > 0) {
            Log.w("SosCallHandler", "TTS not ready, retrying... ($retriesRemaining attempts left)")
            Handler(Looper.getMainLooper()).postDelayed({
                playEmergencyMessage(retriesRemaining - 1)
            }, 1000)
        } else {
            Log.e("SosCallHandler", "TTS failed to initialize - no message played!")
            // Could play a tone or beep as fallback
        }
        return
    }
    // ... play message
}
```

Or pre-initialize TTS in HomeViewModel onCreate/init and reuse:
```kotlin
class HomeViewModel(...) {
    private val sosCallHandler: SosCallHandler by lazy {
        SosCallHandler(getApplication(), "", "").apply {
            // Pre-initialize TTS
        }
    }
}
```

---

## Additional Concerns (Not Blockers)

### Warning 1: Deprecated PhoneStateListener API
**Severity**: LOW  
**File**: `app/src/main/kotlin/com/example/pulsecheck/HomeViewModel.kt:14, 214`

PhoneStateListener is deprecated in Android API 31 (Android 12) in favor of `TelephonyCallback`. The current implementation works but should be updated for future compatibility.

**Recommendation**: Add a TODO comment and plan to migrate:
```kotlin
// TODO: Migrate to TelephonyCallback for Android 12+ (API 31+)
// Current PhoneStateListener deprecated but still functional for API 24-30
```

---

### Warning 2: No Explicit TTS Language Validation
**Severity**: LOW  
**File**: `app/src/main/kotlin/com/example/pulsecheck/SosCallHandler.kt:39`

TTS is set to `Locale.US` without checking if that language pack is available on the device. If unavailable, TTS may fail or use a different language.

**Recommendation**:
```kotlin
val result = tts?.setLanguage(Locale.US)
if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
    Log.w("SosCallHandler", "US English TTS not available, using default")
    tts?.language = Locale.getDefault()
}
```

---

## Summary

### Requirements Met
- ✅ 5/5 task requirements implemented
- ✅ Build successful (27s, no compilation errors)
- ✅ Permissions properly requested and checked
- ✅ Integration points correct (Job 5 after Job 4)
- ✅ TTS integration with SosCallHandler

### Blockers Found
- **6 MEDIUM-HIGH severity blockers** that prevent approval
- **3 HIGH severity** (resource leaks, correctness issues)
- **3 MEDIUM severity** (functionality gaps)

### Critical Issues
1. PhoneStateListener resource leak (memory/battery drain)
2. Multiple TTS instances without cleanup (resource exhaustion)
3. Call state listener fires for wrong calls (correctness/privacy)
4. No call termination (feature incompleteness)
5. Sequential calls fail after first connection (feature broken)
6. TTS may not be ready when needed (silent failure)

### Recommendation
**CHANGES_REQUESTED** - The implementation demonstrates good understanding of the requirements and proper integration, but has critical resource management and correctness issues that must be fixed before approval. The blockers represent real risks during emergency situations where reliability is paramount.

