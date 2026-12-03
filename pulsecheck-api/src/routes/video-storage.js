import { requireAuth } from '../middleware/auth.js';
import { errorResponse, serverErrorResponse } from '../utils/response.js';
import { phoneNumbersMatchSql } from '../utils/phone.js';

// R2 is private: the Worker checks the session and ownership on every request.
export async function uploadVideoFile(request, env, videoId) {
  return requireAuth(request, env, async (req, bindings, auth) => {
    let jobStarted = false;
    try {
      const video = await bindings.DB.prepare('SELECT user_id FROM videos WHERE id = ?')
        .bind(Number(videoId)).first();
      if (!video || video.user_id !== auth.user.id) return errorResponse('Video not found', 404);
      const size = Number(req.headers.get('content-length'));
      if (!Number.isSafeInteger(size) || size <= 0 || size > 100 * 1024 * 1024 || !req.body) {
        return errorResponse('A video body with a valid Content-Length of at most 100 MB is required', 400);
      }
      if (bindings.JOB_PROGRESS) {
        const job = await bindings.DB.prepare(`INSERT INTO jobs (user_id, video_id, status, progress, updated_at)
          VALUES (?, ?, 'uploading', 0, ?)
          ON CONFLICT(video_id) DO UPDATE SET status = 'uploading', progress = 0, updated_at = EXCLUDED.updated_at
          WHERE jobs.status <> 'uploading' OR jobs.updated_at < ?`)
          .bind(auth.user.id, Number(videoId), Date.now(), Date.now() - 600000).run();
        if (!job.meta.last_row_id) return errorResponse('Upload already in progress', 409);
        jobStarted = true;
      }
      const key = `videos/${auth.user.id}/${videoId}/${crypto.randomUUID()}.mp4`;
      await bindings.EMERGENCY_VIDEOS.put(key, req.body, { httpMetadata: { contentType: 'video/mp4' }, size });
      try {
        await bindings.DB.prepare('UPDATE videos SET file_path = ?, file_size_bytes = ?, uploaded_to_cloud = 1, updated_at = ? WHERE id = ? AND user_id = ?')
          .bind(key, size, Date.now(), Number(videoId), auth.user.id).run();
      } catch (error) {
        await bindings.EMERGENCY_VIDEOS.delete(key);
        throw error;
      }
      if (bindings.JOB_PROGRESS) await bindings.DB.prepare(
        "UPDATE jobs SET status = 'completed', progress = 100, updated_at = ? WHERE video_id = ? AND user_id = ?"
      ).bind(Date.now(), Number(videoId), auth.user.id).run();
      return Response.json({ success: true, data: { id: Number(videoId) } }, { status: 200 });
    } catch (error) {
      if (jobStarted) {
        try {
          await bindings.DB.prepare("UPDATE jobs SET status = 'failed', updated_at = ? WHERE video_id = ? AND user_id = ?")
            .bind(Date.now(), Number(videoId), auth.user.id).run();
        } catch { /* Preserve the original upload failure if the database is unavailable. */ }
      }
      return serverErrorResponse('Failed to upload video', error);
    }
  });
}

export async function downloadOwnVideoFile(request, env, videoId) {
  return requireAuth(request, env, async (req, bindings, auth) => {
    try {
      const video = await bindings.DB.prepare('SELECT file_path, user_id FROM videos WHERE id = ? AND uploaded_to_cloud = 1')
        .bind(Number(videoId)).first();
      if (!video || !video.file_path.startsWith(`videos/${video.user_id}/${videoId}/`)) return errorResponse('Video not found', 404);
      if (video.user_id !== auth.user.id) {
        const shared = await bindings.DB.prepare(`SELECT vs.id FROM video_sharing vs
          JOIN contacts c ON c.id = vs.contact_id
          WHERE vs.video_id = ? AND ${phoneNumbersMatchSql('c.phone', '?')} AND vs.access_expires_at > ?`)
          .bind(Number(videoId), auth.user.phone, Date.now()).first();
        if (!shared) return errorResponse('Video not found', 404);
      }
      const object = await bindings.EMERGENCY_VIDEOS.get(video.file_path);
      if (!object) return errorResponse('Video not found', 404);
      return new Response(object.body, { headers: { 'Content-Type': 'video/mp4', 'Content-Length': String(object.size), 'Cache-Control': 'private, no-store' } });
    } catch (error) {
      return serverErrorResponse('Failed to retrieve video', error);
    }
  });
}

export async function downloadSharedVideoFile(request, env, accessToken) {
  try {
    const share = await env.DB.prepare(`SELECT vs.id, v.id AS video_id, v.user_id, v.file_path
      FROM video_sharing vs JOIN videos v ON v.id = vs.video_id
      WHERE vs.access_token = ? AND vs.access_expires_at > ? AND v.uploaded_to_cloud = 1 LIMIT 1`)
      .bind(accessToken, Date.now()).first();
    if (!share || !share.file_path?.startsWith(`videos/${share.user_id}/${share.video_id}/`)) {
      return errorResponse('Shared video not found or link expired', 404);
    }
    const object = await env.EMERGENCY_VIDEOS.get(share.file_path);
    if (!object) return errorResponse('Shared video not found', 404);
    await env.DB.prepare('UPDATE video_sharing SET view_count = view_count + 1, last_viewed_at = ? WHERE id = ?')
      .bind(Date.now(), share.id).run();
    return new Response(object.body, { headers: {
      'Content-Type': 'video/mp4',
      'Content-Length': String(object.size),
      'Content-Disposition': 'inline',
      'Cache-Control': 'private, no-store'
    } });
  } catch (error) {
    return serverErrorResponse('Failed to retrieve shared video', error);
  }
}

export async function getVideoProgress(request, env, videoId) {
  return requireAuth(request, env, async (req, bindings, auth) => {
    if (!bindings.JOB_PROGRESS) return errorResponse('Job progress is unavailable', 503);
    const job = await bindings.DB.prepare('SELECT id, video_id, status, progress, updated_at FROM jobs WHERE video_id = ? AND user_id = ?')
      .bind(Number(videoId), auth.user.id).first();
    return job ? Response.json({ success: true, data: job }) : errorResponse('Job not found', 404);
  });
}

export async function getReceivedVideos(request, env) {
  return requireAuth(request, env, async (req, bindings, auth) => {
    const videos = await bindings.DB.prepare(`SELECT DISTINCT v.id, v.file_name, v.duration_ms,
      v.file_size_bytes, v.recorded_at, v.notes FROM videos v
      JOIN video_sharing vs ON vs.video_id = v.id JOIN contacts c ON c.id = vs.contact_id
      WHERE ${phoneNumbersMatchSql('c.phone', '?')} AND vs.access_expires_at > ? AND v.uploaded_to_cloud = 1
      ORDER BY v.recorded_at DESC LIMIT 100`).bind(auth.user.phone, Date.now()).all();
    return Response.json({ success: true, data: { videos: videos.results } });
  });
}
