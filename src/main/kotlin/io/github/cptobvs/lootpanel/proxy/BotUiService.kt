package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.user.CurrentUser
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse

/** Opens the web UIs of the bots, which only listen on this machine. */
interface BotUiService {
    /** Token that lets the user's browser open the UI. */
    fun createSession(instanceId: String, user: CurrentUser): String

    /** Send the request to the bot and answer it with the bot's response. */
    fun forward(instanceId: String, request: HttpServletRequest, response: HttpServletResponse)
}
