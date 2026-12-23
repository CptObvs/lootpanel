package io.github.cptobvs.lootpanel.backup

import org.springframework.boot.SpringApplication
import org.springframework.context.ApplicationContext
import org.springframework.stereotype.Component
import java.time.Duration
import kotlin.system.exitProcess

/** Ends the program. Docker starts it again, see compose.yaml. */
fun interface PanelRestart {
    fun restart()
}

@Component
class ProcessRestart(private val context: ApplicationContext) : PanelRestart {
    override fun restart() {
        Thread.ofPlatform().start {
            // Leaves time to answer the request.
            Thread.sleep(DELAY)
            exitProcess(SpringApplication.exit(context))
        }
    }

    private companion object {
        val DELAY: Duration = Duration.ofSeconds(1)
    }
}
