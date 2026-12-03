# Railway + Supabase + R2

Railway runs the existing HTTP API on Node 22. Supabase Postgres stores accounts,
sessions, contacts, alerts, location, video metadata and upload jobs in the private
`pulsecheck` schema. R2 stores video bytes in `pulsecheck-emergency-videos`.
This preserves existing phone/password login; it does not switch to Supabase Auth.
Firebase remains available for push notifications.

## Deploy with the CLIs

The linked Supabase project is `yfpmsaqxxfrqchkduhta`. The Railway target is service
`Pulse_Check` in project `sincere-art`, production environment.

1. Apply `server/schema.sql` using `supabase db query --linked --file
   pulsecheck-api/server/schema.sql` from the repository root (once only).
2. Configure Railway variables from `.env.example`. Use a dedicated Supabase
   Postgres login with USAGE on schema `pulsecheck`, SELECT/INSERT/UPDATE/DELETE
   on its tables and USAGE/SELECT on its sequences. Use the Supabase session pooler
   connection with certificate verification. Keep passwords out of source control.
3. Issue R2 S3 credentials restricted to Object Read & Write for the existing bucket.
   Wrangler OAuth credentials are not S3 access keys. Set secrets using Railway's
   dashboard or `railway variable set NAME --stdin --skip-deploys`.
   Set `PUBLIC_API_URL` to the Railway public domain. `FCM_SERVICE_ACCOUNT_JSON` is
   configured for Firebase project `pulsecheck-prod-2026-12-03` and is used only by
   Railway for FCM HTTP v1. Set `SMTPFAST_API_KEY` and a provider-verified
   `SMTP_FROM_EMAIL` for server-side video email; otherwise the Android client can
   use its configured Gmail App Password. Keep secrets in Railway variables.
   Optional scripted SOS calls use Twilio. Configure `TWILIO_ACCOUNT_SID`,
   `TWILIO_API_KEY_SID`, `TWILIO_API_KEY_SECRET`, and `TWILIO_CALLER_ID` in Railway.
   Calls go to the account's saved emergency contacts in parallel with handset
   calls and use the same spoken SOS script. The caller ID must be a Twilio number
   or verified outgoing caller ID. Philippines caller ID delivery from a registered
   +63 number is best effort; Twilio cannot call emergency-service numbers. Mobile
   calls are usage billed, so check current pricing before enabling this path.
4. The legacy D1 rows have been reconciled into `pulsecheck` and verified with
   `python3 pulsecheck-api/server/migrate-d1.py --verify`. D1 remains intact as a
   rollback copy. For later backfills, pause writes to the old Worker, verify first,
   then use `--apply`; it upserts by ID and does not delete target-only rows.
5. From `pulsecheck-api`, run `npm test`. Review `railway config plan` for the
   generated `.railway/railway.ts` (variables remain unmanaged), then apply it with
   `railway config apply` before `railway up` and `railway domain`. If the service
   still has a legacy Config File path, use `railway config migrate cutover` only
   when credentials are configured: that command redeploys the service.
   Check `/health`, authenticated upload/list/download/progress calls, contact-authorized
   live location, and an expiring shared-video link. Shared-video links are bearer links
   valid for 72 hours, so send them only to the selected contact.
6. Build Android with `./gradlew assembleDebug
   -PPULSECHECK_API_URL=https://YOUR-RAILWAY-DOMAIN` from the root. All API and
   upload clients use this value. Keep the old URL until migration and health checks pass.

## Concurrent requests and progress

Each request uses the shared Postgres pool (maximum 10 connections) and its own
bound query parameters. Inserts use `RETURNING id`; no connection-global last-ID
state exists. Uploads stream to R2 and reject concurrent uploads of the same video
with 409. A ten-minute stale-upload lease permits recovery after a server crash.
`GET /api/videos/:id/progress` returns owner-only status (`uploading`, `completed`,
`failed`) and progress (0 or 100). This is job status, not byte-level telemetry.
`GET /api/videos/received` lists authorized shared recordings. File access is checked
against ownership or an unexpired share on every request; R2 stays private.

Tests use embedded Postgres and fake object storage, never production accounts.
Production health and the legacy row reconciliation are verified. The FCM service
account is configured in Railway; install the rebuilt Android app and verify SOS/video
delivery on two devices. Server email still needs SMTPfast credentials. Cloud gallery
currently loads the latest 100 items.

References: [Railway CLI deployment](https://docs.railway.com/cli/deploying),
[Supabase connections and custom-role pooler usernames](https://supabase.com/docs/guides/database/connecting-to-postgres),
[R2 S3 SDK configuration](https://developers.cloudflare.com/r2/examples/aws/aws-sdk-js-v3/).
