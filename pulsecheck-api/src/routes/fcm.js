/**
 * FCM Token routes - Firebase Cloud Messaging
 */

import { validateNotEmpty, validateInteger } from '../utils/validation.js';
import { successResponse, errorResponse, createdResponse, noContentResponse, serverErrorResponse } from '../utils/response.js';
import { requireAuth } from '../middleware/auth.js';

/**
 * POST /api/fcm/register
 */
export async function registerFCMToken(request, env) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const body = await request.json();
      const { token, device_id, subscribed_topics } = body;

      if (!validateNotEmpty(token)) {
        return errorResponse('FCM token is required');
      }

      const now = Date.now();

      // Check if token already exists
      const existing = await env.DB.prepare(
        'SELECT id FROM fcm_tokens WHERE token = ? LIMIT 1'
      ).bind(token).first();

      if (existing) {
        // Update existing token
        await env.DB.prepare(`
          UPDATE fcm_tokens
          SET user_id = ?, device_id = ?, subscribed_topics = ?, 
              updated_at = ?, last_used_at = ?
          WHERE token = ?
        `).bind(auth.user.id, device_id || null, subscribed_topics || null, now, now, token).run();

        return successResponse({ id: existing.id }, 'FCM token updated');
      }

      // Insert new token
      const result = await env.DB.prepare(`
        INSERT INTO fcm_tokens (user_id, token, device_id, subscribed_topics, created_at, updated_at, last_used_at)
        VALUES (?, ?, ?, ?, ?, ?, ?)
      `).bind(auth.user.id, token, device_id || null, subscribed_topics || null, now, now, now).run();

      return createdResponse({
        id: result.meta.last_row_id,
        token
      }, 'FCM token registered');
    } catch (error) {
      return serverErrorResponse('Failed to register FCM token', error);
    }
  });
}

/**
 * PUT /api/fcm/update
 */
export async function updateFCMToken(request, env) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const body = await request.json();
      const { token, subscribed_topics } = body;

      if (!validateNotEmpty(token)) {
        return errorResponse('FCM token is required');
      }

      const now = Date.now();

      await env.DB.prepare(`
        UPDATE fcm_tokens
        SET subscribed_topics = ?, updated_at = ?, last_used_at = ?
        WHERE token = ? AND user_id = ?
      `).bind(subscribed_topics || null, now, now, token, auth.user.id).run();

      return successResponse(null, 'FCM token updated');
    } catch (error) {
      return serverErrorResponse('Failed to update FCM token', error);
    }
  });
}

/**
 * DELETE /api/fcm/unregister
 */
export async function unregisterFCMToken(request, env) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const body = await request.json();
      const { token } = body;

      if (!validateNotEmpty(token)) {
        return errorResponse('FCM token is required');
      }

      await env.DB.prepare(
        'DELETE FROM fcm_tokens WHERE token = ? AND user_id = ?'
      ).bind(token, auth.user.id).run();

      return noContentResponse();
    } catch (error) {
      return serverErrorResponse('Failed to unregister FCM token', error);
    }
  });
}
