/**
 * User routes - registration, login, profile management
 */

import { generateSalt, hashPassword, verifyPassword, generateSessionToken } from '../utils/crypto.js';
import { validateEmail, validatePhone, validatePassword, validateNotEmpty } from '../utils/validation.js';
import { successResponse, errorResponse, createdResponse, notFoundResponse, serverErrorResponse } from '../utils/response.js';
import { requireAuth, authenticateRequest } from '../middleware/auth.js';

/**
 * POST /api/users/register
 */
export async function registerUser(request, env) {
  try {
    const body = await request.json();
    const { full_name, phone, email, password } = body;

    // Validate inputs
    if (!validateNotEmpty(full_name)) {
      return errorResponse('Full name is required');
    }
    if (!validatePhone(phone)) {
      return errorResponse('Invalid phone number');
    }
    if (!validateEmail(email)) {
      return errorResponse('Invalid email address');
    }
    if (!validatePassword(password)) {
      return errorResponse('Password must be at least 8 characters with letters and numbers');
    }

    // Check if phone already exists
    const existingPhone = await env.DB.prepare(
      'SELECT id FROM users WHERE phone = ? LIMIT 1'
    ).bind(phone).first();

    if (existingPhone) {
      return errorResponse('Phone number already registered', 409);
    }

    // Generate salt and hash password
    const salt = generateSalt();
    const passwordHash = await hashPassword(password, salt);
    const now = Date.now();

    // Insert user
    const result = await env.DB.prepare(`
      INSERT INTO users (full_name, phone, email, password_hash, salt, created_at, updated_at)
      VALUES (?, ?, ?, ?, ?, ?, ?)
    `).bind(full_name, phone, email, passwordHash, salt, now, now).run();

    if (!result.success) {
      throw new Error('Failed to create user');
    }

    const userId = result.meta.last_row_id;

    // Create session
    const sessionToken = generateSessionToken();
    const expiresAt = now + (parseInt(env.SESSION_EXPIRY_HOURS || '720') * 60 * 60 * 1000);

    await env.DB.prepare(`
      INSERT INTO sessions (user_id, session_token, created_at, expires_at, last_activity_at, is_active)
      VALUES (?, ?, ?, ?, ?, 1)
    `).bind(userId, sessionToken, now, expiresAt, now).run();

    return createdResponse({
      user: {
        id: userId,
        full_name,
        phone,
        email
      },
      session: {
        token: sessionToken,
        expires_at: expiresAt
      }
    }, 'User registered successfully');

  } catch (error) {
    return serverErrorResponse('Registration failed', error);
  }
}

/**
 * POST /api/users/login
 */
export async function loginUser(request, env) {
  try {
    const body = await request.json();
    const { phone, password } = body;

    if (!validatePhone(phone)) {
      return errorResponse('Invalid phone number');
    }
    if (!password) {
      return errorResponse('Password is required');
    }

    // Find user by phone
    const user = await env.DB.prepare(`
      SELECT id, full_name, phone, email, password_hash, salt
      FROM users
      WHERE phone = ?
      LIMIT 1
    `).bind(phone).first();

    if (!user) {
      return errorResponse('Invalid credentials', 401);
    }

    // Verify password
    const isValid = await verifyPassword(password, user.password_hash, user.salt);
    if (!isValid) {
      return errorResponse('Invalid credentials', 401);
    }

    // Create new session
    const sessionToken = generateSessionToken();
    const now = Date.now();
    const expiresAt = now + (parseInt(env.SESSION_EXPIRY_HOURS || '720') * 60 * 60 * 1000);

    await env.DB.prepare(`
      INSERT INTO sessions (user_id, session_token, created_at, expires_at, last_activity_at, is_active)
      VALUES (?, ?, ?, ?, ?, 1)
    `).bind(user.id, sessionToken, now, expiresAt, now).run();

    return successResponse({
      user: {
        id: user.id,
        full_name: user.full_name,
        phone: user.phone,
        email: user.email
      },
      session: {
        token: sessionToken,
        expires_at: expiresAt
      }
    }, 'Login successful');

  } catch (error) {
    return serverErrorResponse('Login failed', error);
  }
}

/**
 * POST /api/users/logout
 */
export async function logoutUser(request, env) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      await env.DB.prepare(`
        UPDATE sessions 
        SET is_active = 0 
        WHERE session_token = ?
      `).bind(auth.session.token).run();

      return successResponse(null, 'Logged out successfully');
    } catch (error) {
      return serverErrorResponse('Logout failed', error);
    }
  });
}

/**
 * GET /api/users/:id
 */
export async function getUser(request, env, userId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const targetId = parseInt(userId);
      
      // Users can only view their own profile
      if (auth.user.id !== targetId) {
        return errorResponse('Unauthorized', 403);
      }

      const user = await env.DB.prepare(`
        SELECT id, full_name, phone, email, gender, 
               permanent_address, work_address, other_addresses,
               created_at, updated_at
        FROM users
        WHERE id = ?
        LIMIT 1
      `).bind(targetId).first();

      if (!user) {
        return notFoundResponse('User not found');
      }

      return successResponse(user);
    } catch (error) {
      return serverErrorResponse('Failed to fetch user', error);
    }
  });
}

/**
 * PUT /api/users/:id
 */
export async function updateUser(request, env, userId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const targetId = parseInt(userId);
      
      if (auth.user.id !== targetId) {
        return errorResponse('Unauthorized', 403);
      }

      const body = await request.json();
      const { full_name, email, gender, permanent_address, work_address, other_addresses } = body;

      // Validate email if provided
      if (email && !validateEmail(email)) {
        return errorResponse('Invalid email address');
      }

      const now = Date.now();
      
      await env.DB.prepare(`
        UPDATE users
        SET full_name = COALESCE(?, full_name),
            email = COALESCE(?, email),
            gender = COALESCE(?, gender),
            permanent_address = COALESCE(?, permanent_address),
            work_address = COALESCE(?, work_address),
            other_addresses = COALESCE(?, other_addresses),
            updated_at = ?
        WHERE id = ?
      `).bind(
        full_name || null,
        email || null,
        gender || null,
        permanent_address || null,
        work_address || null,
        other_addresses || null,
        now,
        targetId
      ).run();

      return successResponse({ updated_at: now }, 'Profile updated successfully');
    } catch (error) {
      return serverErrorResponse('Failed to update user', error);
    }
  });
}

/**
 * POST /api/users/reset-password
 */
export async function resetPassword(request, env) {
  try {
    const body = await request.json();
    const { phone, new_password } = body;
    const auth = await authenticateRequest(request, env);
    if (!auth.authenticated || auth.user.phone !== phone) {
      return errorResponse('Sign in before changing your password', 401);
    }

    if (!validatePhone(phone)) {
      return errorResponse('Invalid phone number');
    }
    if (!validatePassword(new_password)) {
      return errorResponse('Password must be at least 8 characters with letters and numbers');
    }

    // Find user
    const user = await env.DB.prepare(
      'SELECT id FROM users WHERE phone = ? LIMIT 1'
    ).bind(phone).first();

    if (!user) {
      return notFoundResponse('User not found');
    }

    // Generate new salt and hash
    const salt = generateSalt();
    const passwordHash = await hashPassword(new_password, salt);
    const now = Date.now();

    await env.DB.prepare(`
      UPDATE users
      SET password_hash = ?, salt = ?, updated_at = ?
      WHERE id = ?
    `).bind(passwordHash, salt, now, user.id).run();

    // Invalidate all sessions
    await env.DB.prepare(`
      UPDATE sessions
      SET is_active = 0
      WHERE user_id = ?
    `).bind(user.id).run();

    return successResponse(null, 'Password reset successfully');
  } catch (error) {
    return serverErrorResponse('Password reset failed', error);
  }
}
