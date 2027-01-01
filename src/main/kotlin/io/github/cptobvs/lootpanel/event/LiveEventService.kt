package io.github.cptobvs.lootpanel.event

import io.github.cptobvs.lootpanel.common.EventStream
import io.github.cptobvs.lootpanel.game.Reaction
import io.github.cptobvs.lootpanel.user.CurrentUser

interface LiveEventService {
    /** The changes of the user's bots and the chat from now on. Admins get those of all bots. */
    fun subscribe(user: CurrentUser): EventStream

    /** Tells everyone who is online if that has changed. */
    fun publishOnline()

    /** Shows a picture to another user who is online. */
    fun cheer(userId: String, toUserId: String, reaction: Reaction)
}
