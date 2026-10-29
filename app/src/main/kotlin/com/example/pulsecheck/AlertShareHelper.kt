package com.example.pulsecheck

/**
 * Generates share codes and deep links for alert history items.
 * Pure functions — no Android context required.
 */

fun generateShareCode(alertId: Long, timestampMs: Long): String {
    val raw = "$alertId:$timestampMs"
    val hash = java.security.MessageDigest.getInstance("SHA-256")
        .digest(raw.toByteArray())
    // 8 hex characters from first 4 bytes of SHA-256
    return hash.take(4).joinToString("") { "%02X".format(it) }
}

fun buildAlertDeepLink(alertId: Long, code: String): String =
    "pulsecheck://alert/$alertId?code=$code"
