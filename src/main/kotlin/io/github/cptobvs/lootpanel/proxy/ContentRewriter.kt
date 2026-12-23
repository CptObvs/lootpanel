package io.github.cptobvs.lootpanel.proxy

import org.springframework.core.io.ClassPathResource
import java.security.MessageDigest
import java.util.Base64

/** Content whose root-relative URLs have to be moved below the public path of the UI. */
enum class RewritableText(private val typeMarker: String) {
    HTML("text/html"),
    JAVASCRIPT("javascript"),
    CSS("text/css"),
    ;

    companion object {
        fun of(contentType: String?) =
            entries.firstOrNull { contentType.orEmpty().contains(it.typeMarker, ignoreCase = true) }
    }
}

class ContentRewriter(private val target: BotUiTarget) {
    /** Script that redirects the requests of other scripts. */
    private val shim by lazy { SHIM_TEMPLATE.replace(SHIM_BASE_PLACEHOLDER, "\"${target.publicPath}\"") }

    fun rewrite(type: RewritableText, text: String): String = when (type) {
        RewritableText.HTML -> insertShim(rewriteCss(rewriteJavaScript(rewriteUrls(ATTRIBUTE_URL, text))))
        RewritableText.JAVASCRIPT -> rewriteJavaScript(text)
        RewritableText.CSS -> rewriteCss(text)
    }

    /** Add the shim's hash to a Content-Security-Policy that limits scripts. */
    fun allowShim(policy: String): String {
        val hash = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(shim.toByteArray()))
        return SCRIPT_DIRECTIVE.replace(policy) { "${it.value} 'sha256-$hash'" }
    }

    /** Imports and the methods of `location` cannot be intercepted by the shim. */
    private fun rewriteJavaScript(source: String): String =
        LOCATION_CALL.replace(rewriteUrls(IMPORTED_URL, source)) { call ->
            val (start, argument, end) = call.destructured
            "${start}window.__botUiUrl($argument)$end"
        }

    private fun rewriteCss(source: String) = rewriteUrls(CSS_URL, source)

    private fun rewriteUrls(pattern: Regex, text: String) = pattern.replace(text) { match ->
        val (start, url, end) = match.destructured
        start + target.toPublicUrl(url) + end
    }

    /** At the start, before other scripts keep references to the functions it replaces. */
    private fun insertShim(html: String): String {
        val script = "<script>$shim</script>"
        val head = HEAD_TAG.find(html) ?: return script + html
        return html.replaceRange(head.range, head.value + script)
    }

    private companion object {
        const val SHIM_BASE_PLACEHOLDER = "__BASE__"
        val SHIM_TEMPLATE = ClassPathResource("proxy/url-shim.js").getContentAsString(Charsets.UTF_8)

        // The URL patterns have three groups: the text before the URL, the URL and the text after it.
        val ATTRIBUTE_URL = Regex("""((?:href|src|action)\s*=\s*['"])(/(?!/)[^'"]*)(['"])""")
        val IMPORTED_URL = Regex("""(\bimport\s*\(\s*['"]|\b(?:import|from)\s*['"])(/(?!/)[^'"\n]*)(['"])""")
        val CSS_URL = Regex("""(url\(\s*['"]?)(/(?!/)[^)'"\s]*)(['"]?\s*\))""")
        val LOCATION_CALL = Regex("""((?:window\.)?location\.(?:replace|assign)\()([^;\n]*)(\);)""")
        val HEAD_TAG = Regex("""<head\b[^>]*>""", RegexOption.IGNORE_CASE)
        val SCRIPT_DIRECTIVE = Regex("""(?:^|[;,]\s*)script-src(?:-elem)?(?=\s)""", RegexOption.IGNORE_CASE)
    }
}
