package io.github.cptobvs.lootpanel.system

import org.springframework.stereotype.Component
import org.springframework.util.unit.DataSize

/** Keeps bots from taking the last memory, because Linux would then end any program, even the database. */
@Component
class ServerMemory {
    /** @param starting how many bots are about to start and have not taken their memory yet */
    fun hasRoom(starting: Int) = hasRoom(SystemServiceImpl.readMemory("MemAvailable"), starting)

    companion object {
        private val KEEP_FREE: DataSize = DataSize.ofMegabytes(500)

        /** Most bots need less. */
        private val PER_BOT: DataSize = DataSize.ofMegabytes(150)

        /** @param available in bytes, null if the server does not tell */
        fun hasRoom(available: Long?, starting: Int) =
            available == null || available >= KEEP_FREE.toBytes() + PER_BOT.toBytes() * (starting + 1)
    }
}
