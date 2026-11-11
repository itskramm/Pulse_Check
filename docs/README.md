# PulseCheck Documentation Hub

Welcome to the PulseCheck documentation. This directory contains all technical documentation, guides, and reference materials.

---

## 📚 Documentation Index

### 🚀 Getting Started
- [Main README](../README.md) - Project overview and features
- [Project Structure](../PROJECT_STRUCTURE.md) - Complete file organization
- [Roadmap](../ROADMAP.md) - Development plans and timeline

---

## 📡 API Documentation

### API Reference
- **[API Documentation](api/API_DOCUMENTATION.md)** - Complete API endpoint reference
  - Authentication endpoints
  - User management
  - Contact operations
  - Alert creation
  - Location tracking
  - Video metadata
  - Session management

### Integration Guides
- **[Cloudflare API Integration](api/CLOUDFLARE_API_INTEGRATION.md)** - How to integrate with PulseCheck API
  - API setup
  - Authentication flow
  - Request/response formats
  - Error handling
  - Rate limiting

**API URL:** `https://pulsecheck-api.pulsecheck-mark.workers.dev`

---

## 🗄️ Database Documentation

### Migration & Setup
- **[D1 Migration Guide](database/D1_MIGRATION.md)** - Complete migration from SQLite to Cloudflare D1
  - Prerequisites
  - Step-by-step migration
  - Database schema
  - API endpoint creation
  - Android app updates
  - Testing procedures

### Schema & Testing
- **[Database Schema](database/schema.sql)** - Complete SQL schema for D1 database
  - 10 tables: users, contacts, notifications, alert_history, videos, video_sharing, location_updates, fcm_tokens, verification_codes, sessions
  - Foreign key relationships
  - Indexes for performance
  - Triggers for auto-timestamps

- **[D1 Testing Report](database/D1_TESTING_REPORT.md)** - Comprehensive test results
  - 18 tests (17 passed, 1 known issue)
  - Database performance metrics
  - API endpoint testing
  - Security validation
  - Build verification

**Database ID:** `4bbb6c23-3994-45f9-abce-9b2fc906f21b`

---

## 🚀 Deployment Documentation

### Deployment Guides
- **[Deployment Guide](deployment/DEPLOYMENT.md)** - How to deploy PulseCheck
  - Environment setup
  - Cloudflare Workers deployment
  - Android APK building
  - Configuration management
  - Production checklist

### CI/CD (Coming Soon)
- Automated build pipeline
- Testing automation
- Release management

---

## 🎤 Presentation Materials

### Presentation Planning
- **[Presentation Objectives](presentations/PRESENTATION_OBJECTIVES.md)** - Goals and requirements
  - Multi-device tracking demo
  - SOS alert refinements
  - Video recording system
  - Database strategy
  - Network reliability
  - Testing scenarios

- **[Pre-Presentation Tasks](presentations/PRE_PRESENTATION_TASKS.md)** - Implementation checklist
  - Critical changes (must complete)
  - Important changes (should complete)
  - Nice to have features
  - Testing checklist
  - Quick implementation guide

### Media
- **[Demo Video](presentations/demo_video.mp4)** - Application demonstration

---

## 📖 Quick Reference

### Key Technologies
- **Android:** Kotlin, SDK 24-35
- **Database:** Cloudflare D1 (SQLite-compatible)
- **API:** Cloudflare Workers
- **Storage:** Supabase
- **Maps:** MapLibre GL
- **Push:** Firebase Cloud Messaging
- **Email:** JavaMail (SMTP)

### Important Links
- **Production API:** https://pulsecheck-api.pulsecheck-mark.workers.dev
- **Supabase:** https://yfpmsaqxxfrqchkduhta.supabase.co
- **GitHub:** https://github.com/itskramm/Pulse_Check

### File Locations
- **APK Builds:** `/builds/`
- **Source Code:** `/app/src/main/kotlin/`
- **Layouts:** `/app/src/main/res/layout/`
- **API Code:** `/pulsecheck-api/src/`
- **Database Schema:** `/docs/database/schema.sql`

---

## 🎯 Documentation by Role

### For Developers
1. Start with [Project Structure](../PROJECT_STRUCTURE.md)
2. Review [API Documentation](api/API_DOCUMENTATION.md)
3. Check [Database Schema](database/schema.sql)
4. Read [Deployment Guide](deployment/DEPLOYMENT.md)

### For Presenters
1. Review [Presentation Objectives](presentations/PRESENTATION_OBJECTIVES.md)
2. Complete [Pre-Presentation Tasks](presentations/PRE_PRESENTATION_TASKS.md)
3. Watch [Demo Video](presentations/demo_video.mp4)
4. Test all features from checklist

### For QA/Testers
1. Read [D1 Testing Report](database/D1_TESTING_REPORT.md)
2. Follow test scenarios in [Presentation Objectives](presentations/PRESENTATION_OBJECTIVES.md)
3. Use [API Documentation](api/API_DOCUMENTATION.md) for endpoint testing
4. Report issues with reproduction steps

### For System Administrators
1. Follow [Deployment Guide](deployment/DEPLOYMENT.md)
2. Review [D1 Migration Guide](database/D1_MIGRATION.md)
3. Check [API Integration Guide](api/CLOUDFLARE_API_INTEGRATION.md)
4. Monitor production metrics

---

## 📝 Contributing to Documentation

### Adding New Documentation
1. Place files in appropriate directory:
   - API docs → `api/`
   - Database docs → `database/`
   - Deployment guides → `deployment/`
   - Presentation materials → `presentations/`

2. Use markdown format (.md)

3. Update this README.md index

4. Follow naming convention: `TITLE_CASE_WITH_UNDERSCORES.md`

### Documentation Standards
- Use clear, concise language
- Include code examples where applicable
- Add table of contents for long documents
- Use proper markdown formatting
- Include last updated date
- Add diagrams/screenshots when helpful

---

## 🔍 Search Tips

### Finding Information
- **API endpoints:** Check `api/API_DOCUMENTATION.md`
- **Database tables:** See `database/schema.sql`
- **Build instructions:** See `deployment/DEPLOYMENT.md`
- **Feature implementations:** See `presentations/PRESENTATION_OBJECTIVES.md`
- **Test results:** See `database/D1_TESTING_REPORT.md`

### Common Questions
- **How do I deploy?** → [Deployment Guide](deployment/DEPLOYMENT.md)
- **What's the API URL?** → https://pulsecheck-api.pulsecheck-mark.workers.dev
- **Where's the database schema?** → [schema.sql](database/schema.sql)
- **How do I test?** → [D1 Testing Report](database/D1_TESTING_REPORT.md)
- **What's changing?** → [Presentation Objectives](presentations/PRESENTATION_OBJECTIVES.md)

---

## 📧 Contact

For documentation questions or suggestions:
- Create an issue on GitHub
- Contact the development team
- Review existing documentation first

---

**Documentation Hub Maintained By:** Development Team  
**Last Updated:** November 2024  
**Version:** 1.1
