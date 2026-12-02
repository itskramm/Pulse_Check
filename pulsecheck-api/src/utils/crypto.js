/**
 * Crypto utilities for password hashing and session tokens
 * Matches Android SHA-256 + salt implementation
 */

/**
 * Generate a random salt (32 bytes, hex encoded)
 */
export function generateSalt() {
  const bytes = new Uint8Array(32);
  crypto.getRandomValues(bytes);
  return Array.from(bytes)
    .map(b => b.toString(16).padStart(2, '0'))
    .join('');
}

/**
 * Hash password with salt using SHA-256
 * Matches Android implementation: SHA-256(password + salt)
 */
export async function hashPassword(password, salt) {
  const encoder = new TextEncoder();
  const data = encoder.encode(password + salt);
  const hashBuffer = await crypto.subtle.digest('SHA-256', data);
  const hashArray = Array.from(new Uint8Array(hashBuffer));
  return hashArray.map(b => b.toString(16).padStart(2, '0')).join('');
}

/**
 * Verify password against stored hash and salt
 */
export async function verifyPassword(password, storedHash, salt) {
  const computedHash = await hashPassword(password, salt);
  return computedHash === storedHash;
}

/**
 * Generate secure session token (64 bytes, hex encoded)
 */
export function generateSessionToken() {
  const bytes = new Uint8Array(64);
  crypto.getRandomValues(bytes);
  return Array.from(bytes)
    .map(b => b.toString(16).padStart(2, '0'))
    .join('');
}

/**
 * Generate 6-digit verification code
 */
export function generateVerificationCode() {
  return Math.floor(100000 + Math.random() * 900000).toString();
}

/**
 * Generate secure access token for video sharing (32 bytes)
 */
export function generateAccessToken() {
  const bytes = new Uint8Array(32);
  crypto.getRandomValues(bytes);
  return Array.from(bytes)
    .map(b => b.toString(16).padStart(2, '0'))
    .join('');
}
