pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ModKit"
if (providers.gradleProperty("fixtureBeta").orNull == "true") {
    // Isolated graph: no laboratory, companion, probe or native build projects.
    include(":beta")
} else {
    include(":app")
    include(":runtimeprobe")
    include(":testgame")
    include(":spacecompanion")
    include(":nativefixture")
    include(":practicekit", ":polar")
}
