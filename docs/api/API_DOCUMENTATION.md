# PulseCheck API Documentation

**Version:** 1.0  
**Base URL:** `https://pulsecheck-api.pulsecheck-mark.workers.dev`  
**Status:** ✅ Operational  
**Deployment ID:** a1778b4c-9a08-4c9c-9be1-221fb06c0eb5

---

## Table of Contents

1. [Overview](#overview)
2. [Authentication](#authentication)
3. [Response Format](#response-format)
4. [Error Codes](#error-codes)
5. [Rate Limiting](#rate-limiting)
6. [Endpoints](#endpoints)
   - [Authentication & Users](#authentication--users)
   - [Contacts](#contacts)
   - [Notifications](#notifications)
   - [Alerts](#alerts)
   - [Videos](#videos)
   - [Location](#location)
   - [FCM Tokens](#fcm-tokens)
   - [Sessions](#sessions)
7. [Examples](#examples)
8. [CORS Policy](#cors-policy)

---

## Overview

PulseCheck API is a RESTful API built on Cloudflare Workers with D1 database. It provides:

- User authentication and management
- Emergency contact management
- SOS alert tracking
- Real-time location updates
- Video metadata storage with sharing (v1.1)
- Notification system
- Firebase Cloud Messaging integration

**Key Features:**
- Global edge deployment (sub-50ms response times)
- Session-based authentication
- SQL injection protection via prepared statements
- CORS enabled for cross-origin requests
- Input validation and sanitization

---

## Authentication

### Session Token Authentication

Protected endpoints require the `X-Session-Token` header:

```http
X-Session-Token: your-session-token-here
```

### Obtaining a Session Token

Session tokens are returned from:
- `POST /api/users/register` - New user registration
- `POST /api/users/login` - User login

**Token Expiry:** 720 hours (30 days)

**Example:**
```bash
# Login request
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/users/login \
  -H "Content-Type: application/json" \
  -d '{"phone":"+639123456789","password":"Pass1234"}'

# Response includes session token
{
  "success": true,
  "data": {
    "user": {...},
    "session": {
      "token": "abc123-session-token",
      "expires_at": 1736000000
    }
  }
}

# Use token in subsequent requests
curl -X GET https://pulsecheck-api.pulsecheck-mark.workers.dev/api/users/1 \
  -H "X-Session-Token: abc123-session-token"
```

---

## Response Format

### Success Response

```json
{
  "success": true,
  "message": "Operation completed successfully",
  "data": {
    // Response data here
  },
  "timestamp": 1730764800
}
```

### Error Response

```json
{
  "success": false,
  "error": "Error message describing what went wrong",
  "details": null,
  "timestamp": 1730764800
}
```

---

## Error Codes

| Status Code | Meaning |
|------------|---------|
| 200 | OK - Request successful |
| 201 | Created - Resource created successfully |
| 204 | No Content - Successful deletion |
| 400 | Bad Request - Invalid parameters or validation error |
| 401 | Unauthorized - Missing or invalid session token |
| 403 | Forbidden - Insufficient permissions |
| 404 | Not Found - Resource doesn't exist |
| 409 | Conflict - Resource already exists (e.g., duplicate user) |
| 500 | Internal Server Error - Server-side error |

---

## Rate Limiting

**Current Status:** No rate limiting enforced

**Recommendations for production:**
- 100 requests per minute per IP
- 1000 requests per hour per user
- Burst limit: 20 requests per second

---

## Endpoints

### Authentication & Users

#### 1. Health Check

**GET** `/api`

Check API status and available endpoints.

**Authentication:** Not required

**Response:**
```json
{
  "name": "PulseCheck API",
  "version": "1.0.0",
  "status": "operational",
  "timestamp": 1730764800,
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

#### 2. Register User

**POST** `/api/users/register`

Create a new user account.

**Authentication:** Not required

**Request Body:**
```json
{
  "full_name": "Mark Gabriel",
  "phone": "+639123456789",
  "email": "mark@pulsecheck.app",
  "password": "SecurePass123",
  "gender": "Male"
}
```

**Validation:**
- `full_name`: Required, 1-100 characters
- `phone`: Required, E.164 format (e.g., +639123456789)
- `email`: Required, valid email format
- `password`: Required, minimum 8 characters
- `gender`: Optional

**Response (201 Created):**
```json
{
  "success": true,
  "message": "User registered successfully",
  "data": {
    "user": {
      "id": 1,
      "full_name": "Mark Gabriel",
      "phone": "+639123456789",
      "email": "mark@pulsecheck.app",
      "gender": "Male"
    },
    "session": {
      "token": "abc123-session-token",
      "expires_at": 1733356800
    }
  },
  "timestamp": 1730764800
}
```

**Errors:**
- 400: Invalid email format, weak password
- 409: Phone number or email already exists

#### 3. Login

**POST** `/api/users/login`

Authenticate user and create session.

**Authentication:** Not required

**Request Body:**
```json
{
  "phone": "+639123456789",
  "password": "SecurePass123"
}
```

**Response (200 OK):**
```json
{
  "success": true,
  "message": "Login successful",
  "data": {
    "user": {
      "id": 1,
      "full_name": "Mark Gabriel",
      "phone": "+639123456789",
      "email": "mark@pulsecheck.app",
      "gender": "Male"
    },
    "session": {
      "token": "xyz789-session-token",
      "expires_at": 1733356800
    }
  },
  "timestamp": 1730764800
}
```

**Errors:**
- 404: User not found
- 401: Invalid password

#### 4. Logout

**POST** `/api/users/logout`

Invalidate current session.

**Authentication:** Required

**Request Body:**
```json
{
  "user_id": 1
}
```

**Response (200 OK):**
```json
{
  "success": true,
  "message": "Logged out successfully",
  "timestamp": 1730764800
}
```

#### 5. Get User Profile

**GET** `/api/users/:id`

Retrieve user profile information.

**Authentication:** Required

**Parameters:**
- `id` (path): User ID

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "id": 1,
    "full_name": "Mark Gabriel",
    "phone": "+639123456789",
    "email": "mark@pulsecheck.app",
    "gender": "Male",
    "created_at": "2026-11-04T12:00:00Z"
  },
  "timestamp": 1730764800
}
```

**Errors:**
- 401: Invalid or missing session token
- 404: User not found

#### 6. Update User Profile

**PUT** `/api/users/:id`

Update user profile information.

**Authentication:** Required

**Request Body:**
```json
{
  "full_name": "Mark Gabriel Updated",
  "email": "mark.updated@pulsecheck.app",
  "gender": "Male"
}
```

**Response (200 OK):**
```json
{
  "success": true,
  "message": "Profile updated successfully",
  "data": {
    "id": 1,
    "full_name": "Mark Gabriel Updated",
    "phone": "+639123456789",
    "email": "mark.updated@pulsecheck.app",
    "gender": "Male"
  },
  "timestamp": 1730764800
}
```

#### 7. Reset Password

**POST** `/api/users/reset-password`

Request password reset (sends verification code).

**Authentication:** Not required

**Request Body:**
```json
{
  "phone": "+639123456789",
  "email": "mark@pulsecheck.app"
}
```

**Response (200 OK):**
```json
{
  "success": true,
  "message": "Password reset code sent",
  "data": {
    "verification_code": "123456",
    "expires_at": 1730768400
  },
  "timestamp": 1730764800
}
```

---

### Contacts

#### 1. Get All Contacts

**GET** `/api/contacts/:userId`

Retrieve all emergency contacts for a user.

**Authentication:** Required

**Parameters:**
- `userId` (path): User ID

**Response (200 OK):**
```json
{
  "success": true,
  "data": [
    {
      "id": 1,
      "user_id": 1,
      "name": "John Doe",
      "phone": "+639987654321",
      "email": "john@example.com",
      "affiliation": "Family",
      "created_at": "2026-11-04T12:00:00Z"
    },
    {
      "id": 2,
      "user_id": 1,
      "name": "Jane Smith",
      "phone": "+639876543210",
      "email": "jane@example.com",
      "affiliation": "Friend",
      "created_at": "2026-11-04T12:05:00Z"
    }
  ],
  "timestamp": 1730764800
}
```

#### 2. Add Contact

**POST** `/api/contacts`

Add a new emergency contact.

**Authentication:** Required

**Request Body:**
```json
{
  "name": "Emergency Contact",
  "phone": "+639987654321",
  "email": "contact@example.com",
  "affiliation": "Family"
}
```

**Validation:**
- `name`: Required, 1-100 characters
- `phone`: Required, E.164 format
- `email`: Optional, valid email format
- `affiliation`: Optional, 1-50 characters

**Response (201 Created):**
```json
{
  "success": true,
  "message": "Contact added successfully",
  "data": {
    "id": 3,
    "user_id": 1,
    "name": "Emergency Contact",
    "phone": "+639987654321",
    "email": "contact@example.com",
    "affiliation": "Family",
    "created_at": "2026-11-04T12:10:00Z"
  },
  "timestamp": 1730764800
}
```

#### 3. Update Contact

**PUT** `/api/contacts/:id`

Update an existing contact.

**Authentication:** Required

**Request Body:**
```json
{
  "name": "Updated Contact Name",
  "phone": "+639987654321",
  "email": "updated@example.com",
  "affiliation": "Work"
}
```

**Response (200 OK):**
```json
{
  "success": true,
  "message": "Contact updated successfully",
  "data": {
    "id": 3,
    "name": "Updated Contact Name",
    "phone": "+639987654321",
    "email": "updated@example.com",
    "affiliation": "Work"
  },
  "timestamp": 1730764800
}
```

#### 4. Delete Contact

**DELETE** `/api/contacts/:id`

Delete an emergency contact.

**Authentication:** Required

**Response (204 No Content):**
```
(Empty response body)
```

#### 5. Search Contacts

**GET** `/api/contacts/:userId/search?q=name`

Search contacts by name.

**Authentication:** Required

**Query Parameters:**
- `q`: Search query (matches name)

**Response (200 OK):**
```json
{
  "success": true,
  "data": [
    {
      "id": 1,
      "user_id": 1,
      "name": "John Doe",
      "phone": "+639987654321",
      "email": "john@example.com",
      "affiliation": "Family"
    }
  ],
  "timestamp": 1730764800
}
```

---

### Notifications

#### 1. Get Notifications

**GET** `/api/notifications/:userId?page=1&limit=20`

Retrieve notifications with pagination.

**Authentication:** Required

**Query Parameters:**
- `page`: Page number (default: 1)
- `limit`: Items per page (default: 20, max: 100)

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "notifications": [
      {
        "id": 1,
        "sender_id": 2,
        "receiver_id": 1,
        "message": "Emergency alert from John Doe",
        "type": "sos_alert",
        "is_read": false,
        "created_at": "2026-11-04T12:00:00Z"
      }
    ],
    "pagination": {
      "page": 1,
      "limit": 20,
      "total": 1
    }
  },
  "timestamp": 1730764800
}
```

#### 2. Create Notification

**POST** `/api/notifications`

Create a new notification.

**Authentication:** Required

**Request Body:**
```json
{
  "sender_id": 1,
  "receiver_id": 2,
  "message": "Emergency alert notification",
  "type": "sos_alert"
}
```

**Response (201 Created):**
```json
{
  "success": true,
  "message": "Notification created",
  "data": {
    "id": 5,
    "sender_id": 1,
    "receiver_id": 2,
    "message": "Emergency alert notification",
    "type": "sos_alert",
    "is_read": false,
    "created_at": "2026-11-04T12:15:00Z"
  },
  "timestamp": 1730764800
}
```

#### 3. Mark as Read

**PUT** `/api/notifications/:id/read`

Mark a notification as read.

**Authentication:** Required

**Response (200 OK):**
```json
{
  "success": true,
  "message": "Notification marked as read",
  "timestamp": 1730764800
}
```

#### 4. Delete Notification

**DELETE** `/api/notifications/:id`

Delete a notification.

**Authentication:** Required

**Response (204 No Content):**
```
(Empty response body)
```

#### 5. Get Unread Count

**GET** `/api/notifications/:userId/unread-count`

Get count of unread notifications.

**Authentication:** Required

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "unread_count": 3
  },
  "timestamp": 1730764800
}
```

---

### Alerts

#### 1. Create SOS Alert

**POST** `/api/alerts`

Create a new SOS emergency alert.

**Authentication:** Required

**Request Body:**
```json
{
  "trigger_type": "panic_button",
  "contacts_sent": "John Doe (+639987654321), Jane Smith (+639876543210)",
  "location": "14.5995,120.9842",
  "notes": "Emergency situation"
}
```

**Response (201 Created):**
```json
{
  "success": true,
  "message": "SOS alert created",
  "data": {
    "id": 1,
    "user_id": 1,
    "trigger_type": "panic_button",
    "contacts_sent": "John Doe (+639987654321), Jane Smith (+639876543210)",
    "location": "14.5995,120.9842",
    "status": "active",
    "notes": "Emergency situation",
    "created_at": "2026-11-04T12:00:00Z"
  },
  "timestamp": 1730764800
}
```

#### 2. Get Alert History

**GET** `/api/alerts/:userId?page=1&limit=20`

Retrieve user's alert history with pagination.

**Authentication:** Required

**Query Parameters:**
- `page`: Page number (default: 1)
- `limit`: Items per page (default: 20)

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "alerts": [
      {
        "id": 1,
        "user_id": 1,
        "trigger_type": "panic_button",
        "contacts_sent": "John Doe, Jane Smith",
        "location": "14.5995,120.9842",
        "status": "resolved",
        "created_at": "2026-11-04T12:00:00Z",
        "resolved_at": "2026-11-04T12:30:00Z"
      }
    ],
    "pagination": {
      "page": 1,
      "limit": 20,
      "total": 1
    }
  },
  "timestamp": 1730764800
}
```

#### 3. Get Specific Alert

**GET** `/api/alerts/:id`

Get details of a specific alert.

**Authentication:** Required

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "id": 1,
    "user_id": 1,
    "trigger_type": "panic_button",
    "contacts_sent": "John Doe (+639987654321)",
    "location": "14.5995,120.9842",
    "status": "active",
    "notes": "Emergency",
    "created_at": "2026-11-04T12:00:00Z"
  },
  "timestamp": 1730764800
}
```

#### 4. Update Alert Status

**PUT** `/api/alerts/:id/status`

Update alert status (active, resolved, cancelled).

**Authentication:** Required

**Request Body:**
```json
{
  "status": "resolved"
}
```

**Response (200 OK):**
```json
{
  "success": true,
  "message": "Alert status updated",
  "data": {
    "id": 1,
    "status": "resolved",
    "resolved_at": "2026-11-04T12:30:00Z"
  },
  "timestamp": 1730764800
}
```

#### 5. Get Location Updates for Alert

**GET** `/api/alerts/:id/location-updates`

Get all location tracking updates for a specific alert.

**Authentication:** Required

**Response (200 OK):**
```json
{
  "success": true,
  "data": [
    {
      "id": 1,
      "alert_id": 1,
      "latitude": 14.5995,
      "longitude": 120.9842,
      "accuracy": 10.5,
      "timestamp": 1730764800,
      "created_at": "2026-11-04T12:00:00Z"
    },
    {
      "id": 2,
      "alert_id": 1,
      "latitude": 14.5996,
      "longitude": 120.9843,
      "accuracy": 8.2,
      "timestamp": 1730764810,
      "created_at": "2026-11-04T12:00:10Z"
    }
  ],
  "timestamp": 1730764800
}
```

---

### Videos

#### 1. Save Video Metadata

**POST** `/api/videos`

Save emergency video metadata to database.

**Authentication:** Required

**Request Body:**
```json
{
  "file_path": "/storage/videos/emergency_001.mp4",
  "file_name": "emergency_001.mp4",
  "duration_ms": 30000,
  "file_size_bytes": 5242880,
  "alert_id": 1,
  "notes": "Emergency recording"
}
```

**Response (201 Created):**
```json
{
  "success": true,
  "message": "Video metadata saved",
  "data": {
    "id": 1,
    "user_id": 1,
    "file_path": "/storage/videos/emergency_001.mp4",
    "file_name": "emergency_001.mp4",
    "duration_ms": 30000,
    "file_size_bytes": 5242880,
    "alert_id": 1,
    "notes": "Emergency recording",
    "created_at": "2026-11-04T12:00:00Z"
  },
  "timestamp": 1730764800
}
```

#### 2. Get User Videos

**GET** `/api/videos/:userId?page=1&limit=20`

Get all videos for a user with pagination.

**Authentication:** Required

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "videos": [
      {
        "id": 1,
        "user_id": 1,
        "file_name": "emergency_001.mp4",
        "duration_ms": 30000,
        "file_size_bytes": 5242880,
        "alert_id": 1,
        "created_at": "2026-11-04T12:00:00Z"
      }
    ],
    "pagination": {
      "page": 1,
      "limit": 20,
      "total": 1
    }
  },
  "timestamp": 1730764800
}
```

#### 3. Get Specific Video

**GET** `/api/videos/:id`

Get details of a specific video.

**Authentication:** Required

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "id": 1,
    "user_id": 1,
    "file_path": "/storage/videos/emergency_001.mp4",
    "file_name": "emergency_001.mp4",
    "duration_ms": 30000,
    "file_size_bytes": 5242880,
    "alert_id": 1,
    "notes": "Emergency recording",
    "created_at": "2026-11-04T12:00:00Z"
  },
  "timestamp": 1730764800
}
```

#### 4. Update Video

**PUT** `/api/videos/:id`

Update video metadata.

**Authentication:** Required

**Request Body:**
```json
{
  "notes": "Updated notes",
  "file_size_bytes": 5300000
}
```

**Response (200 OK):**
```json
{
  "success": true,
  "message": "Video updated",
  "timestamp": 1730764800
}
```

#### 5. Delete Video

**DELETE** `/api/videos/:id`

Delete video metadata.

**Authentication:** Required

**Response (204 No Content):**
```
(Empty response body)
```

#### 6. Share Video with Contacts (v1.1)

**POST** `/api/videos/:id/share`

Share video with emergency contacts.

**Authentication:** Required

**Request Body:**
```json
{
  "contact_ids": [1, 2, 3]
}
```

**Response (201 Created):**
```json
{
  "success": true,
  "message": "Video shared with 3 contacts",
  "data": {
    "video_id": 1,
    "shared_with": [1, 2, 3],
    "shared_at": "2026-11-04T12:00:00Z"
  },
  "timestamp": 1730764800
}
```

#### 7. Get Shared Videos (v1.1)

**GET** `/api/videos/shared/:contactId`

Get videos shared with a specific contact.

**Authentication:** Required

**Response (200 OK):**
```json
{
  "success": true,
  "data": [
    {
      "id": 1,
      "video_id": 1,
      "file_name": "emergency_001.mp4",
      "duration_ms": 30000,
      "shared_by": "Mark Gabriel",
      "shared_at": "2026-11-04T12:00:00Z"
    }
  ],
  "timestamp": 1730764800
}
```

---

### Location

#### 1. Save Location Update

**POST** `/api/location`

Save a GPS location update during active alert.

**Authentication:** Required

**Request Body:**
```json
{
  "alert_id": 1,
  "latitude": 14.5995,
  "longitude": 120.9842,
  "accuracy": 10.5,
  "timestamp": 1730764800
}
```

**Response (201 Created):**
```json
{
  "success": true,
  "message": "Location saved",
  "data": {
    "id": 1,
    "user_id": 1,
    "alert_id": 1,
    "latitude": 14.5995,
    "longitude": 120.9842,
    "accuracy": 10.5,
    "timestamp": 1730764800,
    "created_at": "2026-11-04T12:00:00Z"
  },
  "timestamp": 1730764800
}
```

#### 2. Get Location Tracking for Alert

**GET** `/api/location/:alertId`

Get all location updates for a specific alert.

**Authentication:** Required

**Response (200 OK):**
```json
{
  "success": true,
  "data": [
    {
      "id": 1,
      "latitude": 14.5995,
      "longitude": 120.9842,
      "accuracy": 10.5,
      "timestamp": 1730764800
    },
    {
      "id": 2,
      "latitude": 14.5996,
      "longitude": 120.9843,
      "accuracy": 8.2,
      "timestamp": 1730764810
    }
  ],
  "timestamp": 1730764800
}
```

#### 3. Get Live Location

**GET** `/api/location/live/:userId`

Get user's most recent location (last 5 minutes).

**Authentication:** Required

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "user_id": 1,
    "latitude": 14.5995,
    "longitude": 120.9842,
    "accuracy": 10.5,
    "timestamp": 1730764800,
    "alert_id": 1,
    "status": "active"
  },
  "timestamp": 1730764800
}
```

---

### FCM Tokens

#### 1. Register FCM Token

**POST** `/api/fcm/register`

Register a Firebase Cloud Messaging token.

**Authentication:** Required

**Request Body:**
```json
{
  "token": "fcm-device-token-here",
  "device_type": "android"
}
```

**Response (201 Created):**
```json
{
  "success": true,
  "message": "FCM token registered",
  "timestamp": 1730764800
}
```

#### 2. Update FCM Token

**PUT** `/api/fcm/update`

Update an existing FCM token.

**Authentication:** Required

**Request Body:**
```json
{
  "old_token": "old-fcm-token",
  "new_token": "new-fcm-token"
}
```

**Response (200 OK):**
```json
{
  "success": true,
  "message": "FCM token updated",
  "timestamp": 1730764800
}
```

#### 3. Unregister FCM Token

**DELETE** `/api/fcm/unregister`

Remove an FCM token (user logout).

**Authentication:** Required

**Request Body:**
```json
{
  "token": "fcm-token-to-remove"
}
```

**Response (204 No Content):**
```
(Empty response body)
```

---

### Sessions

#### 1. Create Session

**POST** `/api/sessions`

Create a new session (used internally by login/register).

**Authentication:** Not required

**Request Body:**
```json
{
  "user_id": 1
}
```

**Response (201 Created):**
```json
{
  "success": true,
  "data": {
    "token": "session-token-here",
    "user_id": 1,
    "expires_at": 1733356800,
    "created_at": "2026-11-04T12:00:00Z"
  },
  "timestamp": 1730764800
}
```

#### 2. Get User Sessions

**GET** `/api/sessions/:userId`

Get all active sessions for a user.

**Authentication:** Required

**Response (200 OK):**
```json
{
  "success": true,
  "data": [
    {
      "token": "session-1",
      "device_type": "android",
      "created_at": "2026-11-04T12:00:00Z",
      "expires_at": 1733356800
    },
    {
      "token": "session-2",
      "device_type": "android",
      "created_at": "2026-11-03T10:00:00Z",
      "expires_at": 1733270400
    }
  ],
  "timestamp": 1730764800
}
```

#### 3. Delete Session

**DELETE** `/api/sessions/:token`

Invalidate a specific session.

**Authentication:** Required

**Response (204 No Content):**
```
(Empty response body)
```

---

## Examples

### Complete Registration and SOS Flow

```bash
# 1. Register new user
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/users/register \
  -H "Content-Type: application/json" \
  -d '{
    "full_name": "Mark Gabriel",
    "phone": "+639123456789",
    "email": "mark@pulsecheck.app",
    "password": "SecurePass123"
  }'

# Save the session token from response

# 2. Add emergency contact
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/contacts \
  -H "Content-Type: application/json" \
  -H "X-Session-Token: YOUR_TOKEN_HERE" \
  -d '{
    "name": "Emergency Contact",
    "phone": "+639987654321",
    "email": "contact@example.com",
    "affiliation": "Family"
  }'

# 3. Create SOS alert
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/alerts \
  -H "Content-Type: application/json" \
  -H "X-Session-Token: YOUR_TOKEN_HERE" \
  -d '{
    "trigger_type": "panic_button",
    "contacts_sent": "Emergency Contact (+639987654321)",
    "location": "14.5995,120.9842"
  }'

# Save alert_id from response

# 4. Send location updates (every 10 seconds during SOS)
curl -X POST https://pulsecheck-api.pulsecheck-mark.workers.dev/api/location \
  -H "Content-Type: application/json" \
  -H "X-Session-Token: YOUR_TOKEN_HERE" \
  -d '{
    "alert_id": 1,
    "latitude": 14.5995,
    "longitude": 120.9842,
    "accuracy": 10.5,
    "timestamp": 1730764800
  }'

# 5. View location tracking
curl -X GET https://pulsecheck-api.pulsecheck-mark.workers.dev/api/location/1 \
  -H "X-Session-Token: YOUR_TOKEN_HERE"
```

---

## CORS Policy

**CORS Headers:**
```http
Access-Control-Allow-Origin: *
Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS
Access-Control-Allow-Headers: Content-Type, X-Session-Token
```

**Preflight Requests:**
All OPTIONS requests return 200 OK with CORS headers.

---

## Postman Collection

Import the following base URL and environment variables:

**Base URL:** `https://pulsecheck-api.pulsecheck-mark.workers.dev`

**Environment Variables:**
- `base_url`: https://pulsecheck-api.pulsecheck-mark.workers.dev
- `session_token`: (set after login)
- `user_id`: (set after registration/login)

---

## Support

**API Documentation:** [README.md](pulsecheck-api/README.md)  
**Testing Guide:** [API_TESTING.md](pulsecheck-api/API_TESTING.md)  
**Deployment Guide:** [DEPLOYMENT.md](DEPLOYMENT.md)

**Issues:** Report at GitHub Issues  
**Logs:** View with `npm run tail` in pulsecheck-api directory

---

**Last Updated:** November 4, 2026  
**API Version:** 1.0  
**Database Version:** D1 (SQLite-compatible)
