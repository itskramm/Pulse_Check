# PulseCheck API

Complete REST API for PulseCheck mobile safety application built on Cloudflare Workers with D1 database.

## Features

- **User Authentication**: Registration, login, password reset with SHA-256 + salt hashing
- **Emergency Contacts**: CRUD operations for managing trusted contacts
- **SOS Alerts**: Create and track emergency alerts with status updates
- **Location Tracking**: Real-time GPS tracking during active alerts
- **Video Management**: Emergency video metadata storage with secure sharing (v1.1)
- **Notifications**: In-app notification system with read/unread states
- **FCM Integration**: Firebase Cloud Messaging token management
- **Session Management**: Multi-device authentication with token-based sessions

## Technology Stack

- **Runtime**: Cloudflare Workers (V8 Edge)
- **Database**: Cloudflare D1 (SQLite)
- **Security**: SHA-256 password hashing, session-based authentication
- **Performance**: Global edge deployment, sub-50ms response times

## API Endpoints

### Authentication & Users
- `POST /api/users/register` - User registration
- `POST /api/users/login` - User login
- `POST /api/users/logout` - Logout (invalidate session)
- `GET /api/users/:id` - Get user profile
- `PUT /api/users/:id` - Update user profile
- `POST /api/users/reset-password` - Reset password

### Contacts
- `GET /api/contacts/:userId` - Get all contacts
- `POST /api/contacts` - Add new contact
- `PUT /api/contacts/:id` - Update contact
- `DELETE /api/contacts/:id` - Delete contact
- `GET /api/contacts/:userId/search?q=name` - Search contacts

### Notifications
- `GET /api/notifications/:userId?page=1&limit=20` - Get notifications
- `POST /api/notifications` - Create notification
- `PUT /api/notifications/:id/read` - Mark as read
- `DELETE /api/notifications/:id` - Delete notification
- `GET /api/notifications/:userId/unread-count` - Get unread count

### Alerts
- `POST /api/alerts` - Create SOS alert
- `GET /api/alerts/:userId?page=1&limit=20` - Get user alerts
- `GET /api/alerts/:id` - Get specific alert
- `PUT /api/alerts/:id/status` - Update alert status
- `GET /api/alerts/:id/location-updates` - Get location tracking for alert

### Videos
- `POST /api/videos` - Save video metadata
- `GET /api/videos/:userId?page=1&limit=20` - Get user videos
- `GET /api/videos/:id` - Get specific video
- `PUT /api/videos/:id` - Update video metadata
- `DELETE /api/videos/:id` - Delete video
- `POST /api/videos/:id/share` - Share video with contacts (v1.1)
- `GET /api/videos/shared/:contactId` - Get videos shared with contact (v1.1)

### Location
- `POST /api/location` - Save location update
- `GET /api/location/:alertId` - Get location tracking for alert
- `GET /api/location/live/:userId` - Get live location (last 5 minutes)

### FCM Tokens
- `POST /api/fcm/register` - Register FCM token
- `PUT /api/fcm/update` - Update FCM token
- `DELETE /api/fcm/unregister` - Remove FCM token

### Sessions
- `POST /api/sessions` - Create session
- `GET /api/sessions/:userId` - Get user sessions
- `DELETE /api/sessions/:token` - Invalidate session

## Authentication

Protected endpoints require the `X-Session-Token` header:

```bash
curl -H "X-Session-Token: YOUR_SESSION_TOKEN" \
  https://pulsecheck-api.YOUR_SUBDOMAIN.workers.dev/api/users/1
```

## Deployment

```bash
# Install dependencies
npm install

# Deploy to production
npm run deploy

# View logs
npm run tail
```

## Database

D1 Database: `pulsecheck-db`  
Database ID: `4bbb6c23-3994-45f9-abce-9b2fc906f21b`  
Region: APAC

## Security Features

- Password hashing with SHA-256 + unique salt per user
- Session token validation on all protected routes
- CORS enabled for cross-origin requests
- Input validation and sanitization
- SQL injection protection via prepared statements
- Rate limiting considerations

## Response Format

Success:
```json
{
  "success": true,
  "message": "Operation successful",
  "data": { ... },
  "timestamp": 1234567890
}
```

Error:
```json
{
  "success": false,
  "error": "Error message",
  "details": null,
  "timestamp": 1234567890
}
```

## Development

```bash
# Local development
npm run dev

# Test endpoint
curl http://localhost:8787/api
```

## License

MIT
