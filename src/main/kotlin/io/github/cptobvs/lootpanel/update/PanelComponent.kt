package io.github.cptobvs.lootpanel.update

/** The parts of LootPanel, each with the image name from compose.yaml. */
enum class PanelComponent(val displayName: String, val image: String, val repository: GitHubRepository) {
    BACKEND("Backend", "ghcr.io/cptobvs/lootpanel:latest", GitHubRepository("CptObvs", "lootpanel")),
    WEB_APP("Web app", "ghcr.io/cptobvs/lootpanel-web:latest", GitHubRepository("CptObvs", "lootpanel-web")),
}
