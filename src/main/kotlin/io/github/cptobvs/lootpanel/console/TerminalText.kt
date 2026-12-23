package io.github.cptobvs.lootpanel.console

/** Cleans terminal output for browsers and text files. */
object TerminalText {
    private const val ESC = "\\x1b"
    private val COLORS = Regex("$ESC\\[[0-9;]*m")

    /** Everything else a terminal would interpret: cursor movement, window titles, control characters. */
    private val CONTROLS = Regex(
        "$ESC\\[[0-9;?]*[@-ln-~]|$ESC\\][^\\x07\\x1b]*(?:\\x07|$ESC\\\\)|$ESC(?!\\[)|" +
            "[\\x00-\\x08\\x0a-\\x1a\\x1c-\\x1f\\x7f]",
    )

    /** Return the printable line, or null if nothing is visible. */
    fun clean(line: String, keepColors: Boolean): String? {
        val colored = CONTROLS.replace(line, "").trimEnd()
        val plain = COLORS.replace(colored, "")
        return if (plain.isBlank()) {
            null
        } else if (keepColors) {
            colored
        } else {
            plain
        }
    }
}
