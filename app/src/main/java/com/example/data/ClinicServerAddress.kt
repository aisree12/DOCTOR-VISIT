package com.example.data

import java.net.URI

/**
 * Validates and normalizes a hospital-owned Cloudflare Worker base URL.
 *
 * A Worker URL is an address, not an authentication credential. Staff authorization
 * remains the responsibility of the hospital's Worker API.
 */
object ClinicServerAddress {
    fun normalize(input: String): Result<String> {
        val raw = input.trim()
        if (raw.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your hospital's server address."))
        }

        return try {
            val uri = URI(raw)
            val scheme = uri.scheme?.lowercase()
            require(scheme == "https") {
                "Use the secure HTTPS address supplied by your hospital administrator."
            }
            require(!uri.host.isNullOrBlank()) {
                "Enter a valid Worker address, for example https://your-clinic.workers.dev."
            }
            require(uri.userInfo == null && uri.query == null && uri.fragment == null) {
                "Enter only the Worker base address, without a username, password, query, or fragment."
            }
            require(uri.path.isNullOrBlank() || uri.path == "/") {
                "Enter the Worker base address only; do not add an API path."
            }
            require(uri.port == -1 || uri.port == 443) {
                "Use the standard secure HTTPS address supplied by Cloudflare."
            }
            val host = uri.host.lowercase()
            require(host.endsWith(".workers.dev") || host.contains(".")) {
                "Enter the full Worker hostname supplied by Cloudflare."
            }
            Result.success("https://$host")
        } catch (error: Exception) {
            Result.failure(
                if (error is IllegalArgumentException) error
                else IllegalArgumentException("That server address is not valid. Check it and try again.")
            )
        }
    }

    /** Stable, non-reversible identifier suitable for namespacing local cache files. */
    fun localPartitionKey(normalizedAddress: String): String {
        val bytes = java.security.MessageDigest.getInstance("SHA-256")
            .digest(normalizedAddress.toByteArray(Charsets.UTF_8))
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }
}
