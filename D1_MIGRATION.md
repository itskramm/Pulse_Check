# PulseCheck D1 Migration Guide

This guide walks through migrating PulseCheck from local SQLite to Cloudflare D1 database.

## Overview

**What is D1?**
- Cloudflare's serverless SQL database built on SQLite
- Globally distributed with automatic replication
- Accessible from Cloudflare Workers
- SQL-compatible with existing SQLite queries

**Migration Goals:**
- Replace local SQLite databases with cloud-based D1
- Maintain all existing functionality
- Enable multi-device data sync
- Prepare for real-time features (live location, push notifications)

## Prerequisites

1. **Cloudflare Account**
   - Sign up at https://dash.cloudflare.com/sign-up
   - Free tier includes D1 database

2. **Cloudflare CLI (`cf`)**
   ```bash
   # Install via npm
   npm install -g @cloudflare/cf-cli
   
   # Or using brew
   brew install cloudflare/tap/cf
   
   # Login to your Cloudflare account
   cf login
   ```

3. **Node.js and npm**
   - Required for Cloudflare Workers development

## Step 1: Create D1 Database

```bash
# Navigate to project directory
cd /Users/mark/Pulse_Check

# Create a new D1 database
cf d1 create pulsecheck-db

# Output will show your database ID
# Save this for configuration: <DATABASE_ID>
```

**Example Output:**
```
✅ Successfully created DB 'pulsecheck-db'
Created your database using D1's new storage backend!

[[d1_databases]]
binding = "DB"
database_name = "pulsecheck-db"
database_id = "<your-database-id-here>"
```

## Step 2: Initialize Database Schema

```bash
# Execute the schema.sql file to create all tables
cf d1 execute pulsecheck-db --file=./schema.sql

# Verify tables were created
cf d1 execute pulsecheck-db --command="SELECT name FROM sqlite_master WHERE type='table'"
```

**Expected Tables:**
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

## Step 3: Create Cloudflare Workers Project

```bash
# Create a new Workers project for API
mkdir pulsecheck-api
cd pulsecheck-api

# Initialize npm project
npm init -y

# Install dependencies
npm install @cloudflare/workers-types
npm install -D wrangler
```

## Step 4: Configure Workers

Create `wrangler.toml` in the `pulsecheck-api` directory:

```toml
name = "pulsecheck-api"
main = "src/index.js"
compatibility_date = "2024-01-01"

[[d1_databases]]
binding = "DB"
database_name = "pulsecheck-db"
database_id = "<your-database-id-here>"

[vars]
ENVIRONMENT = "production"
API_VERSION = "v1"
```

## Step 5: Create API Endpoints

Create `src/index.js`:

```javascript
export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;
    
    // CORS headers
    const corsHeaders = {
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Methods': 'GET, POST, PUT, DELETE, OPTIONS',
      'Access-Control-Allow-Headers': 'Content-Type, Authorization',
    };
    
    if (request.method === 'OPTIONS') {
      return new Response(null, { headers: corsHeaders });
    }
    
    try {
      // Route handling
      if (path.startsWith('/api/users')) {
        return handleUsers(request, env, corsHeaders);
      } else if (path.startsWith('/api/contacts')) {
        return handleContacts(request, env, corsHeaders);
      } else if (path.startsWith('/api/alerts')) {
        return handleAlerts(request, env, corsHeaders);
      } else if (path.startsWith('/api/notifications')) {
        return handleNotifications(request, env, corsHeaders);
      } else if (path.startsWith('/api/videos')) {
        return handleVideos(request, env, corsHeaders);
      }
      
      return new Response('Not Found', { status: 404, headers: corsHeaders });
    } catch (error) {
      return new Response(JSON.stringify({ error: error.message }), {
        status: 500,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' }
      });
    }
  }
};

// Example: User registration
async function handleUsers(request, env, corsHeaders) {
  const { DB } = env;
  const url = new URL(request.url);
  
  if (request.method === 'POST' && url.pathname === '/api/users/register') {
    const body = await request.json();
    const { full_name, phone, email, password_hash, salt, gender } = body;
    
    // Insert user into D1
    const result = await DB.prepare(
      `INSERT INTO users (full_name, phone, email, password_hash, salt, gender)
       VALUES (?, ?, ?, ?, ?, ?)
       RETURNING id, full_name, phone, email, gender`
    ).bind(full_name, phone, email, password_hash, salt, gender).first();
    
    return new Response(JSON.stringify({ success: true, user: result }), {
      status: 201,
      headers: { ...corsHeaders, 'Content-Type': 'application/json' }
    });
  }
  
  if (request.method === 'POST' && url.pathname === '/api/users/login') {
    const body = await request.json();
    const { phone, password_hash } = body;
    
    // Query user from D1
    const user = await DB.prepare(
      `SELECT id, full_name, phone, email, password_hash, salt, gender
       FROM users WHERE phone = ?`
    ).bind(phone).first();
    
    if (!user) {
      return new Response(JSON.stringify({ error: 'User not found' }), {
        status: 404,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' }
      });
    }
    
    // Verify password (client should send hashed password)
    if (user.password_hash === password_hash) {
      return new Response(JSON.stringify({ success: true, user: {
        id: user.id,
        full_name: user.full_name,
        phone: user.phone,
        email: user.email,
        gender: user.gender
      }}), {
        status: 200,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' }
      });
    } else {
      return new Response(JSON.stringify({ error: 'Invalid password' }), {
        status: 401,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' }
      });
    }
  }
  
  return new Response('Method Not Allowed', { status: 405, headers: corsHeaders });
}

// TODO: Implement handleContacts, handleAlerts, handleNotifications, handleVideos
async function handleContacts(request, env, corsHeaders) {
  // Contact CRUD operations
  return new Response('Not Implemented', { status: 501, headers: corsHeaders });
}

async function handleAlerts(request, env, corsHeaders) {
  // Alert history operations
  return new Response('Not Implemented', { status: 501, headers: corsHeaders });
}

async function handleNotifications(request, env, corsHeaders) {
  // Notification operations
  return new Response('Not Implemented', { status: 501, headers: corsHeaders });
}

async function handleVideos(request, env, corsHeaders) {
  // Video metadata operations
  return new Response('Not Implemented', { status: 501, headers: corsHeaders });
}
```

## Step 6: Deploy API to Cloudflare

```bash
cd pulsecheck-api

# Deploy to Cloudflare
npx wrangler deploy

# Output will show your API URL
# Example: https://pulsecheck-api.<your-subdomain>.workers.dev
```

## Step 7: Update Android App

### Add Retrofit for API calls

Update `app/build.gradle.kts`:

```kotlin
dependencies {
    // Existing dependencies...
    
    // Retrofit for HTTP API calls
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.11.0")
}
```

### Create API service interface

Create `app/src/main/kotlin/com/example/pulsecheck/api/PulseCheckApi.kt`:

```kotlin
package com.example.pulsecheck.api

import retrofit2.Response
import retrofit2.http.*

data class RegisterRequest(
    val full_name: String,
    val phone: String,
    val email: String,
    val password_hash: String,
    val salt: String,
    val gender: String?
)

data class LoginRequest(
    val phone: String,
    val password_hash: String
)

data class UserResponse(
    val id: Int,
    val full_name: String,
    val phone: String,
    val email: String,
    val gender: String?
)

data class ApiResponse<T>(
    val success: Boolean,
    val user: T?,
    val error: String?
)

interface PulseCheckApi {
    @POST("api/users/register")
    suspend fun register(@Body request: RegisterRequest): Response<ApiResponse<UserResponse>>
    
    @POST("api/users/login")
    suspend fun login(@Body request: LoginRequest): Response<ApiResponse<UserResponse>>
    
    @GET("api/contacts/{userId}")
    suspend fun getContacts(@Path("userId") userId: Int): Response<List<Contact>>
    
    @POST("api/contacts")
    suspend fun addContact(@Body contact: Contact): Response<ApiResponse<Contact>>
    
    @GET("api/notifications/{userId}")
    suspend fun getNotifications(@Path("userId") userId: Int): Response<List<Notification>>
    
    @POST("api/alerts")
    suspend fun createAlert(@Body alert: AlertHistoryItem): Response<ApiResponse<AlertHistoryItem>>
    
    @GET("api/videos/{userId}")
    suspend fun getVideos(@Path("userId") userId: Int): Response<List<VideoMetadata>>
}
```

### Create Retrofit instance

Create `app/src/main/kotlin/com/example/pulsecheck/api/RetrofitClient.kt`:

```kotlin
package com.example.pulsecheck.api

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {
    private const val BASE_URL = "https://pulsecheck-api.<your-subdomain>.workers.dev/"
    
    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }
    
    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    
    private val retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
    
    val api: PulseCheckApi = retrofit.create(PulseCheckApi::class.java)
}
```

### Update DatabaseHelpers to use API

Example: Update `UserDatabaseHelper.kt`:

```kotlin
class UserDatabaseHelper(context: Context) {
    private val api = RetrofitClient.api
    
    suspend fun registerUser(
        fullName: String,
        phone: String,
        email: String,
        password: String,
        gender: String?
    ): Long {
        // Generate salt and hash password
        val salt = generateSalt()
        val passwordHash = hashPassword(password, salt)
        
        // Call API instead of local database
        val request = RegisterRequest(fullName, phone, email, passwordHash, salt, gender)
        val response = api.register(request)
        
        if (response.isSuccessful && response.body()?.success == true) {
            val user = response.body()?.user
            // Store user ID locally if needed
            return user?.id?.toLong() ?: -1L
        }
        
        return -1L
    }
    
    suspend fun loginUser(phone: String, password: String): User? {
        // Get salt from server first, then hash password
        // For now, simplified version
        val passwordHash = hashPassword(password, "") // Need to get salt first
        
        val request = LoginRequest(phone, passwordHash)
        val response = api.login(request)
        
        if (response.isSuccessful && response.body()?.success == true) {
            val userData = response.body()?.user
            return User(
                userData?.id ?: 0,
                userData?.full_name ?: "",
                userData?.phone ?: "",
                userData?.email ?: "",
                "",
                "",
                userData?.gender
            )
        }
        
        return null
    }
    
    // Keep password hashing functions
    private fun generateSalt(): String {
        val random = SecureRandom()
        val salt = ByteArray(16)
        random.nextBytes(salt)
        return salt.joinToString("") { "%02x".format(it) }
    }
    
    private fun hashPassword(password: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val input = "$password$salt".toByteArray()
        val hash = md.digest(input)
        return hash.joinToString("") { "%02x".format(it) }
    }
}
```

## Step 8: Data Migration (Optional)

If you have existing SQLite data to migrate:

```bash
# Export existing SQLite data
# (Run from Android device or emulator)
adb pull /data/data/com.example.pulsecheck/databases/user_database.db ./backup/
adb pull /data/data/com.example.pulsecheck/databases/contacts.db ./backup/
adb pull /data/data/com.example.pulsecheck/databases/notifications.db ./backup/
adb pull /data/data/com.example.pulsecheck/databases/alert_history.db ./backup/

# Create migration script (migrate.js)
# This script reads SQLite files and inserts into D1
# Use Node.js with better-sqlite3 package
```

## Step 9: Testing

1. **Test Database Schema**
   ```bash
   # Query users table
   cf d1 execute pulsecheck-db --command="SELECT * FROM users LIMIT 5"
   
   # Query contacts table
   cf d1 execute pulsecheck-db --command="SELECT * FROM contacts LIMIT 5"
   ```

2. **Test API Endpoints**
   ```bash
   # Test registration
   curl -X POST https://pulsecheck-api.<your-subdomain>.workers.dev/api/users/register \
     -H "Content-Type: application/json" \
     -d '{
       "full_name": "Test User",
       "phone": "+1234567890",
       "email": "test@example.com",
       "password_hash": "hash_here",
       "salt": "salt_here",
       "gender": "Male"
     }'
   
   # Test login
   curl -X POST https://pulsecheck-api.<your-subdomain>.workers.dev/api/users/login \
     -H "Content-Type: application/json" \
     -d '{
       "phone": "+1234567890",
       "password_hash": "hash_here"
     }'
   ```

3. **Test Android App**
   - Build and run the updated app
   - Test registration flow
   - Test login flow
   - Test contact management
   - Test SOS alert creation
   - Verify data persistence across devices

## Security Considerations

1. **Authentication**
   - Implement JWT tokens for API authentication
   - Add session management
   - Use HTTPS only (Cloudflare provides automatic SSL)

2. **Password Security**
   - Continue using SHA-256 with salt
   - Consider upgrading to bcrypt or Argon2 in future versions
   - Never send plain text passwords

3. **API Security**
   - Add rate limiting
   - Implement request validation
   - Use Cloudflare WAF for protection
   - Add API key authentication for sensitive endpoints

4. **Data Privacy**
   - Encrypt sensitive data before storing in D1
   - Implement proper access controls
   - Add audit logging
   - Comply with GDPR/privacy regulations

## Advantages of D1 Migration

✅ **Multi-device sync** - Access data from any device
✅ **Cloud backup** - Automatic data backup and replication
✅ **Real-time features** - Enable live location sharing
✅ **Scalability** - Handle growing user base
✅ **Global distribution** - Low latency worldwide
✅ **Cost-effective** - Cloudflare's generous free tier
✅ **No server maintenance** - Serverless architecture

## Next Steps

1. ✅ Create D1 database schema
2. ⏳ Deploy Cloudflare Workers API
3. ⏳ Update Android app to use API
4. ⏳ Implement complete CRUD operations
5. ⏳ Add authentication and session management
6. ⏳ Migrate existing data (if any)
7. ⏳ Test thoroughly
8. ⏳ Deploy to production

## Resources

- [Cloudflare D1 Documentation](https://developers.cloudflare.com/d1/)
- [Cloudflare Workers Documentation](https://developers.cloudflare.com/workers/)
- [D1 Query Guide](https://developers.cloudflare.com/d1/platform/client-api/)
- [Workers Best Practices](https://developers.cloudflare.com/workers/learning/best-practices/)

## Support

For issues or questions:
- Check Cloudflare Discord: https://discord.gg/cloudflaredev
- Cloudflare Community: https://community.cloudflare.com/
- GitHub Issues: [Your repository]
