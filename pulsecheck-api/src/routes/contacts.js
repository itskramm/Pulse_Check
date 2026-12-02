/**
 * Contacts routes - CRUD operations for emergency contacts
 */

import { validatePhone, validateEmail, validateNotEmpty } from '../utils/validation.js';
import { successResponse, errorResponse, createdResponse, notFoundResponse, noContentResponse, serverErrorResponse } from '../utils/response.js';
import { requireAuth } from '../middleware/auth.js';

/**
 * GET /api/contacts/:userId
 */
export async function getContacts(request, env, userId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const targetId = parseInt(userId);
      
      if (auth.user.id !== targetId) {
        return errorResponse('Unauthorized', 403);
      }

      const contacts = await env.DB.prepare(`
        SELECT id, user_id, name, affiliation, phone, email, gender,
               home_address, work_address, other_address, avatar_res,
               created_at, updated_at
        FROM contacts
        WHERE user_id = ?
        ORDER BY created_at DESC
      `).bind(targetId).all();

      return successResponse(contacts.results || []);
    } catch (error) {
      return serverErrorResponse('Failed to fetch contacts', error);
    }
  });
}

/**
 * POST /api/contacts
 */
export async function createContact(request, env) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const body = await request.json();
      const { name, phone, affiliation, email, gender, home_address, work_address, other_address, avatar_res } = body;

      if (!validateNotEmpty(name)) {
        return errorResponse('Contact name is required');
      }
      if (!validatePhone(phone)) {
        return errorResponse('Invalid phone number');
      }
      if (email && !validateEmail(email)) {
        return errorResponse('Invalid email address');
      }

      const now = Date.now();

      const result = await env.DB.prepare(`
        INSERT INTO contacts (
          user_id, name, affiliation, phone, email, gender,
          home_address, work_address, other_address, avatar_res,
          created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).bind(
        auth.user.id,
        name,
        affiliation || null,
        phone,
        email || null,
        gender || null,
        home_address || null,
        work_address || null,
        other_address || null,
        avatar_res || null,
        now,
        now
      ).run();

      if (!result.success) {
        throw new Error('Failed to create contact');
      }

      // Create notification
      await env.DB.prepare(`
        INSERT INTO notifications (user_id, type, message, time, is_read, created_at)
        VALUES (?, 'contact_added', ?, ?, 0, ?)
      `).bind(
        auth.user.id,
        `Added ${name} as emergency contact`,
        now,
        now
      ).run();

      return createdResponse({
        id: result.meta.last_row_id,
        name,
        phone
      }, 'Contact created successfully');
    } catch (error) {
      return serverErrorResponse('Failed to create contact', error);
    }
  });
}

/**
 * PUT /api/contacts/:id
 */
export async function updateContact(request, env, contactId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(contactId);
      const body = await request.json();

      // Verify ownership
      const contact = await env.DB.prepare(
        'SELECT user_id FROM contacts WHERE id = ? LIMIT 1'
      ).bind(id).first();

      if (!contact) {
        return notFoundResponse('Contact not found');
      }
      if (contact.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      const { name, phone, affiliation, email, gender, home_address, work_address, other_address, avatar_res } = body;

      if (phone && !validatePhone(phone)) {
        return errorResponse('Invalid phone number');
      }
      if (email && !validateEmail(email)) {
        return errorResponse('Invalid email address');
      }

      const now = Date.now();

      await env.DB.prepare(`
        UPDATE contacts
        SET name = COALESCE(?, name),
            phone = COALESCE(?, phone),
            affiliation = COALESCE(?, affiliation),
            email = COALESCE(?, email),
            gender = COALESCE(?, gender),
            home_address = COALESCE(?, home_address),
            work_address = COALESCE(?, work_address),
            other_address = COALESCE(?, other_address),
            avatar_res = COALESCE(?, avatar_res),
            updated_at = ?
        WHERE id = ?
      `).bind(
        name || null,
        phone || null,
        affiliation || null,
        email || null,
        gender || null,
        home_address || null,
        work_address || null,
        other_address || null,
        avatar_res || null,
        now,
        id
      ).run();

      return successResponse({ updated_at: now }, 'Contact updated successfully');
    } catch (error) {
      return serverErrorResponse('Failed to update contact', error);
    }
  });
}

/**
 * DELETE /api/contacts/:id
 */
export async function deleteContact(request, env, contactId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(contactId);

      // Verify ownership
      const contact = await env.DB.prepare(
        'SELECT user_id, name FROM contacts WHERE id = ? LIMIT 1'
      ).bind(id).first();

      if (!contact) {
        return notFoundResponse('Contact not found');
      }
      if (contact.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      await env.DB.prepare('DELETE FROM contacts WHERE id = ?').bind(id).run();

      return noContentResponse();
    } catch (error) {
      return serverErrorResponse('Failed to delete contact', error);
    }
  });
}

/**
 * GET /api/contacts/:userId/search?q=name
 */
export async function searchContacts(request, env, userId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const targetId = parseInt(userId);
      
      if (auth.user.id !== targetId) {
        return errorResponse('Unauthorized', 403);
      }

      const url = new URL(request.url);
      const query = url.searchParams.get('q');

      if (!query) {
        return errorResponse('Search query is required');
      }

      const searchTerm = `%${query}%`;
      const contacts = await env.DB.prepare(`
        SELECT id, user_id, name, affiliation, phone, email, gender,
               home_address, work_address, other_address, avatar_res,
               created_at, updated_at
        FROM contacts
        WHERE user_id = ? AND (name LIKE ? OR phone LIKE ?)
        ORDER BY name ASC
        LIMIT 20
      `).bind(targetId, searchTerm, searchTerm).all();

      return successResponse(contacts.results || []);
    } catch (error) {
      return serverErrorResponse('Search failed', error);
    }
  });
}
