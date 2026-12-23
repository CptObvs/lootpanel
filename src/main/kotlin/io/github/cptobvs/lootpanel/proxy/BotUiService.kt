package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.user.CurrentUser
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse

/** Opens the web UIs of the bots, which only listen on this machine. */
interface BotUiService {
    /** Address that opens the UI, valid for a moment. */
    fun createLink(instanceId: String, user: CurrentUser, request: HttpServletRequest): String

    /** Exchange the ticket from the link for a token that lets this browser use the UI. */
    fun logIn(instanceId: String, ticket: String, request: HttpServletRequest): BotUiSession

    /** Send the request to the bot and answer it with the bot's response. */
    fun forward(instanceId: String, request: HttpServletRequest, response: HttpServletResponse)
}

/** @property query what the first page needs behind its path */
data class BotUiSession(val token: String, val query: String)
