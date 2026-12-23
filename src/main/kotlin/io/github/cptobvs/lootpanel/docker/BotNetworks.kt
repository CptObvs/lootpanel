package io.github.cptobvs.lootpanel.docker

import io.github.cptobvs.lootpanel.common.CommandResult
import java.time.Duration

/**
 * A network of its own for every bot. Users can open a remote browser inside their container, which could
 * otherwise reach the web UIs of other users. Docker keeps networks apart on every server, unlike the containers
 * within one, which depends on the server's kernel.
 */
class BotNetworks(private val range: String, private val docker: (List<String>, Duration) -> CommandResult) {
    /** The network has the name of the container. One after the other, otherwise two could get the same addresses. */
    @Synchronized
    fun create(name: String) {
        if (execute("network", "inspect", name).successful) return
        val subnet = findFreeSubnet(range, usedSubnets())
            ?: throw DockerException("BOT_SUBNETS has no free addresses for another bot")
        val created = execute("network", "create", "--subnet", subnet, name)
        if (!created.successful) throw DockerException(created.errors)
    }

    /** One that still exists does no harm, the next start uses it again. */
    fun remove(name: String) {
        execute("network", "rm", name)
    }

    private fun usedSubnets(): List<String> {
        val ids = execute("network", "ls", "--quiet")
        if (!ids.successful) throw DockerException(ids.errors)
        // Networks can vanish meanwhile, which only makes the exit code useless.
        return execute("network", "inspect", "--format", SUBNETS_FORMAT, *ids.output.lines().toTypedArray())
            .output.split(WHITESPACE).filter(String::isNotEmpty)
    }

    private fun execute(vararg arguments: String) = docker(arguments.asList(), TIMEOUT)

    private companion object {
        const val SUBNETS_FORMAT = "{{range .IPAM.Config}}{{.Subnet}} {{end}}"
        val WHITESPACE = Regex("\\s+")
        val TIMEOUT: Duration = Duration.ofSeconds(30)
    }
}

/** Room for the server's end and one bot. */
private const val PREFIX_LENGTH = 29
private const val ADDRESS_BITS = 32

/** The first subnet within the range that overlaps with none of the others, null if there is none. */
fun findFreeSubnet(range: String, used: List<String>): String? {
    val taken = used.mapNotNull(::parseSubnet)
    val whole = parseSubnet(range) ?: throw DockerException("BOT_SUBNETS is not a range like 10.214.0.0/16")
    val step = 1L shl (ADDRESS_BITS - PREFIX_LENGTH)
    return (whole.first..whole.last step step).asSequence()
        .map { it..<it + step }
        .firstOrNull { subnet -> subnet.last <= whole.last && taken.none { it.overlaps(subnet) } }
        ?.let { "${formatAddress(it.first)}/$PREFIX_LENGTH" }
}

private fun LongRange.overlaps(other: LongRange) = first <= other.last && other.first <= last

/** All addresses of an IPv4 subnet as numbers, null for IPv6 and anything else. */
private fun parseSubnet(text: String): LongRange? {
    val (address, prefix) = SUBNET.matchEntire(text)?.destructured ?: return null
    val number = address.split(".").fold(0L) { value, part -> value * 256 + part.toLong() }
    val size = 1L shl (ADDRESS_BITS - prefix.toInt())
    val first = number - number % size
    return first..<first + size
}

private fun formatAddress(number: Long) = listOf(24, 16, 8, 0).joinToString(".") { "${number shr it and 255}" }

private val SUBNET = Regex("""((?:\d{1,3}\.){3}\d{1,3})/(3[0-2]|[12]?\d)""")
