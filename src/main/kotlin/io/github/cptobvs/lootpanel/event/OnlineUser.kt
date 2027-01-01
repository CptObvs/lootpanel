package io.github.cptobvs.lootpanel.event

import io.github.cptobvs.lootpanel.game.Reaction
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import io.github.cptobvs.lootpanel.user.User

/** Somebody who has LootPanel open right now. */
data class OnlineUser(val userId: String, val username: String, val flair: Flair?, val nameColor: NameColor?)

fun User.toOnlineUser() = OnlineUser(id, username, flair, nameColor)

/** A greeting for a single user. Nobody keeps it. */
data class Cheer(val userId: String, val username: String, val reaction: Reaction)
