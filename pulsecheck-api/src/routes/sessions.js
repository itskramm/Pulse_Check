/**
 * Sessions routes - Session management
 */

import { validateNotEmpty } from '../utils/validation.js';
import { successResponse, errorResponse, createdResponse, noContentResponse, notFoundResponse, serverErrorResponse } from '../utils/response.js';
import { requireAuth } from '../middleware/auth.js';
import { generateSessionToken } from '../utils/crypto.js';

/**
 * POST /api/sessions
 */
export async function createSession(request, env) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const body = await request.json();
      const { device_info, ip_address } = body;

      const sessionToken = generateSessionToken();
      const now = Date.now();
      const expiresAt = now + (parseInt(env.SESSION_EXPIRY_HOURS || '720') * 60 * 60 * 1000);

      const result = await env.DB.prepare(`
        INSERT INTO sessions (user_id, session_token, device_info, ip_address, created_at, expires_at, last_activity_at, is_active)
        VALUES (?, ?, ?, ?, ?, ?, ?, 1)
      `).bind(
        auth.user.id,
        sessionToken,
        device_info || null,
        ip_address || null,
        now,
        expiresAt,
        now
      ).run();

      return createdResponse({
        id: result.meta.last_row_id,
        session_token: sessionToken,
        expires_at: expiresAt
      }, 'Session created');
    } catch (error) {
      return serverErrorResponse('Failed to create session', error);
    }
  });
}

/**
 * GET /api/sessions/:userId
 */
export async function getUserSessions(request, env, userId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const targetId = parseInt(userId);
      
      if (auth.user.id !== targetId) {
        return errorResponse('Unauthorized', 403);
      }

      const sessions = await env.DB.prepare(`
        SELECT id, user_id, device_info, ip_address, created_at, 
               expires_at, last_activity_at, is_active
        FROM sessions
        WHERE user_id = ? AND is_active = 1
        ORDER BY last_activity_at DESC
      `).bind(targetId).all();

      return successResponse(sessions.results || []);
    } catch (error) {
      return serverErrorResponse('Failed to fetch sessions', error);
    }
  });
}

/**
 * DELETE /api/sessions/:token
 */
export async function deleteSession(request, env, token) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      if (!validateNotEmpty(token)) {
        return errorResponse('Session token is required');
      }

      // Verify session belongs to user
      const session = await env.DB.prepare(
        'SELECT user_id FROM sessions WHERE session_token = ? LIMIT 1'
      ).bind(token).first();

      if (!session) {
        return notFoundResponse('Session not found');
      }
      if (session.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      await env.DB.prepare(
        'UPDATE sessions SET is_active = 0 WHERE session_token = ?'
      ).bind(token).run();

      return noContentResponse();
    } catch (error) {
      return serverErrorResponse('Failed to delete session', error);
    }
  });
}
