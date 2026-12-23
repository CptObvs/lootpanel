package io.github.cptobvs.lootpanel.invite

import io.github.cptobvs.lootpanel.user.CurrentUser

interface InviteCodeService {
    /** Users see their own codes, admins see all. */
    fun list(user: CurrentUser): List<InviteCodeResponse>

    /** Create a code. Users can only have a limited number of unused ones. */
    fun generate(user: CurrentUser, expiresInHours: Int): InviteCodeResponse

    /** Delete an unused code. Used ones are kept as history. */
    fun delete(id: String, user: CurrentUser)

    fun requireValid(code: String): InviteCode
}
