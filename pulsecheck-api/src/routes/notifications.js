/**
 * Notifications routes
 */

import { validateNotificationType, validateInteger } from '../utils/validation.js';
import { successResponse, errorResponse, createdResponse, notFoundResponse, noContentResponse, serverErrorResponse } from '../utils/response.js';
import { requireAuth } from '../middleware/auth.js';

/**
 * GET /api/notifications/:userId?page=1&limit=20
 */
export async function getNotifications(request, env, userId) {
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

      const notifications = await env.DB.prepare(`
        SELECT n.id, n.user_id, n.type, n.message, n.time,
               COALESCE(sender.phone, n.sender_id::text) AS sender_id, n.is_read, n.created_at
        FROM notifications n LEFT JOIN users sender ON sender.id = n.sender_id
        WHERE n.user_id = ?
        ORDER BY n.time DESC
        LIMIT ? OFFSET ?
      `).bind(targetId, limit, offset).all();

      // Get total count
      const countResult = await env.DB.prepare(
        'SELECT COUNT(*) as count FROM notifications WHERE user_id = ?'
      ).bind(targetId).first();

      return successResponse({
        notifications: notifications.results || [],
        pagination: {
          page,
          limit,
          total: countResult.count,
          totalPages: Math.ceil(countResult.count / limit)
        }
      });
    } catch (error) {
      return serverErrorResponse('Failed to fetch notifications', error);
    }
  });
}

/**
 * POST /api/notifications
 */
export async function createNotification(request, env) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const body = await request.json();
      const { user_id, type, message, sender_id } = body;

      if (!validateInteger(user_id)) {
        return errorResponse('Valid user_id is required');
      }
      if (user_id !== auth.user.id) return errorResponse('Unauthorized', 403);
      if (!validateNotificationType(type)) {
        return errorResponse('Invalid notification type');
      }
      if (!message || !message.trim()) {
        return errorResponse('Message is required');
      }

      const now = Date.now();

      const result = await env.DB.prepare(`
        INSERT INTO notifications (user_id, type, message, time, sender_id, is_read, created_at)
        VALUES (?, ?, ?, ?, ?, 0, ?)
      `).bind(user_id, type, message, now, sender_id || null, now).run();

      return createdResponse({
        id: result.meta.last_row_id,
        type,
        message
      }, 'Notification created successfully');
    } catch (error) {
      return serverErrorResponse('Failed to create notification', error);
    }
  });
}

/**
 * PUT /api/notifications/:id/read
 */
export async function markNotificationRead(request, env, notificationId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(notificationId);

      // Verify ownership
      const notification = await env.DB.prepare(
        'SELECT user_id FROM notifications WHERE id = ? LIMIT 1'
      ).bind(id).first();

      if (!notification) {
        return notFoundResponse('Notification not found');
      }
      if (notification.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      await env.DB.prepare(
        'UPDATE notifications SET is_read = 1 WHERE id = ?'
      ).bind(id).run();

      return successResponse(null, 'Notification marked as read');
    } catch (error) {
      return serverErrorResponse('Failed to update notification', error);
    }
  });
}

/**
 * DELETE /api/notifications/:id
 */
export async function deleteNotification(request, env, notificationId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(notificationId);

      // Verify ownership
      const notification = await env.DB.prepare(
        'SELECT user_id FROM notifications WHERE id = ? LIMIT 1'
      ).bind(id).first();

      if (!notification) {
        return notFoundResponse('Notification not found');
      }
      if (notification.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      await env.DB.prepare('DELETE FROM notifications WHERE id = ?').bind(id).run();

      return noContentResponse();
    } catch (error) {
      return serverErrorResponse('Failed to delete notification', error);
    }
  });
}

/**
 * GET /api/notifications/:userId/unread-count
 */
export async function getUnreadCount(request, env, userId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const targetId = parseInt(userId);
      
      if (auth.user.id !== targetId) {
        return errorResponse('Unauthorized', 403);
      }

      const result = await env.DB.prepare(`
        SELECT COUNT(*) as count
        FROM notifications
        WHERE user_id = ? AND is_read = 0
      `).bind(targetId).first();

      return successResponse({ unread_count: result.count });
    } catch (error) {
      return serverErrorResponse('Failed to get unread count', error);
    }
  });
}
