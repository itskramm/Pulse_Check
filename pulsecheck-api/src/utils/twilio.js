function xmlEscape(value) {
  return String(value ?? '').replace(/[<>&"']/g, character => ({
    '<': '&lt;', '>': '&gt;', '&': '&amp;', '"': '&quot;', "'": '&apos;'
  })[character]);
}

export function normalizePhoneNumber(value) {
  const raw = String(value || '').trim().replace(/[\s()-]/g, '');
  const number = /^09\d{9}$/.test(raw) ? `+63${raw.slice(1)}`
    : /^639\d{9}$/.test(raw) ? `+${raw}` : raw;
  return /^\+[1-9]\d{7,14}$/.test(number) ? number : null;
}

export async function placeEmergencyCall(env, { to, senderName, location }) {
  const { TWILIO_ACCOUNT_SID, TWILIO_API_KEY_SID, TWILIO_API_KEY_SECRET, TWILIO_CALLER_ID } = env;
  if (![TWILIO_ACCOUNT_SID, TWILIO_API_KEY_SID, TWILIO_API_KEY_SECRET, TWILIO_CALLER_ID].every(Boolean)) {
    return { sent: false, reason: 'not_configured' };
  }

  // Twilio cannot dial emergency services; do not route 911/999/112 calls through it.
  const e164 = normalizePhoneNumber(to);
  const digits = String(to || '').replace(/\D/g, '');
  if (!e164 || /^(911|999|112)$/.test(digits)) {
    return { sent: false, reason: 'invalid_or_emergency_number' };
  }

  const message = `This is an automated emergency alert from ${senderName || 'your contact'}. ` +
    `I need immediate help. My current location is: ${location || 'Unknown'}. ` +
    `Please respond to this emergency. I repeat, this is an emergency alert from ${senderName || 'your contact'}.`;
  const twiml = `<Response><Say>${xmlEscape(message)}</Say></Response>`;
  const response = await fetch(`https://api.twilio.com/2010-04-01/Accounts/${encodeURIComponent(TWILIO_ACCOUNT_SID)}/Calls.json`, {
    method: 'POST',
    headers: {
      Authorization: `Basic ${btoa(`${TWILIO_API_KEY_SID}:${TWILIO_API_KEY_SECRET}`)}`,
      'Content-Type': 'application/x-www-form-urlencoded'
    },
    body: new URLSearchParams({ To: e164, From: TWILIO_CALLER_ID, Twiml: twiml })
  });
  if (!response.ok) throw new Error(`Twilio call request failed (${response.status})`);
  const result = await response.json();
  return { sent: true, call_sid: result.sid };
}
