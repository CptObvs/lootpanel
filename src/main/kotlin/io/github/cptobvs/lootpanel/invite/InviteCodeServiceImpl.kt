package io.github.cptobvs.lootpanel.invite

import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.ForbiddenException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.PasswordGenerator
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.github.cptobvs.lootpanel.user.Permission
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration

@Service
class InviteCodeServiceImpl(
    private val codes: InviteCodeRepository,
    private val users: UserRepository,
    private val clock: Clock,
) : InviteCodeService {
    @Transactional(readOnly = true)
    override fun list(user: CurrentUser): List<InviteCodeResponse> {
        val now = clock.instant()
        val visible = if (user.can(Permission.MANAGE_USERS)) {
            codes.findAllByOrderByCreatedAtDesc()
        } else {
            codes.findByCreatedByIdOrderByCreatedAtDesc(user.id)
        }
        return visible.map { it.toResponse(now) }
    }

    @Transactional
    override fun generate(user: CurrentUser, expiresInHours: Int): InviteCodeResponse {
        val now = clock.instant()
        val creator = users.findLockedById(user.id)!!
        if (!creator.can(Permission.UNLIMITED)) checkLimit(creator)
        val expiresAt = now + Duration.ofHours(expiresInHours.toLong())
        return codes.save(InviteCode(PasswordGenerator.generateCode(), now, expiresAt, creator)).toResponse(now)
    }

    @Transactional
    override fun delete(id: String, user: CurrentUser) {
        val code = codes.findByIdOrNull(id)?.takeIf { user.can(Permission.MANAGE_USERS) || user.id == it.createdBy?.id }
            ?: throw NotFoundException("Code not found")
        if (code.usedAt != null) throw ConflictException("Used codes cannot be deleted")
        codes.delete(code)
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun requireValid(code: String): InviteCode =
        codes.findLockedByCode(code.trim().uppercase())?.takeIf { it.isValidAt(clock.instant()) }
            ?: throw ForbiddenException("Invalid or expired invite code")

    private fun checkLimit(creator: User) {
        val unused = codes.countByCreatedByIdAndUsedAtIsNullAndExpiresAtAfter(creator.id, clock.instant())
        if (unused >= creator.maxInviteCodes) {
            throw ForbiddenException(
                "Invite code limit reached (${creator.maxInviteCodes}). " +
                    "Delete unused codes or ask an admin to increase your limit.",
            )
        }
    }
}
