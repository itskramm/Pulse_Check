/**
 * API Router - Routes all requests to appropriate handlers
 */

import { handleOptions, addCorsHeaders } from './middleware/cors.js';
import { errorResponse } from './utils/response.js';

// Import route handlers
import { registerUser, loginUser, logoutUser, getUser, updateUser, resetPassword } from './routes/users.js';
import { getContacts, createContact, updateContact, deleteContact, searchContacts } from './routes/contacts.js';
import { getNotifications, createNotification, markNotificationRead, deleteNotification, getUnreadCount } from './routes/notifications.js';
import { createAlert, getUserAlerts, getAlert, updateAlertStatus, getAlertLocationUpdates, deleteAlert } from './routes/alerts.js';
import { uploadVideoFile, downloadOwnVideoFile, downloadSharedVideoFile, getVideoProgress, getReceivedVideos } from './routes/video-storage.js';
import { createVideo, getUserVideos, getVideo, updateVideo, deleteVideo, shareVideo, getSharedVideos } from './routes/videos.js';
import { saveLocationUpdate, getLocationTracking, getLiveLocation } from './routes/location.js';
import { registerFCMToken, updateFCMToken, unregisterFCMToken } from './routes/fcm.js';
import { createSession, getUserSessions, deleteSession } from './routes/sessions.js';

/**
 * Route a request to the appropriate handler
 */
export async function handleRequest(request, env) {
  // Handle OPTIONS preflight
  if (request.method === 'OPTIONS') {
    return handleOptions();
  }

  const url = new URL(request.url);
  const path = url.pathname;
  const method = request.method;

  console.log(`${method} ${path}`);

  try {
    let response;

    // Users routes
    if (path === '/api/users/register' && method === 'POST') {
      response = await registerUser(request, env);
    } else if (path === '/api/users/login' && method === 'POST') {
      response = await loginUser(request, env);
    } else if (path === '/api/users/logout' && method === 'POST') {
      response = await logoutUser(request, env);
    } else if (path === '/api/users/reset-password' && method === 'POST') {
      response = await resetPassword(request, env);
    } else if (path.match(/^\/api\/users\/\d+$/) && method === 'GET') {
      const userId = path.split('/')[3];
      response = await getUser(request, env, userId);
    } else if (path.match(/^\/api\/users\/\d+$/) && method === 'PUT') {
      const userId = path.split('/')[3];
      response = await updateUser(request, env, userId);
    }

    // Contacts routes
    else if (path.match(/^\/api\/contacts\/\d+\/search$/) && method === 'GET') {
      const userId = path.split('/')[3];
      response = await searchContacts(request, env, userId);
    } else if (path.match(/^\/api\/contacts\/\d+$/) && method === 'GET') {
      const userId = path.split('/')[3];
      response = await getContacts(request, env, userId);
    } else if (path === '/api/contacts' && method === 'POST') {
      response = await createContact(request, env);
    } else if (path.match(/^\/api\/contacts\/\d+$/) && method === 'PUT') {
      const contactId = path.split('/')[3];
      response = await updateContact(request, env, contactId);
    } else if (path.match(/^\/api\/contacts\/\d+$/) && method === 'DELETE') {
      const contactId = path.split('/')[3];
      response = await deleteContact(request, env, contactId);
    }

    // Notifications routes
    else if (path.match(/^\/api\/notifications\/\d+\/unread-count$/) && method === 'GET') {
      const userId = path.split('/')[3];
      response = await getUnreadCount(request, env, userId);
    } else if (path.match(/^\/api\/notifications\/\d+$/) && method === 'GET') {
      const userId = path.split('/')[3];
      response = await getNotifications(request, env, userId);
    } else if (path === '/api/notifications' && method === 'POST') {
      response = await createNotification(request, env);
    } else if (path.match(/^\/api\/notifications\/\d+\/read$/) && method === 'PUT') {
      const notificationId = path.split('/')[3];
      response = await markNotificationRead(request, env, notificationId);
    } else if (path.match(/^\/api\/notifications\/\d+$/) && method === 'DELETE') {
      const notificationId = path.split('/')[3];
      response = await deleteNotification(request, env, notificationId);
    }

    // Alerts routes
    else if (path.match(/^\/api\/alerts\/\d+\/location-updates$/) && method === 'GET') {
      const alertId = path.split('/')[3];
      response = await getAlertLocationUpdates(request, env, alertId);
    } else if (path.match(/^\/api\/alerts\/\d+\/status$/) && method === 'PUT') {
      const alertId = path.split('/')[3];
      response = await updateAlertStatus(request, env, alertId);
    } else if (path.match(/^\/api\/alerts\/\d+$/) && method === 'GET') {
      const id = path.split('/')[3];
      response = url.searchParams.has('page') || url.searchParams.has('limit')
        ? await getUserAlerts(request, env, id)
        : await getAlert(request, env, id);
    } else if (path.match(/^\/api\/alerts\/\d+$/) && method === 'DELETE') {
      response = await deleteAlert(request, env, path.split('/')[3]);
    } else if (path === '/api/alerts' && method === 'POST') {
      response = await createAlert(request, env);
    } else if (path.match(/^\/api\/alerts\/\d+$/) && method === 'GET') {
      const userId = path.split('/')[3];
      response = await getUserAlerts(request, env, userId);
    }

    // Videos routes
    else if (path === '/api/videos/received' && method === 'GET') {
      response = await getReceivedVideos(request, env);
    } else if (path.match(/^\/api\/videos\/shared\/[a-f0-9]{64}\/file$/i) && method === 'GET') {
      response = await downloadSharedVideoFile(request, env, path.split('/')[4]);
    } else if (path.match(/^\/api\/videos\/\d+\/progress$/) && method === 'GET') {
      response = await getVideoProgress(request, env, path.split('/')[3]);
    } else if (path.match(/^\/api\/videos\/\d+\/file$/) && method === 'PUT') {
      response = await uploadVideoFile(request, env, path.split('/')[3]);
    } else if (path.match(/^\/api\/videos\/\d+\/file$/) && method === 'GET') {
      response = await downloadOwnVideoFile(request, env, path.split('/')[3]);
    } else if (path.match(/^\/api\/videos\/shared\/\d+$/) && method === 'GET') {
      const contactId = path.split('/')[4];
      response = await getSharedVideos(request, env, contactId);
    } else if (path.match(/^\/api\/videos\/\d+\/share$/) && method === 'POST') {
      const videoId = path.split('/')[3];
      response = await shareVideo(request, env, videoId);
    } else if (path.match(/^\/api\/videos\/\d+$/) && method === 'GET') {
      const segments = path.split('/');
      if (segments.length === 4) {
        const videoOrUserId = segments[3];
        // Distinguish between GET video by ID and GET user videos
        // If request has pagination params, it's getUserVideos
        if (url.searchParams.has('page') || url.searchParams.has('limit')) {
          response = await getUserVideos(request, env, videoOrUserId);
        } else {
          response = await getVideo(request, env, videoOrUserId);
        }
      }
    } else if (path === '/api/videos' && method === 'POST') {
      response = await createVideo(request, env);
    } else if (path.match(/^\/api\/videos\/\d+$/) && method === 'PUT') {
      const videoId = path.split('/')[3];
      response = await updateVideo(request, env, videoId);
    } else if (path.match(/^\/api\/videos\/\d+$/) && method === 'DELETE') {
      const videoId = path.split('/')[3];
      response = await deleteVideo(request, env, videoId);
    }

    // Location routes
    else if (path === '/api/location/live' && method === 'GET') {
      response = await getLiveLocation(request, env);
    } else if (path.match(/^\/api\/location\/live\/\d+$/) && method === 'GET') {
      const userId = path.split('/')[4];
      response = await getLiveLocation(request, env, userId);
    } else if (path.match(/^\/api\/location\/\d+$/) && method === 'GET') {
      const alertId = path.split('/')[3];
      response = await getLocationTracking(request, env, alertId);
    } else if (path === '/api/location' && method === 'POST') {
      response = await saveLocationUpdate(request, env);
    }

    // FCM routes
    else if (path === '/api/fcm/register' && method === 'POST') {
      response = await registerFCMToken(request, env);
    } else if (path === '/api/fcm/update' && method === 'PUT') {
      response = await updateFCMToken(request, env);
    } else if (path === '/api/fcm/unregister' && method === 'DELETE') {
      response = await unregisterFCMToken(request, env);
    }

    // Sessions routes
    else if (path === '/api/sessions' && method === 'POST') {
      response = await createSession(request, env);
    } else if (path.match(/^\/api\/sessions\/\d+$/) && method === 'GET') {
      const userId = path.split('/')[3];
      response = await getUserSessions(request, env, userId);
    } else if (path.match(/^\/api\/sessions\/.+$/) && method === 'DELETE') {
      const token = path.split('/')[3];
      response = await deleteSession(request, env, token);
    }

    // Root endpoint - API info
    else if (path === '/' || path === '/api') {
      response = new Response(JSON.stringify({
        name: 'PulseCheck API',
        version: '1.0.0',
        status: 'operational',
        timestamp: Date.now(),
        endpoints: {
          users: '/api/users',
          contacts: '/api/contacts',
          notifications: '/api/notifications',
          alerts: '/api/alerts',
          videos: '/api/videos',
          location: '/api/location',
          fcm: '/api/fcm',
          sessions: '/api/sessions'
        }
      }, null, 2), {
        status: 200,
        headers: { 'Content-Type': 'application/json' }
      });
    }

    // 404 Not Found
    else {
      response = errorResponse('Endpoint not found', 404);
    }

    // Add CORS headers to response
    return addCorsHeaders(response);

  } catch (error) {
    console.error('Request handling error:', error);
    const errorResp = errorResponse('Internal server error', 500);
    return addCorsHeaders(errorResp);
  }
}
