/**
 * Input validation utilities
 */

export function validateEmail(email) {
  if (!email || typeof email !== 'string') return false;
  const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
  return emailRegex.test(email);
}

export function validatePhone(phone) {
  if (!phone || typeof phone !== 'string') return false;
  // Support international format with +
  const phoneRegex = /^\+?[1-9]\d{6,14}$/;
  return phoneRegex.test(phone.replace(/[\s\-()]/g, ''));
}

export function validatePassword(password) {
  if (!password || typeof password !== 'string') return false;
  // Minimum 8 characters, at least one letter and one number
  return password.length >= 8 && /[A-Za-z]/.test(password) && /\d/.test(password);
}

export function validateNotEmpty(value) {
  return value && typeof value === 'string' && value.trim().length > 0;
}

export function validateInteger(value) {
  return Number.isInteger(value) && value > 0;
}

export function validateLatitude(lat) {
  return typeof lat === 'number' && lat >= -90 && lat <= 90;
}

export function validateLongitude(lon) {
  return typeof lon === 'number' && lon >= -180 && lon <= 180;
}

export function validateAlertStatus(status) {
  return ['sent', 'failed', 'pending', 'cancelled'].includes(status);
}

export function validateNotificationType(type) {
  return ['contact_added', 'sos_sent', 'sos_received', 'video_recorded', 'video_shared', 'cloud_sync'].includes(type);
}

export function sanitizeInput(input) {
  if (typeof input !== 'string') return input;
  // Basic XSS prevention
  return input.trim().replace(/[<>]/g, '');
}
