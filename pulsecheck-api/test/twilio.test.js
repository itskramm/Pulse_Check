import test from 'node:test';
import assert from 'node:assert/strict';
import { normalizePhoneNumber, placeEmergencyCall } from '../src/utils/twilio.js';

test('Twilio SOS calls normalize Philippine contacts and speak escaped script text', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url: String(url), options };
    return Response.json({ sid: 'CA-test' });
  };
  try {
    assert.equal(normalizePhoneNumber('0912 345 0001'), '+639123450001');
    assert.equal(normalizePhoneNumber('+639123450001'), '+639123450001');
    assert.equal(normalizePhoneNumber('911'), null);
    const result = await placeEmergencyCall({
      TWILIO_ACCOUNT_SID: 'AC-test', TWILIO_API_KEY_SID: 'SK-test',
      TWILIO_API_KEY_SECRET: 'secret', TWILIO_CALLER_ID: '+15005550006'
    }, { to: '0912 345 0001', senderName: 'A & B', location: '14.5, 121.0' });
    assert.deepEqual(result, { sent: true, call_sid: 'CA-test' });
    assert.match(request.url, /AC-test\/Calls\.json$/);
    const body = Object.fromEntries(new URLSearchParams(request.options.body));
    assert.equal(body.To, '+639123450001');
    assert.match(body.Twiml, /A &amp; B/);
    assert.match(body.Twiml, /14\.5, 121\.0/);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('Twilio SOS call path remains inactive until configured', async () => {
  assert.deepEqual(await placeEmergencyCall({}, { to: '+639123450001' }), {
    sent: false, reason: 'not_configured'
  });
});
