package dev.pathkit

/** Extract PathKit short codes from URLs, custom-scheme URIs, and clipboard text.
 *  Mirror of the JS / Swift SDK regex so the same codes parse identically across
 *  platforms. */
object UniversalLinks {

    private val CUSTOM_SCHEME = Regex(
        """(?:pathkit|pk[a-z0-9]+)://(?:[a-z]+/)?([A-Za-z0-9\-]{3,64})""",
        RegexOption.IGNORE_CASE
    )
    private val HTTPS_LAST_SEGMENT = Regex(
        """^https?://[^/]+/([A-Za-z0-9\-]{3,64})(?:[/?#].*)?$"""
    )

    @JvmStatic
    fun extractCode(input: String?): String? {
        if (input.isNullOrEmpty()) return null
        CUSTOM_SCHEME.find(input)?.let { return it.groupValues[1] }
        HTTPS_LAST_SEGMENT.find(input)?.let { return it.groupValues[1] }
        return null
    }
}
