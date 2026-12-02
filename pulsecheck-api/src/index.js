/**
 * PulseCheck API - Cloudflare Workers Entry Point
 * 
 * Complete REST API for PulseCheck mobile safety app
 * Features: User auth, contacts, SOS alerts, video sharing, live location tracking
 */

import { handleRequest } from './router.js';

export default {
  async fetch(request, env, ctx) {
    const startTime = Date.now();
    
    try {
      const response = await handleRequest(request, env);
      
      // Log request duration
      const duration = Date.now() - startTime;
      console.log(`Request completed in ${duration}ms`);
      
      return response;
    } catch (error) {
      console.error('Unhandled error:', error);
      
      return new Response(JSON.stringify({
        success: false,
        error: 'Internal server error',
        timestamp: Date.now()
      }), {
        status: 500,
        headers: {
          'Content-Type': 'application/json',
          'Access-Control-Allow-Origin': '*'
        }
      });
    }
  }
};
