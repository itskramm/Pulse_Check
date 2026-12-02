import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { PGlite } from '@electric-sql/pglite';
import { database } from '../server/database.js';
import { handleRequest } from '../src/router.js';

test('Postgres schema, concurrent registrations, gallery authorization and progress', async () => {
  const postgres = new PGlite();
  try {
    await postgres.exec('CREATE ROLE anon; CREATE ROLE authenticated;');
    await postgres.exec(await readFile(new URL('../server/schema.sql', import.meta.url), 'utf8'));
    const objects = new Map();
    const env = { DB: database(postgres), JOB_PROGRESS: true, EMERGENCY_VIDEOS: {
      async put(key, body) { objects.set(key, await new Response(body).arrayBuffer()); },
      async get(key) { const value = objects.get(key); return value && { body: value, size: value.byteLength }; },
      async delete(key) { objects.delete(key); }
    } };
    async function api(path, method = 'GET', body, token) {
      return handleRequest(new Request(`http://test${path}`, { method,
        headers: { ...(token ? { 'X-Session-Token': token } : {}), 'Content-Type': 'application/json' },
        ...(body ? { body: JSON.stringify(body) } : {}) }), env);
    }
    const registrations = await Promise.all(Array.from({ length: 12 }, (_, i) => api('/api/users/register', 'POST', {
      full_name: `Test ${i}`, phone: `+63912345${String(i).padStart(4, '0')}`,
      email: `test${i}@example.com`, password: 'TestPassword123'
    })));
    for (const response of registrations) assert.equal(response.status, 201, await response.clone().text());
    const accounts = await Promise.all(registrations.map(async response => (await response.json()).data));
    assert.equal(new Set(accounts.map(account => account.user.id)).size, 12);
    const owner = accounts[0], stranger = accounts[1];
    assert.equal((await api('/api/fcm/register', 'POST', { token: 'device-token', device_id: 'android-test' }, owner.session.token)).status, 201);
    assert.equal((await api('/api/notifications', 'POST', {
      user_id: stranger.user.id, type: 'sos_received', message: 'forbidden'
    }, owner.session.token)).status, 403);
    const created = await api('/api/videos', 'POST', {
      file_path: 'pending', file_name: 'test.mp4', duration_ms: 1000, file_size_bytes: 4, is_encrypted: false
    }, owner.session.token);
    assert.equal(created.status, 201);
    const id = (await created.json()).data.id;
    const upload = new Request(`http://test/api/videos/${id}/file`, { method: 'PUT', body: 'test',
      headers: { 'Content-Length': '4', 'X-Session-Token': owner.session.token } });
    assert.equal((await handleRequest(upload, env)).status, 200);
    const progress = await api(`/api/videos/${id}/progress`, 'GET', null, owner.session.token);
    assert.equal((await progress.json()).data.status, 'completed');
    assert.equal((await api(`/api/videos/${id}/progress`, 'GET', null, stranger.session.token)).status, 404);
    assert.equal((await api(`/api/videos/${id}/file`, 'GET', null, stranger.session.token)).status, 404);
    assert.equal(await (await api(`/api/videos/${id}/file`, 'GET', null, owner.session.token)).text(), 'test');
    const contact = await env.DB.prepare('INSERT INTO contacts (user_id, name, phone) VALUES (?, ?, ?)')
      .bind(owner.user.id, 'Recipient', stranger.user.phone).run();
    const shared = await api(`/api/videos/${id}/share`, 'POST', { contact_ids: [contact.meta.last_row_id] }, owner.session.token);
    assert.equal(shared.status, 200);
    const shareData = (await shared.json()).data;
    assert.equal(shareData.shares.length, 1);
    const publicFile = await api(new URL(shareData.shares[0].access_url).pathname);
    assert.equal(publicFile.status, 200);
    assert.equal(await publicFile.text(), 'test');
    assert.equal((await api(`/api/videos/${id}/file`, 'GET', null, stranger.session.token)).status, 200);
    const received = await api('/api/videos/received', 'GET', null, stranger.session.token);
    assert.equal((await received.json()).data.videos.length, 1);
    await env.DB.prepare('UPDATE video_sharing SET access_expires_at = ? WHERE video_id = ?').bind(0, id).run();
    assert.equal((await api(new URL(shareData.shares[0].access_url).pathname)).status, 404);
    assert.equal((await api(`/api/videos/${id}/file`, 'GET', null, stranger.session.token)).status, 404);
    await env.DB.prepare("UPDATE jobs SET status = 'uploading', updated_at = ? WHERE video_id = ?").bind(Date.now(), id).run();
    const overlapping = new Request(`http://test/api/videos/${id}/file`, { method: 'PUT', body: 'test',
      headers: { 'Content-Length': '4', 'X-Session-Token': owner.session.token } });
    assert.equal((await handleRequest(overlapping, env)).status, 409);
    assert.equal((await api('/api/users/reset-password', 'POST', { phone: owner.user.phone, new_password: 'OtherPassword123' })).status, 401);

    const alertResponse = await api('/api/alerts', 'POST', {
      trigger_type: 'test', contacts_sent: stranger.user.phone, location: 'test location'
    }, owner.session.token);
    assert.equal(alertResponse.status, 201);
    const alertId = (await alertResponse.json()).data.id;
    assert.equal((await api('/api/location', 'POST', {
      alert_id: alertId, latitude: 14.5995, longitude: 120.9842
    }, owner.session.token)).status, 201);
    const live = await api(`/api/location/live?phone=${encodeURIComponent(owner.user.phone)}`, 'GET', null, stranger.session.token);
    assert.equal(live.status, 200);
    assert.equal((await live.json()).data.locations[0].latitude, 14.5995);
    assert.equal((await api(`/api/location/live?phone=${encodeURIComponent(owner.user.phone)}`, 'GET', null, accounts[2].session.token)).status, 403);
    const receivedNotifications = await api(`/api/notifications/${stranger.user.id}`, 'GET', null, stranger.session.token);
    const incoming = (await receivedNotifications.json()).data.notifications.find(item => item.type === 'sos_received');
    assert.equal(incoming.sender_id, owner.user.phone);
    const history = await api(`/api/alerts/${owner.user.id}?page=1&limit=100`, 'GET', null, owner.session.token);
    assert.equal((await history.json()).data.alerts.length, 1);
    assert.equal((await api(`/api/alerts/${alertId}`, 'DELETE', null, owner.session.token)).status, 204);
    assert.equal((await api(`/api/alerts/${alertId}`, 'DELETE', null, stranger.session.token)).status, 404);
  } finally { await postgres.close(); }
});
