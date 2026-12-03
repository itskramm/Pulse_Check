import { createServer } from 'node:http';
import { Readable } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import pg from 'pg';
import { database } from './database.js';
import { storage } from './storage.js';
import { handleRequest } from '../src/router.js';

const required = ['DATABASE_URL', 'R2_ACCOUNT_ID', 'R2_ACCESS_KEY_ID', 'R2_SECRET_ACCESS_KEY', 'R2_BUCKET'];
for (const key of required) if (!process.env[key]) throw new Error(`Missing server configuration: ${key}`);
// BIGINT timestamps/counts must remain JSON numbers for the Android API contract.
pg.types.setTypeParser(20, value => {
  const number = Number(value);
  if (!Number.isSafeInteger(number)) throw new Error('Database number exceeds safe integer range');
  return number;
});
const databaseUrl = new URL(process.env.DATABASE_URL);
// pg-connection-string's sslmode parsing replaces custom TLS options, including the CA.
databaseUrl.searchParams.delete('sslmode');
const pool = new pg.Pool({ connectionString: databaseUrl.toString(), ssl: { ca: await import('node:fs/promises').then(fs => fs.readFile(new URL('./prod-ca-2021.crt', import.meta.url), 'utf8')), rejectUnauthorized: true }, max: 10,
  connectionTimeoutMillis: 10000, idleTimeoutMillis: 30000,
  options: '-c search_path=pulsecheck -c statement_timeout=30000' });
pool.on('error', error => console.error('Database connection failed:', error.code || error.name));
const env = { DB: database(pool), EMERGENCY_VIDEOS: storage(process.env),
  SESSION_EXPIRY_HOURS: '720', JOB_PROGRESS: true,
  PUBLIC_API_URL: process.env.PUBLIC_API_URL,
  FCM_SERVICE_ACCOUNT_JSON: process.env.FCM_SERVICE_ACCOUNT_JSON,
  SMTPFAST_API_KEY: process.env.SMTPFAST_API_KEY,
  SMTP_FROM_EMAIL: process.env.SMTP_FROM_EMAIL,
  TWILIO_ACCOUNT_SID: process.env.TWILIO_ACCOUNT_SID,
  TWILIO_API_KEY_SID: process.env.TWILIO_API_KEY_SID,
  TWILIO_API_KEY_SECRET: process.env.TWILIO_API_KEY_SECRET,
  TWILIO_CALLER_ID: process.env.TWILIO_CALLER_ID };
const server = createServer(async (incoming, outgoing) => {
  try {
    if (incoming.url === '/health') {
      await pool.query('SELECT 1 FROM pulsecheck.users LIMIT 1');
      outgoing.writeHead(200, { 'Content-Type': 'application/json' });
      outgoing.end('{"status":"ok"}');
      return;
    }
    const fileUpload = /^\/api\/videos\/\d+\/file$/.test(incoming.url.split('?')[0]);
    const max = fileUpload ? 100 * 1024 * 1024 : 1024 * 1024;
    const length = Number(incoming.headers['content-length']);
    if (['POST', 'PUT', 'PATCH'].includes(incoming.method) &&
        (!Number.isSafeInteger(length) || length < 0 || length > max || incoming.headers['transfer-encoding'])) {
      outgoing.writeHead(413); outgoing.end(); return;
    }
    const request = new Request(`http://localhost${incoming.url}`, {
      method: incoming.method, headers: incoming.headers,
      ...(!['GET', 'HEAD'].includes(incoming.method) ? { body: Readable.toWeb(incoming), duplex: 'half' } : {})
    });
    const response = await handleRequest(request, env);
    outgoing.writeHead(response.status, Object.fromEntries(response.headers));
    if (response.body) await pipeline(Readable.fromWeb(response.body), outgoing);
    else outgoing.end();
  } catch (error) {
    console.error('API request failed:', error.code || error.name, error.message?.replace(/(postgres(?:ql)?:\/\/)[^@\s]+@/gi, '$1[redacted]@'));
    if (!outgoing.headersSent) outgoing.writeHead(503, { 'Content-Type': 'application/json' });
    outgoing.end('{"success":false,"error":"Service temporarily unavailable"}');
  }
});
server.requestTimeout = 180000;
server.listen(Number(process.env.PORT || 3000), '0.0.0.0');
process.on('SIGTERM', () => server.close(() => pool.end()));
