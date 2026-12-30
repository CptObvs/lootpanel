package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.leaderboard.GameReward
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.concurrent.TimeUnit

@Service
class LockServiceImpl(
    private val locks: LockRepository,
    private val rewards: GameRewards,
    private val users: UserRepository,
) : LockService {
    override fun today(userId: String) = response(userId, rewards.today())

    @Transactional
    override fun guess(userId: String, request: GuessRequest): LockResponse {
        val day = rewards.today()
        if (request.day != day) throw ConflictException("There is a new lock")
        if (!Lock.isValid(request.guess)) throw BadRequestException("Not a valid guess")
        val code = locks.code(day, Lock::newCode)
        val guesses = locks.guesses(day)[userId].orEmpty()
        if (status(code, guesses) != LockStatus.PLAYING) throw ConflictException("You are done for today")
        if (!locks.add(userId, day, guesses.size, request.guess)) throw ConflictException("You have just guessed")
        if (request.guess == code) rewards.add(userId, GameReward.LOCK, SOLVED_XP)
        return response(userId, day)
    }

    private fun response(userId: String, day: LocalDate): LockResponse {
        val code = locks.code(day, Lock::newCode)
        val all = locks.guesses(day)
        val mine = all[userId].orEmpty()
        val status = status(code, mine)
        val isOver = status != LockStatus.PLAYING
        return LockResponse(
            day = day,
            status = status,
            guesses = mine.map { guess -> Lock.hint(code, guess).let { LockGuess(guess, it.placed, it.misplaced) } },
            code = if (isOver) code else null,
            others = if (isOver) scores(code, all - userId) else emptyList(),
        )
    }

    /** The best first, without those who are still guessing. */
    private fun scores(code: String, guesses: Map<String, List<String>>): List<LockScore> {
        val names = users.findAllById(guesses.keys).associate { it.id to it.username }
        return guesses.mapNotNull { (userId, made) ->
            when (status(code, made)) {
                LockStatus.PLAYING -> null
                LockStatus.SOLVED -> LockScore(names.getValue(userId), made.size)
                LockStatus.FAILED -> LockScore(names.getValue(userId), null)
            }
        }.sortedWith(compareBy(nullsLast<Int>()) { it.guesses })
    }

    private fun status(code: String, guesses: List<String>) = when {
        code in guesses -> LockStatus.SOLVED
        guesses.size >= Lock.GUESSES -> LockStatus.FAILED
        else -> LockStatus.PLAYING
    }

    @Scheduled(initialDelay = 0, fixedDelay = 24, timeUnit = TimeUnit.HOURS)
    override fun deleteOld() = locks.deleteBefore(rewards.today().minusDays(KEEP_DAYS))

    private companion object {
        const val SOLVED_XP = 20
        const val KEEP_DAYS = 30L
    }
}
