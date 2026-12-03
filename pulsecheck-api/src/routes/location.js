/**
 * Location updates routes - Real-time GPS tracking
 */

import { validateLatitude, validateLongitude, validateInteger } from '../utils/validation.js';
import { successResponse, errorResponse, createdResponse, serverErrorResponse } from '../utils/response.js';
import { requireAuth } from '../middleware/auth.js';
import { phoneNumbersMatchSql } from '../utils/phone.js';

/**
 * POST /api/location
 */
export async function saveLocationUpdate(request, env) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const body = await request.json();
      const { alert_id, latitude, longitude, accuracy, altitude, speed, bearing, timestamp } = body;

      if (!validateInteger(alert_id)) {
        return errorResponse('Valid alert_id is required');
      }
      if (!validateLatitude(latitude)) {
        return errorResponse('Valid latitude is required');
      }
      if (!validateLongitude(longitude)) {
        return errorResponse('Valid longitude is required');
      }

      // Verify alert belongs to user
      const alert = await env.DB.prepare(
        'SELECT user_id FROM alert_history WHERE id = ? LIMIT 1'
      ).bind(alert_id).first();

      if (!alert) {
        return errorResponse('Alert not found', 404);
      }
      if (alert.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      const now = Date.now();

      const result = await env.DB.prepare(`
        INSERT INTO location_updates (
          alert_id, user_id, latitude, longitude, accuracy,
          altitude, speed, bearing, timestamp, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).bind(
        alert_id,
        auth.user.id,
        latitude,
        longitude,
        accuracy || null,
        altitude || null,
        speed || null,
        bearing || null,
        timestamp || now,
        now
      ).run();

      return createdResponse({
        id: result.meta.last_row_id,
        latitude,
        longitude,
        timestamp: timestamp || now
      }, 'Location update saved');
    } catch (error) {
      return serverErrorResponse('Failed to save location', error);
    }
  });
}

/**
 * GET /api/location/:alertId
 */
export async function getLocationTracking(request, env, alertId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(alertId);

      // Verify alert belongs to user or their contacts
      const alert = await env.DB.prepare(
        'SELECT user_id FROM alert_history WHERE id = ? LIMIT 1'
      ).bind(id).first();

      if (!alert) {
        return errorResponse('Alert not found', 404);
      }

      // Check if requester is the alert owner or a contact
      const isOwner = alert.user_id === auth.user.id;
      const isContact = !isOwner && await env.DB.prepare(
        `SELECT id FROM contacts WHERE user_id = ? AND ${phoneNumbersMatchSql('phone', '?')} LIMIT 1`
      ).bind(alert.user_id, auth.user.phone).first();

      if (!isOwner && !isContact) {
        return errorResponse('Unauthorized', 403);
      }

      const locations = await env.DB.prepare(`
        SELECT id, alert_id, user_id, latitude, longitude, accuracy,
               altitude, speed, bearing, timestamp, created_at
        FROM location_updates
        WHERE alert_id = ?
        ORDER BY timestamp ASC
      `).bind(id).all();

      return successResponse({
        alert_id: id,
        locations: locations.results || []
      });
    } catch (error) {
      return serverErrorResponse('Failed to fetch location tracking', error);
    }
  });
}

/**
 * GET /api/location/live/:userId
 * Get live location (last 5 minutes)
 */
export async function getLiveLocation(request, env, userId = null) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const phone = new URL(req.url).searchParams.get('phone');
      const target = phone
        ? await env.DB.prepare(`SELECT id FROM users WHERE ${phoneNumbersMatchSql('phone', '?')} LIMIT 1`).bind(phone).first()
        : await env.DB.prepare('SELECT id FROM users WHERE id = ? LIMIT 1').bind(parseInt(userId)).first();
      if (!target) return errorResponse('User not found', 404);
      const targetId = target.id;

      // Check if requester is the user or their contact
      const isOwner = targetId === auth.user.id;
      const isContact = !isOwner && await env.DB.prepare(
        `SELECT id FROM contacts WHERE user_id = ? AND ${phoneNumbersMatchSql('phone', '?')} LIMIT 1`
      ).bind(targetId, auth.user.phone).first();

      if (!isOwner && !isContact) {
        return errorResponse('Unauthorized', 403);
      }

      const fiveMinutesAgo = Date.now() - (5 * 60 * 1000);

      const locations = await env.DB.prepare(`
        SELECT id, alert_id, user_id, latitude, longitude, accuracy,
               altitude, speed, bearing, timestamp, created_at
        FROM location_updates
        WHERE user_id = ? AND timestamp > ?
        ORDER BY timestamp DESC
        LIMIT 10
      `).bind(targetId, fiveMinutesAgo).all();

      return successResponse({
        user_id: targetId,
        locations: locations.results || [],
        last_update: locations.results?.[0]?.timestamp || null
      });
    } catch (error) {
      return serverErrorResponse('Failed to fetch live location', error);
    }
  });
}
