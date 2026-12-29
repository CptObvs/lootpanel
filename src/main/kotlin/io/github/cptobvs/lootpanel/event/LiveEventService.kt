package io.github.cptobvs.lootpanel.event

import io.github.cptobvs.lootpanel.common.EventStream
import io.github.cptobvs.lootpanel.user.CurrentUser

interface LiveEventService {
    /** The changes of the user's bots and the chat from now on. Admins get those of all bots. */
    fun subscribe(user: CurrentUser): EventStream
}
