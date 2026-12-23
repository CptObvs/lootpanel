package io.github.cptobvs.lootpanel.update

import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.time.Instant

class GitHubException(message: String) : RuntimeException(message)

interface GitHubClient {
    /** Commits of the main branch that are missing in [commit], newest first. */
    fun commitsSince(repository: GitHubRepository, commit: String): List<NewCommit>
}

data class GitHubRepository(val owner: String, val name: String)

@Component
class RestGitHubClient(builder: RestClient.Builder) : GitHubClient {
    private val http = builder.baseUrl("https://api.github.com").build()

    override fun commitsSince(repository: GitHubRepository, commit: String): List<NewCommit> = try {
        http.get()
            .uri("/repos/{owner}/{name}/compare/{commit}...main", repository.owner, repository.name, commit)
            .retrieve()
            .body<Comparison>()!!
            .commits
            .map { NewCommit(it.sha, it.commit.message.lineSequence().first(), it.commit.committer.date, it.htmlUrl) }
            .asReversed()
    } catch (_: HttpClientErrorException.NotFound) {
        throw GitHubException("GitHub does not know the installed version")
    } catch (e: HttpClientErrorException) {
        throw GitHubException("GitHub refused the request (${e.statusCode.value()})")
    } catch (_: RestClientException) {
        throw GitHubException("GitHub could not be reached")
    }

    private data class Comparison(val commits: List<Commit>)

    private data class Commit(val sha: String, val htmlUrl: String, val commit: Details)

    private data class Details(val message: String, val committer: Committer)

    private data class Committer(val date: Instant)
}
