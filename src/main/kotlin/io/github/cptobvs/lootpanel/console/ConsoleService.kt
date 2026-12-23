package io.github.cptobvs.lootpanel.console

import io.github.cptobvs.lootpanel.common.EventStream
import io.github.cptobvs.lootpanel.instance.Instance
import java.io.Writer

interface ConsoleService {
    /** Stream the last lines with their colors, then live output until the container stops. */
    fun stream(instance: Instance, tail: Int): EventStream

    /** Write the whole stored output. */
    fun export(instance: Instance, target: Writer)

    /** The last lines of output without colors. */
    fun recentLines(instance: Instance, count: Int): List<String>
}
