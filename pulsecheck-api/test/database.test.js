import test from 'node:test';
import assert from 'node:assert/strict';
import { database } from '../server/database.js';

test('binds parameters without interpreting question marks in SQL strings', async () => {
  const db = database({ async query(sql, values) {
    assert.equal(sql, "SELECT '?' AS literal, id FROM users WHERE phone = $1 AND email = $2");
    assert.deepEqual(values, ["'; DROP TABLE users; --", 'a@example.com']);
    return { rows: [{ id: 5 }] };
  } });
  assert.deepEqual(await db.prepare("SELECT '?' AS literal, id FROM users WHERE phone = ? AND email = ?")
    .bind("'; DROP TABLE users; --", 'a@example.com').first(), { id: 5 });
});

test('concurrent inserts return their own IDs instead of connection-global state', async () => {
  const db = database({ async query(sql, values) {
    assert.match(sql, /RETURNING id$/);
    await new Promise(resolve => setTimeout(resolve, values[0] % 3));
    return { rows: [{ id: values[0] }], rowCount: 1 };
  } });
  const results = await Promise.all(Array.from({ length: 30 }, (_, id) =>
    db.prepare('INSERT INTO users (id) VALUES (?)').bind(id).run()));
  assert.deepEqual(results.map(result => result.meta.last_row_id), Array.from({ length: 30 }, (_, i) => i));
});

test('missing rows and failed writes are not reported as successful records', async () => {
  const db = database({ async query() { return { rows: [], rowCount: 0 }; } });
  assert.equal(await db.prepare('SELECT id FROM users').first(), null);
  assert.deepEqual(await db.prepare('SELECT id FROM users').all(), { results: [] });
  const failed = database({ async query() { throw new Error('offline'); } });
  await assert.rejects(failed.prepare('UPDATE users SET full_name = ?').bind('x').run(), /offline/);
});
