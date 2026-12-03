/**
 * Videos routes - Emergency video recording metadata and sharing
 */

import { validateInteger, validateNotEmpty } from '../utils/validation.js';
import { successResponse, errorResponse, createdResponse, notFoundResponse, noContentResponse, serverErrorResponse } from '../utils/response.js';
import { requireAuth } from '../middleware/auth.js';
import { generateAccessToken } from '../utils/crypto.js';
import { sendFcmToUser } from '../utils/fcm.js';
import { phoneNumbersMatchSql } from '../utils/phone.js';

const escapeHtml = value => String(value).replace(/[&<>"']/g, char => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
}[char]));

/**
 * POST /api/videos
 */
export async function createVideo(request, env) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const body = await request.json();
      const {
        file_path,
        file_name,
        duration_ms,
        file_size_bytes,
        recorded_at,
        alert_id,
        notes,
        cloud_url,
        is_encrypted,
        encryption_iv
      } = body;

      if (!validateNotEmpty(file_path)) {
        return errorResponse('File path is required');
      }
      if (!validateNotEmpty(file_name)) {
        return errorResponse('File name is required');
      }
      if (!validateInteger(duration_ms)) {
        return errorResponse('Valid duration is required');
      }
      if (!validateInteger(file_size_bytes)) {
        return errorResponse('Valid file size is required');
      }

      const now = Date.now();

      const result = await env.DB.prepare(`
        INSERT INTO videos (
          user_id, file_path, file_name, duration_ms, file_size_bytes,
          recorded_at, alert_id, notes, cloud_url, is_encrypted,
          encryption_iv, uploaded_to_cloud, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).bind(
        auth.user.id,
        file_path,
        file_name,
        duration_ms,
        file_size_bytes,
        recorded_at || now,
        alert_id || null,
        notes || null,
        cloud_url || null,
        is_encrypted !== undefined ? (is_encrypted ? 1 : 0) : 1,
        encryption_iv || null,
        cloud_url ? 1 : 0,
        now,
        now
      ).run();

      const videoId = result.meta.last_row_id;

      // Create notification
      await env.DB.prepare(`
        INSERT INTO notifications (user_id, type, message, time, is_read, created_at)
        VALUES (?, 'video_recorded', ?, ?, 0, ?)
      `).bind(
        auth.user.id,
        `Emergency video recorded: ${file_name}`,
        now,
        now
      ).run();

      return createdResponse({
        id: videoId,
        file_name,
        duration_ms
      }, 'Video metadata saved successfully');
    } catch (error) {
      return serverErrorResponse('Failed to save video', error);
    }
  });
}

/**
 * GET /api/videos/:userId?page=1&limit=20
 */
export async function getUserVideos(request, env, userId) {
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

      const videos = await env.DB.prepare(`
        SELECT id, user_id, file_path, file_name, duration_ms, file_size_bytes,
               recorded_at, alert_id, shared_count, uploaded_to_cloud, cloud_url,
               notes, is_encrypted, viewable_by_user, created_at, updated_at
        FROM videos
        WHERE user_id = ? AND viewable_by_user = 1
        ORDER BY recorded_at DESC
        LIMIT ? OFFSET ?
      `).bind(targetId, limit, offset).all();

      const countResult = await env.DB.prepare(
        'SELECT COUNT(*) as count FROM videos WHERE user_id = ? AND viewable_by_user = 1'
      ).bind(targetId).first();

      return successResponse({
        videos: videos.results || [],
        pagination: {
          page,
          limit,
          total: countResult.count,
          totalPages: Math.ceil(countResult.count / limit)
        }
      });
    } catch (error) {
      return serverErrorResponse('Failed to fetch videos', error);
    }
  });
}

/**
 * GET /api/videos/:id
 */
export async function getVideo(request, env, videoId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(videoId);

      const video = await env.DB.prepare(`
        SELECT id, user_id, file_path, file_name, duration_ms, file_size_bytes,
               recorded_at, alert_id, shared_count, uploaded_to_cloud, cloud_url,
               notes, is_encrypted, encryption_iv, viewable_by_user, created_at, updated_at
        FROM videos
        WHERE id = ?
        LIMIT 1
      `).bind(id).first();

      if (!video) {
        return notFoundResponse('Video not found');
      }
      if (video.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      return successResponse(video);
    } catch (error) {
      return serverErrorResponse('Failed to fetch video', error);
    }
  });
}

/**
 * PUT /api/videos/:id
 */
export async function updateVideo(request, env, videoId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(videoId);
      const body = await request.json();

      // Verify ownership
      const video = await env.DB.prepare(
        'SELECT user_id FROM videos WHERE id = ? LIMIT 1'
      ).bind(id).first();

      if (!video) {
        return notFoundResponse('Video not found');
      }
      if (video.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      const { notes, cloud_url, uploaded_to_cloud } = body;
      const now = Date.now();

      await env.DB.prepare(`
        UPDATE videos
        SET notes = COALESCE(?, notes),
            cloud_url = COALESCE(?, cloud_url),
            uploaded_to_cloud = COALESCE(?, uploaded_to_cloud),
            updated_at = ?
        WHERE id = ?
      `).bind(
        notes || null,
        cloud_url || null,
        uploaded_to_cloud !== undefined ? (uploaded_to_cloud ? 1 : 0) : null,
        now,
        id
      ).run();

      return successResponse({ updated_at: now }, 'Video updated successfully');
    } catch (error) {
      return serverErrorResponse('Failed to update video', error);
    }
  });
}

/**
 * DELETE /api/videos/:id
 */
export async function deleteVideo(request, env, videoId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(videoId);

      // Verify ownership
      const video = await env.DB.prepare(
        'SELECT user_id FROM videos WHERE id = ? LIMIT 1'
      ).bind(id).first();

      if (!video) {
        return notFoundResponse('Video not found');
      }
      if (video.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }

      // Delete video sharing entries first
      await env.DB.prepare('DELETE FROM video_sharing WHERE video_id = ?').bind(id).run();
      
      // Delete video
      await env.DB.prepare('DELETE FROM videos WHERE id = ?').bind(id).run();

      return noContentResponse();
    } catch (error) {
      return serverErrorResponse('Failed to delete video', error);
    }
  });
}

/**
 * POST /api/videos/:id/share
 * Share video with contacts (v1.1 feature)
 */
export async function shareVideo(request, env, videoId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(videoId);
      const body = await request.json();
      const { contact_ids } = body;

      if (!Array.isArray(contact_ids) || contact_ids.length === 0) {
        return errorResponse('Contact IDs array is required');
      }

      // Verify video ownership
      const video = await env.DB.prepare(
        'SELECT user_id, file_name, file_path, uploaded_to_cloud FROM videos WHERE id = ? LIMIT 1'
      ).bind(id).first();

      if (!video) {
        return notFoundResponse('Video not found');
      }
      if (video.user_id !== auth.user.id) {
        return errorResponse('Unauthorized', 403);
      }
      if (!video.uploaded_to_cloud || !video.file_path) return errorResponse('Video upload is not complete', 409);

      const now = Date.now();
      const expiresAt = now + (72 * 60 * 60 * 1000); // 72 hours
      const sharedCount = contact_ids.length;
      const shares = [];
      const baseUrl = (env.PUBLIC_API_URL || new URL(req.url).origin).replace(/\/$/, '');

      for (const contactId of contact_ids) {
        const owned = await env.DB.prepare('SELECT id FROM contacts WHERE id = ? AND user_id = ?')
          .bind(contactId, auth.user.id).first();
        if (!owned) return errorResponse('Contact not found', 404);
      }
      // Share with each contact
      for (const contactId of contact_ids) {
        const accessToken = generateAccessToken();
        
        // Insert or update sharing record
        await env.DB.prepare(`
          INSERT INTO video_sharing (video_id, contact_id, shared_at, access_token, access_expires_at, view_count)
          VALUES (?, ?, ?, ?, ?, 0)
          ON CONFLICT(video_id, contact_id) 
          DO UPDATE SET access_token = ?, access_expires_at = ?, shared_at = ?
        `).bind(id, contactId, now, accessToken, expiresAt, accessToken, expiresAt, now).run();

        const contact = await env.DB.prepare('SELECT name, phone, email FROM contacts WHERE id = ? AND user_id = ?')
          .bind(contactId, auth.user.id).first();
        const accessUrl = `${baseUrl}/api/videos/shared/${accessToken}/file`;
        const recipient = await env.DB.prepare(`SELECT u.id FROM users u JOIN contacts c
          ON ${phoneNumbersMatchSql('u.phone', 'c.phone')} WHERE c.id = ?`)
          .bind(contactId).first();
        let pushSent = false;
        let emailSent = false;
        if (!recipient && !contact.email) {
          shares.push({ contact_id: contactId, phone: contact.phone, access_url: accessUrl, push_sent: false, email_sent: false });
          continue;
        }
        if (!recipient) {
          // Email sharing remains available for contacts without an account.
        } else {
        // Create notification for the registered recipient, not the contact row ID.
        await env.DB.prepare(`
          INSERT INTO notifications (user_id, type, message, time, sender_id, is_read, created_at)
          VALUES (?, 'video_shared', ?, ?, ?, 0, ?)
        `).bind(
          recipient.id,
          `${auth.user.full_name || 'Your contact'} shared an emergency video`,
          now,
          auth.user.id,
          now
        ).run();
          try {
            pushSent = (await sendFcmToUser(env, recipient.id, { title: 'Emergency video shared', body: `${auth.user.full_name || 'Your contact'} shared an emergency video` }, {
              type: 'VIDEO_SHARED', video_url: accessUrl, sender_name: auth.user.full_name || 'Your contact'
            })) > 0;
          } catch (pushError) {
            console.error('Video push delivery failed:', pushError.message);
          }
        }
        if (contact.email && env.SMTPFAST_API_KEY) {
          try {
            const mail = await fetch('https://api.smtpfa.st/v1/send', {
              method: 'POST',
              headers: { Authorization: `Bearer ${env.SMTPFAST_API_KEY}`, 'Content-Type': 'application/json' },
              body: JSON.stringify({
                from: { email: env.SMTP_FROM_EMAIL || 'noreply@pulsecheck.app', name: 'PulseCheck Emergency' },
                to: [{ email: contact.email, name: contact.name || contact.email }],
                subject: `Emergency video shared by ${auth.user.full_name || 'your contact'}`,
                html: `<p>${escapeHtml(auth.user.full_name || 'Your contact')} shared an emergency video with you.</p><p><a href="${accessUrl}">Watch video</a></p><p>This private link expires in 72 hours.</p>`
              })
            });
            emailSent = mail.ok;
          } catch (mailError) {
            console.error('Video email delivery failed:', mailError.message);
          }
        }
        shares.push({ contact_id: contactId, phone: contact.phone, email: contact.email, name: contact.name,
          access_url: accessUrl, push_sent: pushSent, email_sent: emailSent });
      }

      // Update shared count
      await env.DB.prepare(
        'UPDATE videos SET shared_count = ? WHERE id = ?'
      ).bind(sharedCount, id).run();

      return successResponse({
        shared_count: sharedCount,
        expires_at: expiresAt,
        shares
      }, 'Video shared successfully');
    } catch (error) {
      return serverErrorResponse('Failed to share video', error);
    }
  });
}

/**
 * GET /api/videos/shared/:contactId
 * Get videos shared with a contact (v1.1 feature)
 */
export async function getSharedVideos(request, env, contactId) {
  return requireAuth(request, env, async (req, env, auth) => {
    try {
      const id = parseInt(contactId);

      const recipient = await env.DB.prepare(`SELECT id FROM contacts WHERE id = ? AND ${phoneNumbersMatchSql('phone', '?')}`)
        .bind(id, auth.user.phone).first();
      if (!recipient) return errorResponse('Contact not found', 404);
      const sharedVideos = await env.DB.prepare(`
        SELECT 
          v.id, v.file_name, v.duration_ms, v.file_size_bytes, v.recorded_at,
          v.cloud_url, v.notes, vs.shared_at, vs.access_token, 
          vs.access_expires_at, vs.view_count, vs.last_viewed_at,
          u.full_name as owner_name
        FROM video_sharing vs
        JOIN videos v ON vs.video_id = v.id
        JOIN users u ON v.user_id = u.id
        WHERE vs.contact_id = ? AND vs.access_expires_at > ?
        ORDER BY vs.shared_at DESC
      `).bind(id, Date.now()).all();

      return successResponse(sharedVideos.results || []);
    } catch (error) {
      return serverErrorResponse('Failed to fetch shared videos', error);
    }
  });
}
