package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component

/** The running drops miners that have been waiting for a Twitch login for a while. */
@Component
class DropsLogins : PerRun<Boolean>() {
    fun isMissing(instance: Instance) = this[instance] == true
}
