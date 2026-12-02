/**
 * Standardized API response formatters
 */

export function successResponse(data, message = 'Success') {
  return new Response(JSON.stringify({
    success: true,
    message,
    data,
    timestamp: Date.now()
  }), {
    status: 200,
    headers: {
      'Content-Type': 'application/json'
    }
  });
}

export function errorResponse(message, statusCode = 400, details = null) {
  return new Response(JSON.stringify({
    success: false,
    error: message,
    details,
    timestamp: Date.now()
  }), {
    status: statusCode,
    headers: {
      'Content-Type': 'application/json'
    }
  });
}

export function createdResponse(data, message = 'Created successfully') {
  return new Response(JSON.stringify({
    success: true,
    message,
    data,
    timestamp: Date.now()
  }), {
    status: 201,
    headers: {
      'Content-Type': 'application/json'
    }
  });
}

export function noContentResponse() {
  return new Response(null, {
    status: 204
  });
}

export function unauthorizedResponse(message = 'Unauthorized') {
  return errorResponse(message, 401);
}

export function forbiddenResponse(message = 'Forbidden') {
  return errorResponse(message, 403);
}

export function notFoundResponse(message = 'Resource not found') {
  return errorResponse(message, 404);
}

export function serverErrorResponse(message = 'Internal server error', error = null) {
  console.error('Server error:', error);
  return errorResponse(message, 500);
}
