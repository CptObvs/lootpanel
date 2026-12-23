package io.github.cptobvs.lootpanel.proxy

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ContentRewriterTest {
    private val ui = "/api/instances/one/ui"
    private val rewriter = ContentRewriter(BotUiTarget(ui, 5000, "/"))

    @Test
    fun `module imports are rewritten`() {
        assertEquals(
            """import UI from "$ui/static/ui.js"; import '$ui/a.js'; import('$ui/b.js')""",
            rewriter.rewrite(
                RewritableText.JAVASCRIPT,
                """import UI from "/static/ui.js"; import '/a.js'; import('/b.js')""",
            ),
        )
        val unaffected = """import x from "./c.js"; const from = "/d";"""
        assertEquals(unaffected, rewriter.rewrite(RewritableText.JAVASCRIPT, unaffected))
    }

    @Test
    fun `redirects of scripts go through the shim`() {
        assertEquals(
            "window.location.replace(window.__botUiUrl(action === 'logout' ? '/login' : '/'));",
            rewriter.rewrite(
                RewritableText.JAVASCRIPT,
                "window.location.replace(action === 'logout' ? '/login' : '/');",
            ),
        )
    }

    @Test
    fun `URLs of styles are rewritten`() {
        assertEquals(
            "a{src:url('$ui/a.woff')} b{src:url($ui/b.png)} c{src:url(c.png)} d{src:url(//cdn.test/d.png)}",
            rewriter.rewrite(
                RewritableText.CSS,
                "a{src:url('/a.woff')} b{src:url(/b.png)} c{src:url(c.png)} d{src:url(//cdn.test/d.png)}",
            ),
        )
    }

    @Test
    fun `only text with URLs is rewritten`() {
        assertEquals(RewritableText.JAVASCRIPT, RewritableText.of("application/javascript; charset=utf-8"))
        assertNull(RewritableText.of("application/json"))
        assertNull(RewritableText.of(null))
    }
}
