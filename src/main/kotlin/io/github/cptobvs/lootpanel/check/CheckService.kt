package io.github.cptobvs.lootpanel.check

/** Checks the whole server at once. */
interface CheckService {
    /** Run all checks, the most urgent results come first. */
    fun runAll(): List<CheckResponse>
}

data class CheckResponse(
    val id: CheckId,
    val level: CheckLevel,
    val names: List<String>,
    val value: Long?,
    val error: String?,
)
