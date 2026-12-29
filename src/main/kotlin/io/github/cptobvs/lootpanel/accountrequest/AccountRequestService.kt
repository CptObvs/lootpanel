package io.github.cptobvs.lootpanel.accountrequest

/** What people without a login ask for, and what the admins make of it. */
interface AccountRequestService {
    fun askForAccess(request: AccessRequest, ipAddress: String)

    /** Does not tell whether the user exists. */
    fun askForPassword(request: PasswordRequest, ipAddress: String)

    /** The oldest first. */
    fun list(): List<AccountRequestResponse>

    /** Creates the user or sets a new password, but not for the admin who approves it. */
    fun approve(id: String, approvedBy: String): ApprovalResponse

    fun reject(id: String)

    /** Deletes requests that nobody has answered for 30 days. */
    fun deleteOld()
}
