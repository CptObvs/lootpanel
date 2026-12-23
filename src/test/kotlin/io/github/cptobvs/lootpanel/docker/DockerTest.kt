package io.github.cptobvs.lootpanel.docker

import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class DockerTest {
    @Test
    fun `parses the state of a container`() {
        val state = DockerOutput.parseState("/miner-1|restarting|137|3|sha256:1")
        assertEquals(ContainerState("miner-1", ContainerPhase.RESTARTING, 137, 3, "sha256:1"), state)
        assertEquals(ContainerPhase.STOPPED, DockerOutput.parseState("/miner-1|exited|0|0|sha256:1").phase)
    }

    @Test
    fun `parses the usage of a container`() {
        val stats = DockerOutput.parseStats("miner-1|12.50%|1.5MiB / 2GiB")
        assertEquals(ContainerStats("miner-1", 12.5, 1_572_864, 2_147_483_648), stats)
        assertEquals(1000, DockerOutput.parseStats("miner-1|0.00%|1kB / 10B").memoryBytes)
        assertFailsWith<DockerException> { DockerOutput.parseStats("miner-1|--|-- / --") }
    }

    @Test
    fun `reads the version of an image`() {
        val json = """{"Id": "sha256:1", "Created": "2026-01-31T10:00:00.5Z",
            "Config": {"Labels": {"org.opencontainers.image.revision": "abc"}}}"""
        val image = DockerOutput.parseImage(JsonMapper().readTree(json))
        assertEquals(LocalImage("sha256:1", Instant.parse("2026-01-31T10:00:00.5Z"), "abc"), image)
        val unlabelled = """{"Id": "sha256:1", "Created": "2026-01-31T10:00:00Z", "Config": {}}"""
        assertNull(DockerOutput.parseImage(JsonMapper().readTree(unlabelled)).revision)
    }
}
