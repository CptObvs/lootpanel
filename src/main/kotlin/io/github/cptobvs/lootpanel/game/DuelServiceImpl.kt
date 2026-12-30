package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.notification.DuelStarted
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.time.Clock
import java.time.Duration
import java.util.UUID
import java.util.concurrent.TimeUnit

@Service
class DuelServiceImpl(
    private val duels: DuelRepository,
    private val rewards: GameRewards,
    private val users: UserRepository,
    private val events: ApplicationEventPublisher,
    private val json: JsonMapper,
    private val clock: Clock,
) : DuelService {
    private val challenges = SlidingWindow(CHALLENGE_WINDOW, MAX_CHALLENGES, clock)

    override fun overview(userId: String): GamesResponse {
        val all = users.findAll()
        val names = all.associate { it.id to it.username }
        val mine = duels.findAll(userId)
        return GamesResponse(
            duels = mine.map { response(it, userId, names.getValue(it.other(userId)), mine) },
            players = all.filterNot { it.blocked || it.id == userId }
                .map { Player(it.id, it.username) }
                .sortedBy { it.username.lowercase() },
        )
    }

    @Transactional
    override fun challenge(userId: String, request: DuelRequest): DuelResponse {
        val opponent = users.findByIdOrNull(request.opponentId)?.takeUnless(User::blocked)
        if (opponent == null || opponent.id == userId) throw BadRequestException("Nobody to play against")
        if (duels.findAll(userId).count { it.status == DuelStatus.OPEN && it.challengerId == userId } >= MAX_OPEN) {
            throw ConflictException("Too many open games")
        }
        // Each one notifies the opponent, and a withdrawn one is no longer open.
        if (challenges.add("$userId ${opponent.id}") > MAX_CHALLENGES) {
            throw TooManyRequestsException("Too many requests. Try again later.")
        }
        val state: Any = when (request.game) {
            Game.HUNT -> Hunt.start()
            Game.HEIST -> Heist.start()
        }
        val duel = Duel(
            id = UUID.randomUUID().toString(),
            game = request.game,
            challengerId = userId,
            opponentId = opponent.id,
            state = json.writeValueAsString(state),
            status = DuelStatus.OPEN,
            winnerId = null,
            changedAt = clock.instant(),
        )
        if (!duels.add(duel)) throw ConflictException("You already have this game open with each other")
        events.publishEvent(DuelChanged(duel))
        val challenger = users.findByIdOrNull(userId)!!.username
        events.publishEvent(UserNotification(opponent.id, DuelStarted(challenger, duel.game), instanceId = null))
        return response(duel, userId)
    }

    @Transactional
    override fun dig(id: String, userId: String, cell: Int): DuelResponse = play(id, userId, Game.HUNT) { duel ->
        val state = json.readValue<HuntState>(duel.state)
        val board = Hunt.board(state)
        if (duel.digger(board.turn) != userId) throw ConflictException("It is not your turn")
        if (cell in board.open) throw ConflictException("Somebody has already dug here")
        val next = state.copy(moves = state.moves + cell)
        val winner = Hunt.board(next).winner
        val played = duel.copy(state = json.writeValueAsString(next))
        if (winner == null) played else finish(played, played.digger(winner))
    }

    @Transactional
    override fun sendBots(id: String, userId: String, bots: List<Int>): DuelResponse =
        play(id, userId, Game.HEIST) { duel ->
            if (!Heist.isValid(bots)) throw BadRequestException("Send exactly ${Heist.BOTS} bots")
            val state = json.readValue<HeistState>(duel.state)
            if (userId in state.bots) throw ConflictException("Your bots are already on their way")
            val next = state.copy(bots = state.bots + (userId to bots))
            val played = duel.copy(state = json.writeValueAsString(next))
            val theirs = next.bots[duel.other(userId)] ?: return@play played
            val mine = Heist.score(next.values, bots, theirs)
            val others = Heist.score(next.values, theirs, bots)
            val winner = when {
                mine > others -> userId
                mine < others -> duel.other(userId)
                else -> null
            }
            finish(played, winner)
        }

    @Transactional
    override fun giveUp(id: String, userId: String): DuelResponse = play(id, userId) { abandon(it, loserId = userId) }

    @Scheduled(initialDelay = 1, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    @Transactional
    override fun cleanUp() {
        val now = clock.instant()
        duels.findIdsUnchangedSince(now - PATIENCE).forEach { id ->
            val duel = duels.findLocked(id) ?: return@forEach
            // Somebody may have played just now.
            if (duel.status == DuelStatus.OPEN && duel.changedAt < now - PATIENCE) {
                store(abandon(duel, loserId = duel.players.first { isTurnOf(duel, it) }))
            }
        }
        duels.deleteBefore(now - KEEP)
    }

    /** Others must not learn that the duel exists. */
    private fun play(id: String, userId: String, game: Game? = null, move: (Duel) -> Duel): DuelResponse {
        val duel = duels.findLocked(id)?.takeIf { userId in it.players && (game == null || it.game == game) }
            ?: throw NotFoundException("Game not found")
        if (duel.status != DuelStatus.OPEN) throw ConflictException("This game is over")
        return response(store(move(duel)), userId)
    }

    private fun store(duel: Duel): Duel {
        val stored = duel.copy(changedAt = clock.instant())
        duels.update(stored)
        events.publishEvent(DuelChanged(stored))
        return stored
    }

    private fun abandon(duel: Duel, loserId: String): Duel {
        if (!hasStarted(duel)) return duel.copy(status = DuelStatus.CANCELLED)
        val winner = duel.other(loserId)
        rewards.add(winner, duel, WIN_XP)
        return duel.copy(status = DuelStatus.FINISHED, winnerId = winner)
    }

    /** @param winnerId null for a draw */
    private fun finish(duel: Duel, winnerId: String?): Duel {
        duel.players.forEach { player ->
            val xp = when (winnerId) {
                null, duel.other(player) -> PLAYED_XP
                else -> WIN_XP
            }
            rewards.add(player, duel, xp)
        }
        return duel.copy(status = DuelStatus.FINISHED, winnerId = winnerId)
    }

    private fun GameRewards.add(userId: String, duel: Duel, xp: Int) =
        add(userId, "${duel.game.value}:${duel.other(userId)}", xp)

    /** The opponent starts. */
    private fun Duel.digger(turn: Int) = if (turn == 0) opponentId else challengerId

    private fun hasStarted(duel: Duel) = when (duel.game) {
        Game.HUNT -> json.readValue<HuntState>(duel.state).moves.isNotEmpty()
        Game.HEIST -> duel.opponentId in json.readValue<HeistState>(duel.state).bots
    }

    private fun isTurnOf(duel: Duel, userId: String) = when (duel.game) {
        Game.HUNT -> duel.digger(Hunt.board(json.readValue(duel.state)).turn) == userId
        Game.HEIST -> userId !in json.readValue<HeistState>(duel.state).bots
    }

    private fun response(duel: Duel, userId: String) =
        response(duel, userId, users.findByIdOrNull(duel.other(userId))!!.username, duels.findAll(userId))

    /** Only what this player may see. */
    private fun response(duel: Duel, userId: String, opponent: String, all: List<Duel>) = DuelResponse(
        id = duel.id,
        game = duel.game,
        status = duel.status,
        opponent = Player(duel.other(userId), opponent),
        myTurn = duel.status == DuelStatus.OPEN && isTurnOf(duel, userId),
        started = hasStarted(duel),
        result = when {
            duel.status != DuelStatus.FINISHED -> null
            duel.winnerId == null -> DuelResult.DRAW
            duel.winnerId == userId -> DuelResult.WON
            else -> DuelResult.LOST
        },
        changedAt = duel.changedAt,
        hunt = if (duel.game == Game.HUNT) hunt(duel, userId) else null,
        heist = if (duel.game == Game.HEIST) heist(duel, userId, all) else null,
    )

    private fun hunt(duel: Duel, userId: String): HuntResponse {
        val state = json.readValue<HuntState>(duel.state)
        val board = Hunt.board(state)
        val me = if (duel.opponentId == userId) 0 else 1
        return HuntResponse(
            open = board.open.map { (cell, content) -> OpenCell(cell, content.finder?.let { it == me }, content.clue) },
            myChests = board.found[me],
            theirChests = board.found[1 - me],
            lastCell = state.moves.lastOrNull(),
            hidden = if (duel.status == DuelStatus.OPEN) emptyList() else (state.chests - board.open.keys).sorted(),
        )
    }

    private fun heist(duel: Duel, userId: String, all: List<Duel>): HeistResponse {
        val state = json.readValue<HeistState>(duel.state)
        val other = duel.other(userId)
        val earlier = all.asSequence()
            .filter { it.game == Game.HEIST && it.id != duel.id && it.other(userId) == other }
            .map { json.readValue<HeistState>(it.state) }
            .filter { it.bots.size == 2 }
            .map { EarlierHeist(it.values, it.bots.getValue(other)) }
        return HeistResponse(
            values = state.values,
            mine = state.bots[userId],
            theirs = state.bots[other].takeIf { state.bots.size == 2 },
            opponentReady = other in state.bots,
            earlier = earlier.take(SHOWN_HEISTS).toList(),
        )
    }

    private companion object {
        const val WIN_XP = 10
        const val PLAYED_XP = 5
        const val MAX_OPEN = 10
        const val SHOWN_HEISTS = 3
        const val MAX_CHALLENGES = 6
        val CHALLENGE_WINDOW: Duration = Duration.ofHours(1)
        val PATIENCE: Duration = Duration.ofDays(3)
        val KEEP: Duration = Duration.ofDays(30)
    }
}
