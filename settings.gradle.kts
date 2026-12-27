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
include(":app")
include(":runtimeprobe")
include(":testgame")
include(":spacecompanion")

include(":nativefixture")
include(":practicekit", ":polar")
