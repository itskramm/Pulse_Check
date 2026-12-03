/**
 * Alert history routes - SOS alerts and tracking
 */

import { validateAlertStatus, validateNotEmpty, validateInteger } from '../utils/validation.js';
import { successResponse, errorResponse, createdResponse, notFoundResponse, noContentResponse, serverErrorResponse } from '../utils/response.js';
import { requireAuth } from '../middleware/auth.js';
import { sendFcmToUser } from '../utils/fcm.js';
import { phoneNumbersMatchSql } from '../utils/phone.js';
import { normalizePhoneNumber, placeEmergencyCall } from '../utils/twilio.js';

/**
 * POST /api/alerts
 */
export async function createAlert(request, env) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const body = await request.json();
      const { 
        trigger_type, 
        contacts_sent, 
        location, 
        path_distance, 
        path_duration, 
        path_points 
      } = body;

      if (!validateNotEmpty(trigger_type)) {
        return errorResponse('Trigger type is required');
      }
      if (!validateNotEmpty(contacts_sent)) {
        return errorResponse('Contacts sent is required');
      }

      const now = Date.now();
      const dateDisplay = new Date(now).toLocaleDateString();
      const timeDisplay = new Date(now).toLocaleTimeString();

      const result = await env.DB.prepare(`
        INSERT INTO alert_history (
          user_id, trigger_type, timestamp, date_display, time_display,
          contacts_sent, status, location, path_distance, path_duration,
          path_points, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, 'sent', ?, ?, ?, ?, ?)
      `).bind(
        auth.user.id,
        trigger_type,
        now,
        dateDisplay,
        timeDisplay,
        contacts_sent,
        location || null,
        path_distance || null,
        path_duration || null,
        path_points || null,
        now
      ).run();

      const alertId = result.meta.last_row_id;

      // Create notification
      await env.DB.prepare(`
        INSERT INTO notifications (user_id, type, message, time, is_read, created_at)
        VALUES (?, 'sos_sent', ?, ?, 0, ?)
      `).bind(
        auth.user.id,
        `🚨 SOS sent to ${contacts_sent.split(',').filter(phone => phone.trim()).length} contact(s). Location: ${location || 'Unknown'}`,
        now,
        now
      ).run();

      const recipients = await env.DB.prepare(`SELECT DISTINCT u.id, u.full_name, u.phone
        FROM contacts c JOIN users u ON ${phoneNumbersMatchSql('u.phone', 'c.phone')}
        WHERE c.user_id = ?`).bind(auth.user.id).all();
      await Promise.all((recipients.results || []).map(async recipient => {
        if (recipient.id === auth.user.id) return;
        const message = `${auth.user.full_name || 'Your contact'} needs help! Location: ${location || 'Unknown'}`;
        await env.DB.prepare(`INSERT INTO notifications (user_id, type, message, time, sender_id, is_read, created_at)
          VALUES (?, 'sos_received', ?, ?, ?, 0, ?)`).bind(recipient.id, message, now, auth.user.id, now).run();
        try {
          await sendFcmToUser(env, recipient.id, { title: 'SOS ALERT', body: message }, {
            type: 'SOS_ALERT', sender_id: auth.user.phone, sender_name: auth.user.full_name || 'Your contact',
            location: location || 'Unknown', maps_link: `https://maps.google.com/?q=${encodeURIComponent(location || '')}`
          });
        } catch (pushError) {
          console.error('SOS push delivery failed:', pushError.message);
        }
      }));

      const savedContacts = await env.DB.prepare(
        'SELECT DISTINCT phone FROM contacts WHERE user_id = ? AND phone <> ?'
      ).bind(auth.user.id, '').all();
      const callNumbers = [...new Set((savedContacts.results || [])
        .map(contact => normalizePhoneNumber(contact.phone)).filter(Boolean))];
      const voiceCalls = await Promise.all(callNumbers.map(async phone => {
        try {
          return await placeEmergencyCall(env, {
            to: phone,
            senderName: auth.user.full_name,
            location
          });
        } catch (callError) {
          console.error('SOS voice call failed:', callError.message);
          return { sent: false, reason: 'delivery_failed' };
        }
      }));

      return createdResponse({
        id: alertId,
        trigger_type,
        timestamp: now,
        status: 'sent',
        voice_calls_requested: voiceCalls.filter(call => call.sent).length
      }, 'Alert created successfully');
    } catch (error) {
      return serverErrorResponse('Failed to create alert', error);
    }
  });
}

/**
 * GET /api/alerts/:userId?page=1&limit=20
 */
export async function getUserAlerts(request, env, userId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const targetId = parseInt(userId);
      
      if (auth.user.id !== targetId) {
        return errorResponse('Unauthorized', 403);
      }

      const url = new URL(request.url);
      const page = parseInt(url.searchParams.get('page') || '1');
      const limit = Math.min(parseInt(url.searchParams.get('limit') || '20'), 100);
      const offset = (page - 1) * limit;

      const alerts = await env.DB.prepare(`
        SELECT id, user_id, trigger_type, timestamp, date_display, time_display,
               contacts_sent, status, location, path_distance, path_duration,
               path_points, created_at
        FROM alert_history
        WHERE user_id = ?
        ORDER BY timestamp DESC
        LIMIT ? OFFSET ?
      `).bind(targetId, limit, offset).all();

      // Get total count
      const countResult = await env.DB.prepare(
        'SELECT COUNT(*) as count FROM alert_history WHERE user_id = ?'
      ).bind(targetId).first();

      return successResponse({
        alerts: alerts.results || [],
        pagination: {
          page,
          limit,
          total: countResult.count,
          totalPages: Math.ceil(countResult.count / limit)
        }
      });
    } catch (error) {
      return serverErrorResponse('Failed to fetch alerts', error);
    }
  });
}

/**
 * GET /api/alerts/:id
 */
export async function getAlert(request, env, alertId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(alertId);

      const alert = await env.DB.prepare(`
        SELECT id, user_id, trigger_type, timestamp, date_display, time_display,
               contacts_sent, status, location, path_distance, path_duration,
               path_points, created_at
        FROM alert_history
        WHERE id = ?
        LIMIT 1
      `).bind(id).first();

      if (!alert) {
        return notFoundResponse('Alert not found');
      }
      if (alert.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      return successResponse(alert);
    } catch (error) {
      return serverErrorResponse('Failed to fetch alert', error);
    }
  });
}

/**
 * PUT /api/alerts/:id/status
 */
export async function updateAlertStatus(request, env, alertId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(alertId);
      const body = await request.json();
      const { status } = body;

      if (!validateAlertStatus(status)) {
        return errorResponse('Invalid status');
      }

      // Verify ownership
      const alert = await env.DB.prepare(
        'SELECT user_id FROM alert_history WHERE id = ? LIMIT 1'
      ).bind(id).first();

      if (!alert) {
        return notFoundResponse('Alert not found');
      }
      if (alert.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      await env.DB.prepare(
        'UPDATE alert_history SET status = ? WHERE id = ?'
      ).bind(status, id).run();

      return successResponse({ status }, 'Alert status updated');
    } catch (error) {
      return serverErrorResponse('Failed to update alert status', error);
    }
  });
}

export async function deleteAlert(request, env, alertId) {
  return requireAuth(request, env, async (req, bindings, auth) => {
    try {
      const id = parseInt(alertId);
      const alert = await bindings.DB.prepare('SELECT user_id FROM alert_history WHERE id = ? LIMIT 1')
        .bind(id).first();
      if (!alert) return notFoundResponse('Alert not found');
      if (alert.user_id !== auth.user.id) return errorResponse('Unauthorized', 403);
      await bindings.DB.prepare('DELETE FROM alert_history WHERE id = ?').bind(id).run();
      return noContentResponse();
    } catch (error) {
      return serverErrorResponse('Failed to delete alert', error);
    }
  });
}

/**
 * GET /api/alerts/:id/location-updates
 */
export async function getAlertLocationUpdates(request, env, alertId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(alertId);

      // Verify alert exists and ownership
      const alert = await env.DB.prepare(
        'SELECT user_id FROM alert_history WHERE id = ? LIMIT 1'
      ).bind(id).first();

      if (!alert) {
        return notFoundResponse('Alert not found');
      }
      if (alert.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      const locations = await env.DB.prepare(`
        SELECT id, alert_id, user_id, latitude, longitude, accuracy,
               altitude, speed, bearing, timestamp, created_at
        FROM location_updates
        WHERE alert_id = ?
        ORDER BY timestamp ASC
      `).bind(id).all();

      return successResponse(locations.results || []);
    } catch (error) {
      return serverErrorResponse('Failed to fetch location updates', error);
    }
  });
}
