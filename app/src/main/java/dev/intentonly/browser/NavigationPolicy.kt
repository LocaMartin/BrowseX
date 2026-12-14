package dev.intentonly.browser

import android.net.Uri

/**
 * Strict top-level navigation policy:
 * - initial external ACTION_VIEW URL establishes the session origin
 * - subsequent top-level HTTP(S) navigation must have the same origin
 * - non-web schemes and cross-origin destinations are rejected
 *
 * Subresources (images, scripts, fonts, API calls, etc.) are not restricted
 * to the origin, because modern websites commonly host them on CDNs.
 */
class NavigationPolicy(initialUrl: Uri) {
    val sessionOrigin: Origin = requireNotNull(Origin.from(initialUrl)) {
        "Only valid HTTP(S) URLs can start a browser session"
    }

    fun allowsTopLevel(uri: Uri): Boolean {
        val destination = Origin.from(uri) ?: return false
        return destination == sessionOrigin
    }
}
