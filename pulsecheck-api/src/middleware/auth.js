/**
 * Authentication middleware
 */

import { unauthorizedResponse } from '../utils/response.js';

/**
 * Validate session token and return user data
 */
export async function authenticateRequest(request, env) {
  const sessionToken = request.headers.get('X-Session-Token') || 
                       request.headers.get('Authorization')?.replace('Bearer ', '');
  
  if (!sessionToken) {
    return { authenticated: false, error: 'No session token provided' };
  }

  try {
    const now = Date.now();
    
    // Find active session
    const session = await env.DB.prepare(`
      SELECT s.*, u.id as user_id, u.full_name, u.email, u.phone
      FROM sessions s
      JOIN users u ON s.user_id = u.id
      WHERE s.session_token = ?
        AND s.is_active = 1
        AND s.expires_at > ?
      LIMIT 1
    `).bind(sessionToken, now).first();

    if (!session) {
      return { authenticated: false, error: 'Invalid or expired session' };
    }

    // Update last activity
    await env.DB.prepare(`
      UPDATE sessions 
      SET last_activity_at = ? 
      WHERE id = ?
    `).bind(now, session.id).run();

    return {
      authenticated: true,
      user: {
        id: session.user_id,
        full_name: session.full_name,
        email: session.email,
        phone: session.phone
      },
      session: {
        id: session.id,
        token: session.session_token,
        created_at: session.created_at,
        expires_at: session.expires_at
      }
    };
  } catch (error) {
    console.error('Authentication error:', error);
    return { authenticated: false, error: 'Authentication failed' };
  }
}

/**
 * Middleware wrapper for protected routes
 */
export async function requireAuth(request, env, handler) {
  const auth = await authenticateRequest(request, env);
  
  if (!auth.authenticated) {
    return unauthorizedResponse(auth.error);
  }
  
  return handler(request, env, auth);
}
