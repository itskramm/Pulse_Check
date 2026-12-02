# PulseCheck API Testing Guide

## Deployed API URL
**Base URL**: `https://pulsecheck-api.pulsecheck-mark.workers.dev`

## Deployment Status
✅ **Status**: Deployed and operational  
✅ **Version**: a1778b4c-9a08-4c9c-9be1-221fb06c0eb5  
✅ **Deployed**: 2026-11-04T22:44:00.357Z  
✅ **D1 Database**: pulsecheck-db (4bbb6c23-3994-45f9-abce-9b2fc906f21b)

---

## Test with curl Commands

### 1. API Health Check
```bash
curl https://pulsecheck-api.pulsecheck-mark.workers.dev/api
```

Expected response:
```json
{
  "name": "PulseCheck API",
  "version": "1.0.0",
  "status": "operational",
  "timestamp": 1234567890,
  "endpoints": {
    "users": "/api/users",
    "contacts": "/api/contacts",
    "notifications": "/api/notifications",
    "alerts": "/api/alerts",
    "videos": "/api/videos",
    "location": "/api/location",
    "fcm": "/api/fcm",
    "sessions": "/api/sessions"
  }
}
```

### 2. User Registration
```bash
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/users/register \
  -H "Content-Type: application/json" \
  -d '{
    "full_name": "Mark Gabriel",
    "phone": "+639123456789",
    "email": "mark@pulsecheck.app",
    "password": "SecurePass123"
  }'
```

Expected response (201 Created):
```json
{
  "success": true,
  "message": "User registered successfully",
  "data": {
    "user": {
      "id": 1,
      "full_name": "Mark Gabriel",
      "phone": "+639123456789",
      "email": "mark@pulsecheck.app"
    },
    "session": {
      "token": "abc123...",
      "expires_at": 1234567890
    }
  },
  "timestamp": 1234567890
}
```

### 3. User Login
```bash
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/users/login \
  -H "Content-Type: application/json" \
  -d '{
    "phone": "+639123456789",
    "password": "SecurePass123"
  }'
```

**Save the session token from login response!**

### 4. Get User Profile (Protected)
```bash
# Replace SESSION_TOKEN with your actual token
curl -X GET https://pulsecheck-api.pulsecheck-mark.workers.dev/api/users/1 \
  -H "X-Session-Token: YOUR_SESSION_TOKEN_HERE"
```

### 5. Add Emergency Contact
```bash
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/contacts \
  -H "Content-Type: application/json" \
  -H "X-Session-Token: YOUR_SESSION_TOKEN_HERE" \
  -d '{
    "name": "Emergency Contact",
    "phone": "+639987654321",
    "email": "contact@example.com",
    "affiliation": "Family"
  }'
```

### 6. Get All Contacts
```bash
curl -X GET https://pulsecheck-api.pulsecheck-mark.workers.dev/api/contacts/1 \
  -H "X-Session-Token: YOUR_SESSION_TOKEN_HERE"
```

### 7. Create SOS Alert
```bash
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/alerts \
  -H "Content-Type: application/json" \
  -H "X-Session-Token: YOUR_SESSION_TOKEN_HERE" \
  -d '{
    "trigger_type": "panic_button",
    "contacts_sent": "Emergency Contact (+639987654321)",
    "location": "14.5995,120.9842"
  }'
```

### 8. Save Location Update
```bash
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/location \
  -H "Content-Type: application/json" \
  -H "X-Session-Token: YOUR_SESSION_TOKEN_HERE" \
  -d '{
    "alert_id": 1,
    "latitude": 14.5995,
    "longitude": 120.9842,
    "accuracy": 10.5,
    "timestamp": 1234567890
  }'
```

### 9. Get Notifications
```bash
curl -X GET "https://pulsecheck-api.pulsecheck-mark.workers.dev/api/notifications/1?page=1&limit=10" \
  -H "X-Session-Token: YOUR_SESSION_TOKEN_HERE"
```

### 10. Save Video Metadata
```bash
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/videos \
  -H "Content-Type: application/json" \
  -H "X-Session-Token: YOUR_SESSION_TOKEN_HERE" \
  -d '{
    "file_path": "/storage/videos/emergency_001.mp4",
    "file_name": "emergency_001.mp4",
    "duration_ms": 30000,
    "file_size_bytes": 5242880,
    "alert_id": 1,
    "notes": "Emergency recording"
  }'
```

---

## Integration with Android App

Update your Android app's API configuration:

### 1. Update API Base URL
In `SosSupabaseHelper.kt` or your API configuration file:
```kotlin
object ApiConfig {
    const val BASE_URL = "https://pulsecheck-api.pulsecheck-mark.workers.dev"
}
```

### 2. Add Session Token to Requests
```kotlin
private fun makeAuthenticatedRequest(endpoint: String, method: String, body: JSONObject? = null): String {
    val url = URL("${ApiConfig.BASE_URL}$endpoint")
    val connection = url.openConnection() as HttpURLConnection
    
    connection.requestMethod = method
    connection.setRequestProperty("Content-Type", "application/json")
    connection.setRequestProperty("X-Session-Token", getStoredSessionToken())
    
    // ... rest of request
}
```

### 3. Store Session Token After Login
```kotlin
// After successful login/registration
val sessionToken = response.getJSONObject("data")
    .getJSONObject("session")
    .getString("token")

// Store in SharedPreferences
val prefs = context.getSharedPreferences("pulsecheck", Context.MODE_PRIVATE)
prefs.edit().putString("session_token", sessionToken).apply()
```

---

## Testing with Postman

1. Import this base URL: `https://pulsecheck-api.pulsecheck-mark.workers.dev`
2. Create environment variable: `session_token`
3. After login, save session token to environment
4. Use `{{session_token}}` in X-Session-Token header for protected routes

---

## Error Codes

- **200** - Success
- **201** - Created
- **204** - No Content (successful deletion)
- **400** - Bad Request (validation error)
- **401** - Unauthorized (invalid/missing session token)
- **403** - Forbidden (insufficient permissions)
- **404** - Not Found
- **409** - Conflict (duplicate resource)
- **500** - Internal Server Error

---

## Rate Limiting

Currently no rate limiting is enforced. Consider implementing rate limiting in production.

---

## Monitoring

View logs:
```bash
cd /Users/mark/Pulse_Check/pulsecheck-api
npm run tail
```

Check deployments:
```bash
npx wrangler deployments list
```

---

## Next Steps

1. ✅ API deployed and operational
2. ⏳ Test all endpoints with actual Android app
3. ⏳ Implement FCM push notifications on backend
4. ⏳ Add video file upload/storage (R2 integration)
5. ⏳ Implement rate limiting
6. ⏳ Add API analytics/monitoring
7. ⏳ Set up custom domain (optional)

---

## Support

For issues or questions:
- Check deployment logs: `npm run tail`
- View Cloudflare dashboard: https://dash.cloudflare.com
- Review API code: `/Users/mark/Pulse_Check/pulsecheck-api/src/`
