# PulseCheck Deployment Guide

Complete guide for deploying PulseCheck API to Cloudflare Workers with D1 database.

---

## Table of Contents

1. [Prerequisites](#prerequisites)
2. [Initial Setup](#initial-setup)
3. [D1 Database Setup](#d1-database-setup)
4. [Workers Configuration](#workers-configuration)
5. [Deployment Process](#deployment-process)
6. [Environment Variables](#environment-variables)
7. [Monitoring & Logging](#monitoring--logging)
8. [Troubleshooting](#troubleshooting)
9. [Rollback Procedure](#rollback-procedure)
10. [Production Checklist](#production-checklist)

---

## Prerequisites

### Required Accounts
- **Cloudflare Account** (free tier available)
  - Sign up: https://dash.cloudflare.com/sign-up
  - Verify email address
  - Enable Workers (free: 100,000 requests/day)

### Required Tools
- **Node.js** v16.13.0 or later
- **npm** v7.0.0 or later
- **Wrangler CLI** (Cloudflare's deployment tool)

### Install Wrangler

```bash
# Install globally via npm
npm install -g wrangler

# Or install locally in project
npm install -D wrangler

# Verify installation
wrangler --version
```

---

## Initial Setup

### 1. Clone Repository

```bash
git clone https://github.com/yourusername/Pulse_Check.git
cd Pulse_Check
```

### 2. Navigate to API Directory

```bash
cd pulsecheck-api
```

### 3. Install Dependencies

```bash
npm install
```

**Expected dependencies:**
- `@cloudflare/workers-types` - TypeScript definitions
- `wrangler` - Cloudflare deployment tool

### 4. Login to Cloudflare

```bash
wrangler login
```

This will:
1. Open browser window
2. Ask you to authorize Wrangler
3. Save authentication token locally

**Alternative (API token):**
```bash
export CLOUDFLARE_API_TOKEN=your_api_token_here
```

---

## D1 Database Setup

### 1. Create D1 Database

```bash
# Create database
wrangler d1 create pulsecheck-db
```

**Output:**
```
✅ Successfully created DB 'pulsecheck-db'

[[d1_databases]]
binding = "DB"
database_name = "pulsecheck-db"
database_id = "4bbb6c23-3994-45f9-abce-9b2fc906f21b"
```

**Save the database_id** - you'll need it for configuration.

### 2. Initialize Database Schema

```bash
# Execute schema from root project directory
cd /Users/mark/Pulse_Check
wrangler d1 execute pulsecheck-db --file=./schema.sql
```

**Expected output:**
```
🌀 Executing on remote database pulsecheck-db (4bbb6c23-3994-45f9-abce-9b2fc906f21b):
🌀 To execute on your local development database, remove the --remote flag from your wrangler command.
🚣 Executed 10 statements in 0.44ms
✅ Success!
```

### 3. Verify Tables

```bash
wrangler d1 execute pulsecheck-db --command="SELECT name FROM sqlite_master WHERE type='table'"
```

**Expected tables (10):**
- users
- contacts
- notifications
- alert_history
- videos
- video_sharing
- location_updates
- fcm_tokens
- verification_codes
- sessions

### 4. Test Database Connection

```bash
# Insert test user
wrangler d1 execute pulsecheck-db --command="
INSERT INTO users (full_name, phone, email, password_hash, salt) 
VALUES ('Test User', '+1234567890', 'test@example.com', 'hash', 'salt')
"

# Query test user
wrangler d1 execute pulsecheck-db --command="SELECT * FROM users WHERE phone='+1234567890'"
```

---

## Workers Configuration

### 1. Update wrangler.toml

Located at: `pulsecheck-api/wrangler.toml`

```toml
name = "pulsecheck-api"
main = "src/index.js"
compatibility_date = "2024-01-01"
compatibility_flags = ["nodejs_compat"]

[[d1_databases]]
binding = "DB"
database_name = "pulsecheck-db"
database_id = "4bbb6c23-3994-45f9-abce-9b2fc906f21b"  # Replace with your database ID

[vars]
ENVIRONMENT = "production"
API_VERSION = "1.0"
CORS_ORIGIN = "*"

[build]
command = ""
watch_dirs = ["src"]

[env.staging]
name = "pulsecheck-api-staging"
vars = { ENVIRONMENT = "staging" }

[env.development]
name = "pulsecheck-api-dev"
vars = { ENVIRONMENT = "development" }
```

**Configuration Options:**
- `name`: Worker name (appears in dashboard)
- `main`: Entry point file
- `compatibility_date`: Cloudflare runtime version
- `binding`: Database binding name (use "DB" in code: `env.DB`)
- `database_id`: Your D1 database ID

### 2. Project Structure

```
pulsecheck-api/
├── src/
│   ├── index.js           # Main entry point
│   ├── routes/            # Route handlers
│   │   ├── users.js       # User endpoints
│   │   ├── contacts.js    # Contact endpoints
│   │   ├── alerts.js      # Alert endpoints
│   │   ├── notifications.js
│   │   ├── videos.js
│   │   ├── location.js
│   │   ├── fcm.js
│   │   └── sessions.js
│   ├── middleware/        # Middleware functions
│   │   ├── auth.js        # Session validation
│   │   └── cors.js        # CORS headers
│   └── utils/             # Utility functions
│       ├── validation.js  # Input validation
│       ├── password.js    # Password hashing
│       └── response.js    # Response formatting
├── wrangler.toml          # Cloudflare config
├── package.json           # Node dependencies
└── README.md              # API documentation
```

---

## Deployment Process

### Development Deployment

For testing without affecting production:

```bash
cd pulsecheck-api

# Deploy to staging environment
npm run deploy:staging

# Or with wrangler directly
wrangler deploy --env staging
```

### Production Deployment

**Pre-deployment Checklist:**
- ✅ Database schema initialized
- ✅ All tests passing
- ✅ Environment variables configured
- ✅ CORS settings verified
- ✅ Code reviewed and committed

```bash
cd pulsecheck-api

# Deploy to production
npm run deploy

# Or with wrangler directly
wrangler deploy
```

**Expected output:**
```
Total Upload: 58.53 KiB / gzip: 8.49 KiB
Uploaded pulsecheck-api (1.87 sec)
Published pulsecheck-api (0.32 sec)
  https://pulsecheck-api.pulsecheck-mark.workers.dev
Current Deployment ID: a1778b4c-9a08-4c9c-9be1-221fb06c0eb5
```

**Save the deployment details:**
- URL: `https://pulsecheck-api.YOUR_SUBDOMAIN.workers.dev`
- Deployment ID: For rollback purposes

### Verify Deployment

```bash
# Test health endpoint
curl https://pulsecheck-api.pulsecheck-mark.workers.dev/api

# Expected response:
{
  "name": "PulseCheck API",
  "version": "1.0.0",
  "status": "operational",
  "timestamp": 1730764800
}
```

---

## Environment Variables

### Configure Secrets

For sensitive data (API keys, tokens):

```bash
# Set Firebase Server Key (for FCM push notifications)
wrangler secret put FCM_SERVER_KEY
# Enter your Firebase server key when prompted

# Set encryption key (if needed)
wrangler secret put ENCRYPTION_KEY

# Set SMTP credentials (for email alerts)
wrangler secret put SMTP_PASSWORD
```

**List configured secrets:**
```bash
wrangler secret list
```

### Configure Variables

For non-sensitive configuration:

```bash
# Edit wrangler.toml [vars] section
[vars]
ENVIRONMENT = "production"
API_VERSION = "1.0"
CORS_ORIGIN = "*"
SESSION_EXPIRY_HOURS = "720"
```

---

## Monitoring & Logging

### View Live Logs

```bash
cd pulsecheck-api

# Stream live logs
npm run tail

# Or with wrangler
wrangler tail

# Filter by status code
wrangler tail --status error

# Filter by method
wrangler tail --method POST
```

### View Deployment History

```bash
# List all deployments
wrangler deployments list

# View specific deployment
wrangler deployments view DEPLOYMENT_ID
```

### Cloudflare Dashboard

1. Navigate to: https://dash.cloudflare.com
2. Select your account
3. Go to **Workers & Pages**
4. Click **pulsecheck-api**

**Dashboard features:**
- Request volume graphs
- Error rate monitoring
- CPU time usage
- Deployment history
- Real-time logs

### Analytics

**Key Metrics:**
- **Requests**: Total API calls
- **Errors**: 5xx and 4xx responses
- **Duration**: P50, P99 response times
- **CPU Time**: Execution time per request

**Access analytics:**
```bash
wrangler tail --format json > logs.json
```

---

## Troubleshooting

### Common Issues

#### 1. Database Connection Errors

**Error:** `D1_ERROR: binding DB not found`

**Solution:**
```bash
# Verify wrangler.toml has correct binding
[[d1_databases]]
binding = "DB"
database_id = "YOUR_DATABASE_ID"

# Redeploy
wrangler deploy
```

#### 2. Schema Not Initialized

**Error:** `no such table: users`

**Solution:**
```bash
# Re-run schema initialization
wrangler d1 execute pulsecheck-db --file=./schema.sql
```

#### 3. Authentication Failures

**Error:** `401 Unauthorized`

**Causes:**
- Missing X-Session-Token header
- Expired session token
- Invalid token format

**Solution:**
```bash
# Test login to get new token
curl -X POST https://your-api.workers.dev/api/users/login \
  -H "Content-Type: application/json" \
  -d '{"phone":"+1234567890","password":"test123"}'
```

#### 4. CORS Issues

**Error:** Browser shows CORS blocked

**Solution:**
Check CORS headers in response:
```bash
curl -I https://your-api.workers.dev/api
```

Should include:
```
Access-Control-Allow-Origin: *
Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS
```

#### 5. Rate Limit Exceeded

**Error:** `429 Too Many Requests`

**Solution:**
- Upgrade Cloudflare plan
- Implement caching
- Optimize API calls

### Debug Mode

Enable verbose logging:

```javascript
// In src/index.js
console.log('Request:', {
  method: request.method,
  url: request.url,
  headers: Object.fromEntries(request.headers)
});
```

Then view logs:
```bash
wrangler tail
```

---

## Rollback Procedure

### Rollback to Previous Deployment

```bash
# List deployments
wrangler deployments list

# Output shows:
# ID: abc123 (current)
# ID: xyz789 (previous)

# Rollback to previous
wrangler rollback xyz789
```

### Rollback Database Schema

**Not directly supported.** Use migrations:

```sql
-- Create rollback migration
-- migration_rollback.sql
DROP TABLE IF EXISTS video_sharing;
ALTER TABLE users DROP COLUMN new_column;
```

```bash
wrangler d1 execute pulsecheck-db --file=./migration_rollback.sql
```

### Emergency Rollback

If API is completely broken:

```bash
# 1. Suspend Worker
wrangler delete pulsecheck-api

# 2. Fix issues locally

# 3. Redeploy
wrangler deploy
```

---

## Production Checklist

### Pre-Deployment

- [ ] All unit tests passing
- [ ] Database schema up to date
- [ ] Environment variables configured
- [ ] Secrets (API keys) set
- [ ] CORS policy reviewed
- [ ] Rate limiting configured
- [ ] Error handling tested
- [ ] Code reviewed and approved
- [ ] Backup of current deployment ID saved

### Post-Deployment

- [ ] Health check endpoint responding
- [ ] Test user registration
- [ ] Test user login
- [ ] Test protected endpoints
- [ ] Test SOS alert creation
- [ ] Test location tracking
- [ ] Monitor logs for errors
- [ ] Check analytics dashboard
- [ ] Update documentation
- [ ] Notify team of deployment

### Security Checklist

- [ ] Password hashing enabled (SHA-256 + salt)
- [ ] Session tokens use crypto.randomUUID()
- [ ] SQL injection protection (prepared statements)
- [ ] Input validation on all endpoints
- [ ] HTTPS only (enforced by Cloudflare)
- [ ] Secrets not in code/config files
- [ ] Rate limiting configured
- [ ] CORS restricted to allowed origins

---

## Custom Domain (Optional)

### Setup Custom Domain

1. **Add domain to Cloudflare:**
   - Go to Cloudflare Dashboard
   - Add your domain (e.g., api.pulsecheck.app)
   - Update nameservers

2. **Configure Worker route:**
   ```bash
   wrangler route add api.pulsecheck.app/* pulsecheck-api
   ```

3. **Update wrangler.toml:**
   ```toml
   [env.production]
   routes = [
     { pattern = "api.pulsecheck.app/*", zone_name = "pulsecheck.app" }
   ]
   ```

4. **Deploy:**
   ```bash
   wrangler deploy
   ```

5. **Test:**
   ```bash
   curl https://api.pulsecheck.app/api
   ```

---

## Performance Optimization

### Caching Strategies

**Cache API responses:**
```javascript
// In Workers code
const cache = await caches.default;
const cacheKey = new Request(request.url);
let response = await cache.match(cacheKey);

if (!response) {
  response = await handleRequest(request);
  await cache.put(cacheKey, response.clone());
}
```

### Database Optimization

**Use indexes:**
```sql
CREATE INDEX idx_users_phone ON users(phone);
CREATE INDEX idx_alerts_user ON alert_history(user_id);
CREATE INDEX idx_location_alert ON location_updates(alert_id);
```

**Use prepared statements:**
```javascript
// Good
const user = await env.DB.prepare(
  'SELECT * FROM users WHERE phone = ?'
).bind(phone).first();

// Bad
const user = await env.DB.prepare(
  `SELECT * FROM users WHERE phone = '${phone}'`
).first();
```

---

## Maintenance

### Regular Tasks

**Weekly:**
- Review error logs
- Check analytics for anomalies
- Verify backup status

**Monthly:**
- Review and optimize slow queries
- Update dependencies
- Review security logs

**Quarterly:**
- Performance audit
- Security audit
- Capacity planning

### Database Maintenance

**View database size:**
```bash
wrangler d1 execute pulsecheck-db --command="
SELECT 
  SUM(pgsize) as total_size 
FROM dbstat
"
```

**Clean old sessions:**
```sql
DELETE FROM sessions 
WHERE expires_at < strftime('%s', 'now') * 1000;
```

---

## Support & Resources

**Documentation:**
- [Cloudflare Workers Docs](https://developers.cloudflare.com/workers/)
- [D1 Database Docs](https://developers.cloudflare.com/d1/)
- [Wrangler CLI Docs](https://developers.cloudflare.com/workers/wrangler/)

**Community:**
- [Cloudflare Discord](https://discord.gg/cloudflaredev)
- [Community Forum](https://community.cloudflare.com/)

**API Documentation:**
- [API_DOCUMENTATION.md](API_DOCUMENTATION.md)
- [API_TESTING.md](pulsecheck-api/API_TESTING.md)

---

## Current Production Status

**Deployment Details:**
- **URL:** https://pulsecheck-api.pulsecheck-mark.workers.dev
- **Deployment ID:** a1778b4c-9a08-4c9c-9be1-221fb06c0eb5
- **Database ID:** 4bbb6c23-3994-45f9-abce-9b2fc906f21b
- **Deployed:** 2026-11-04T22:44:00.357Z
- **Status:** ✅ Operational
- **Endpoints:** 34 REST endpoints
- **Response Time:** ~1.41s average

---

**Last Updated:** November 4, 2026  
**Version:** 1.1.0  
**Maintained by:** PulseCheck Development Team
