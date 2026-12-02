import { createSign } from 'node:crypto';

let cachedAccessToken;
let tokenExpiresAt = 0;

async function getAccessToken(serviceAccount) {
  if (cachedAccessToken && tokenExpiresAt > Date.now() + 60_000) return cachedAccessToken;
  const now = Math.floor(Date.now() / 1000);
  const encode = value => Buffer.from(JSON.stringify(value)).toString('base64url');
  const unsigned = `${encode({ alg: 'RS256', typ: 'JWT' })}.${encode({
    iss: serviceAccount.client_email,
    scope: 'https://www.googleapis.com/auth/firebase.messaging',
    aud: serviceAccount.token_uri,
    iat: now,
    exp: now + 3600
  })}`;
  const signer = createSign('RSA-SHA256');
  signer.update(unsigned);
  const assertion = `${unsigned}.${signer.sign(serviceAccount.private_key, 'base64url')}`;
  const response = await fetch(serviceAccount.token_uri, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion })
  });
  if (!response.ok) throw new Error(`Google OAuth token request failed (${response.status})`);
  const token = await response.json();
  cachedAccessToken = token.access_token;
  tokenExpiresAt = Date.now() + Number(token.expires_in || 3600) * 1000;
  return cachedAccessToken;
}

export async function sendFcmToUser(env, userId, notification, data = {}) {
  if (!env.FCM_SERVICE_ACCOUNT_JSON) return 0;
  const serviceAccount = JSON.parse(env.FCM_SERVICE_ACCOUNT_JSON);
  const tokens = await env.DB.prepare('SELECT token FROM fcm_tokens WHERE user_id = ?').bind(userId).all();
  if (!tokens.results?.length) return 0;
  const accessToken = await getAccessToken(serviceAccount);
  const results = await Promise.all(tokens.results.map(async ({ token }) => {
    const response = await fetch(`https://fcm.googleapis.com/v1/projects/${serviceAccount.project_id}/messages:send`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${accessToken}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ message: { token, notification, data: Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v)])), android: { priority: 'high' } } })
    });
    if (!response.ok && response.status === 404) {
      await env.DB.prepare('DELETE FROM fcm_tokens WHERE token = ?').bind(token).run();
    }
    return response.ok;
  }));
  return results.filter(Boolean).length;
}
