package dev.intentonly.browser

import android.net.Uri
import java.util.Locale

/**
 * A web origin is the tuple (scheme, host, effective port).
 * User-info URLs are rejected to avoid ambiguous/deceptive authorities.
 */
data class Origin(
    val scheme: String,
    val host: String,
    val port: Int
) {
    companion object {
        fun from(uri: Uri): Origin? {
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
            if (scheme != "http" && scheme != "https") return null
            if (!uri.userInfo.isNullOrEmpty()) return null

            val host = uri.host?.lowercase(Locale.ROOT) ?: return null
            if (host.isBlank()) return null

            val port = when {
                uri.port != -1 -> uri.port
                scheme == "https" -> 443
                else -> 80
            }
            if (port !in 1..65535) return null
            return Origin(scheme, host, port)
        }
    }
}
