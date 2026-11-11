# PulseCheck Project Structure

**Last Updated:** November 2024  
**Version:** 1.1

---

## 📁 Root Directory Structure

```
Pulse_Check/
├── .agents/                    # Agent workflow artifacts
├── .git/                       # Git repository
├── .gradle/                    # Gradle build cache
├── .idea/                      # IntelliJ IDEA config
├── .kiro/                      # Kiro IDE settings
│   ├── hooks/                  # Agent hooks
│   ├── settings/               # IDE settings
│   └── workflows/              # Workflow definitions
├── .kotlin/                    # Kotlin compiler cache
├── .vscode/                    # VS Code settings
├── .worktrees/                 # Git worktrees for parallel development
├── .wrangler/                  # Wrangler CLI cache
├── app/                        # Android application source
├── build/                      # Gradle build output
├── builds/                     # ⭐ Release APKs
│   └── PulseCheck_v1.1_D1.apk
├── docs/                       # ⭐ Documentation
│   ├── api/                    # API documentation
│   ├── database/               # Database documentation
│   ├── deployment/             # Deployment guides
│   └── presentations/          # Presentation materials
├── gradle/                     # Gradle wrapper
├── pulsecheck-api/             # Cloudflare Workers API
├── supabase/                   # Supabase configuration
├── .env                        # Environment variables (DO NOT COMMIT)
├── .env.example                # Example environment config
├── .gitignore                  # Git ignore rules
├── build.gradle.kts            # Root build configuration
├── CHANGELOG.md                # Version history
├── gradle.properties           # Gradle properties
├── gradlew                     # Gradle wrapper script (Unix)
├── gradlew.bat                 # Gradle wrapper script (Windows)
├── local.properties            # Local SDK paths (DO NOT COMMIT)
├── README.md                   # Main project documentation
├── ROADMAP.md                  # Development roadmap
└── settings.gradle.kts         # Gradle settings
```

---

## 📂 Key Directories Explained

### `/app/` - Android Application

```
app/
├── build/                      # Build outputs
│   └── outputs/
│       └── apk/
│           └── debug/          # Debug APK location
├── src/
│   ├── androidTest/            # Instrumented tests
│   ├── main/
│   │   ├── assets/             # App assets (map.html)
│   │   ├── kotlin/             # Kotlin source code
│   │   │   └── com/example/pulsecheck/
│   │   │       ├── About_profile.kt
│   │   │       ├── AlertHistoryAdapter.kt
│   │   │       ├── ContactAdapter.kt
│   │   │       ├── Contacts.kt
│   │   │       ├── EmailJsSender.kt
│   │   │       ├── FirebaseManager.kt
│   │   │       ├── History.kt
│   │   │       ├── Location.kt
│   │   │       ├── Login.kt
│   │   │       ├── NavHelper.kt
│   │   │       ├── Notification.kt
│   │   │       ├── Registration.kt
│   │   │       ├── SessionManager.kt
│   │   │       ├── SosEmailSender.kt
│   │   │       ├── SosSupabaseHelper.kt
│   │   │       ├── Splash.kt
│   │   │       ├── UserDatabaseHelper.kt
│   │   │       ├── Welcome.kt
│   │   │       ├── add_contact.kt
│   │   │       ├── contact.kt
│   │   │       ├── edit_contact.kt
│   │   │       ├── home.kt
│   │   │       └── onboarding.kt
│   │   ├── res/                # Android resources
│   │   │   ├── anim/           # Animations
│   │   │   ├── drawable/       # Images and vector graphics
│   │   │   ├── layout/         # XML layouts
│   │   │   ├── mipmap/         # App icons
│   │   │   ├── values/         # Strings, colors, dimensions
│   │   │   └── xml/            # XML configurations
│   │   └── AndroidManifest.xml # App manifest
│   └── test/                   # Unit tests
├── build.gradle.kts            # App build configuration
├── google-services.json        # Firebase config (DO NOT COMMIT)
└── proguard-rules.pro          # ProGuard rules
```

---

### `/docs/` - Documentation Hub

```
docs/
├── api/
│   ├── API_DOCUMENTATION.md              # Complete API reference
│   └── CLOUDFLARE_API_INTEGRATION.md     # API integration guide
├── database/
│   ├── D1_MIGRATION.md                   # Migration guide to D1
│   ├── D1_TESTING_REPORT.md              # Test results
│   └── schema.sql                        # Database schema
├── deployment/
│   └── DEPLOYMENT.md                     # Deployment instructions
└── presentations/
    ├── PRESENTATION_OBJECTIVES.md        # Presentation goals
    ├── PRE_PRESENTATION_TASKS.md         # Task checklist
    └── demo_video.mp4                    # Demo video
```

---

### `/pulsecheck-api/` - Cloudflare Workers API

```
pulsecheck-api/
├── node_modules/               # Dependencies
├── src/
│   └── index.js                # API entry point
├── package.json                # Node dependencies
├── package-lock.json           # Dependency lock file
└── wrangler.toml               # Cloudflare config
```

---

### `/supabase/` - Supabase Configuration

```
supabase/
├── config.toml                 # Supabase configuration
└── migrations/                 # Database migrations
```

---

### `/builds/` - Release APKs

```
builds/
├── PulseCheck_v1.0.apk         # Version 1.0
├── PulseCheck_v1.1_D1.apk      # Version 1.1 with D1
└── PulseCheck_v1.1_Presentation.apk  # Presentation build (pending)
```

---

### `/.kiro/` - Kiro IDE Settings

```
.kiro/
├── hooks/                      # Automation hooks
│   └── *.json                  # Hook configurations
├── settings/
│   └── mcp.json                # Model Context Protocol config
└── workflows/
    └── ui-design-system        # UI design system rules
```

---

## 📄 Important Files

### Configuration Files

| File | Purpose | Commit? |
|------|---------|---------|
| `.env` | Environment variables (secrets) | ❌ NO |
| `.env.example` | Example environment template | ✅ YES |
| `google-services.json` | Firebase configuration | ❌ NO |
| `local.properties` | Android SDK paths | ❌ NO |
| `wrangler.toml` | Cloudflare Workers config | ✅ YES |
| `build.gradle.kts` | Build configuration | ✅ YES |
| `settings.gradle.kts` | Gradle settings | ✅ YES |

### Documentation Files

| File | Purpose | Location |
|------|---------|----------|
| `README.md` | Main project docs | Root |
| `CHANGELOG.md` | Version history | Root |
| `ROADMAP.md` | Future plans | Root |
| `API_DOCUMENTATION.md` | API reference | docs/api/ |
| `D1_MIGRATION.md` | Database migration | docs/database/ |
| `PRESENTATION_OBJECTIVES.md` | Presentation goals | docs/presentations/ |

---

## 🔧 Build Artifacts

### Generated Directories (NOT COMMITTED)

```
.gradle/                        # Gradle cache
.kotlin/                        # Kotlin cache
app/build/                      # Android build outputs
build/                          # Root build outputs
node_modules/                   # Node dependencies (in pulsecheck-api/)
.wrangler/                      # Wrangler cache
.worktrees/                     # Git worktrees
```

### Committed Build Artifacts

```
builds/                         # Release APKs (selectively committed)
├── *.apk                       # Released APKs only
└── README.md                   # Build notes
```

---

## 🎨 Resource Organization

### Android Resources (`app/src/main/res/`)

```
res/
├── anim/                       # Animations
│   ├── slide_in_left.xml
│   ├── slide_in_right.xml
│   ├── slide_out_left.xml
│   └── slide_out_right.xml
├── drawable/                   # Graphics (79 files)
│   ├── bg_*.xml                # Background shapes
│   ├── ic_*.xml                # Icons
│   ├── *.png                   # Raster images
│   └── selector_*.xml          # State selectors
├── layout/                     # XML layouts
│   ├── activity_*.xml          # Activity layouts
│   ├── fragment_*.xml          # Fragment layouts (if any)
│   └── item_*.xml              # RecyclerView items
├── mipmap-*/                   # App icons (various densities)
├── values/
│   ├── colors.xml              # Color tokens
│   ├── dimens.xml              # Dimensions
│   ├── strings.xml             # String resources
│   ├── styles.xml              # Styles
│   └── themes.xml              # App themes
├── values-night/               # Dark mode values
└── xml/
    ├── backup_rules.xml
    └── data_extraction_rules.xml
```

---

## 📦 Dependencies

### Android Dependencies (app/build.gradle.kts)
- AndroidX Core, AppCompat, Material
- ConstraintLayout
- MapLibre Android SDK
- Supabase Kotlin Client
- Retrofit (for D1 API)
- Firebase Cloud Messaging
- JavaMail for SMTP
- OkHttp for networking

### API Dependencies (pulsecheck-api/package.json)
- @cloudflare/workers-types
- wrangler

---

## 🚀 Build Commands

### Android App
```bash
# Clean build
./gradlew clean

# Debug build
./gradlew assembleDebug

# Release build (requires signing)
./gradlew assembleRelease

# Install on device
./gradlew installDebug

# Run tests
./gradlew test
```

### Cloudflare API
```bash
cd pulsecheck-api

# Deploy to Cloudflare
npx wrangler deploy

# Local development
npx wrangler dev

# View logs
npx wrangler tail
```

---

## 📝 Git Workflow

### Branches
- `main` - Stable production code
- `fix/*` - Bug fixes
- `feature/*` - New features
- `release/*` - Release candidates

### Worktrees
Located in `.worktrees/` for parallel development:
- `.worktrees/pre-presentation` - Current presentation prep work
- `.worktrees/feature-*` - Feature development

---

## 🔒 Security & Secrets

### Files NEVER to Commit
- `.env` - Contains API keys and secrets
- `google-services.json` - Firebase credentials
- `local.properties` - Local SDK paths
- `*.keystore` - Signing keys
- `*.jks` - Java keystores
- Any file with "secret", "key", or "password" in name

### Secret Management
- Use `.env.example` as template
- Store secrets in environment variables
- Use Android BuildConfig for build-time secrets
- Use Cloudflare secrets for API keys
- Never hardcode credentials in source

---

## 📊 Project Statistics

**Language Distribution:**
- Kotlin: ~85%
- XML: ~10%
- JavaScript: ~3%
- SQL: ~2%

**File Count:**
- Kotlin files: ~30
- XML layouts: ~25
- Drawable resources: ~79
- Total lines of code: ~8,000

**APK Size:**
- Debug: ~60 MB
- Release: ~45 MB (estimated with ProGuard)

---

## 🔗 Related Resources

### External Services
- **Cloudflare Workers:** https://pulsecheck-api.pulsecheck-mark.workers.dev
- **Supabase:** https://yfpmsaqxxfrqchkduhta.supabase.co
- **Firebase:** console.firebase.google.com
- **GitHub:** https://github.com/itskramm/Pulse_Check

### Documentation
- Android: https://developer.android.com
- Cloudflare: https://developers.cloudflare.com
- Supabase: https://supabase.com/docs
- MapLibre: https://maplibre.org

---

**Document Version:** 1.0  
**Maintained By:** Development Team  
**Last Review:** November 2024

