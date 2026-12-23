package io.github.cptobvs.lootpanel.security

import com.nimbusds.jose.jwk.source.ImmutableSecret
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRepository
import io.github.cptobvs.lootpanel.user.toCurrentUser
import org.springframework.data.repository.findByIdOrNull
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration

@Service
class TokenServiceImpl(
    secret: JwtSecret,
    private val users: UserRepository,
    private val clock: Clock,
    private val properties: AppProperties,
) : TokenService {
    private val encoder = NimbusJwtEncoder(ImmutableSecret(secret.key))
    private val decoder = NimbusJwtDecoder.withSecretKey(secret.key).macAlgorithm(ALGORITHM).build()

    override fun createAccessToken(user: User) = create(user)

    override fun createUiToken(userId: String, instanceId: String) =
        create(users.findById(userId).orElseThrow()) { claim(UI_INSTANCE, instanceId) }

    override fun createUiTicket(userId: String, instanceId: String) =
        create(users.findById(userId).orElseThrow(), TICKET_LIFETIME) { claim(TICKET_INSTANCE, instanceId) }

    override fun verifyAccessToken(token: String) =
        verify(token) { !it.hasClaim(UI_INSTANCE) && !it.hasClaim(TICKET_INSTANCE) }

    override fun verifyUiToken(token: String, instanceId: String) =
        verify(token) { it.getClaimAsString(UI_INSTANCE) == instanceId }

    override fun verifyUiTicket(ticket: String, instanceId: String) =
        verify(ticket) { it.getClaimAsString(TICKET_INSTANCE) == instanceId }

    private fun create(
        user: User,
        lifetime: Duration = properties.security.tokenLifetime,
        customize: JwtClaimsSet.Builder.() -> Unit = {},
    ): String {
        val now = clock.instant()
        val claims = JwtClaimsSet.builder()
            .subject(user.id)
            .claim(VERSION, user.tokenVersion)
            .issuedAt(now)
            .expiresAt(now + lifetime)
            .apply(customize)
            .build()
        val header = JwsHeader.with(ALGORITHM).build()
        return encoder.encode(JwtEncoderParameters.from(header, claims)).tokenValue
    }

    private fun verify(token: String, isIntended: (Jwt) -> Boolean): CurrentUser? {
        val jwt = try {
            decoder.decode(token)
        } catch (_: JwtException) {
            return null
        }
        val user = jwt.subject?.let(users::findByIdOrNull) ?: return null
        // Tokens of the former Python backend have no version. They stay valid until the first password change.
        val version = jwt.getClaim<Number>(VERSION)?.toInt() ?: 0
        return if (isIntended(jwt) && !user.blocked && version == user.tokenVersion) user.toCurrentUser() else null
    }

    private companion object {
        val ALGORITHM = MacAlgorithm.HS256
        const val VERSION = "ver"
        const val UI_INSTANCE = "ui"
        const val TICKET_INSTANCE = "ui_ticket"
        val TICKET_LIFETIME: Duration = Duration.ofMinutes(1)
    }
}
