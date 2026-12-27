import java.util.Properties

// Tests against the original: where the game, the tables taken out of it and the recordings are.
// Folders that are missing make those tests skip. They are inputs, so a cached run without them is not reused.
val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val folders = mapOf("frontier.game.dir" to "game-data", "frontier.exports.dir" to "../exports", "frontier.reference.dir" to "../.fe2/reference")
    .mapValues { (name, usual) -> rootProject.file(local.getProperty(name) ?: usual).path }

tasks.withType<Test>().configureEach {
    workingDir = rootProject.projectDir
    maxHeapSize = "3g"
    maxParallelForks = 4
    for ((name, folder) in folders) {
        systemProperty(name, folder)
        inputs.files(folder).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName(name)
    }
    testLogging {
        events("skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStandardStreams = true
    }
}
