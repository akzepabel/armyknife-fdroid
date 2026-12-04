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
        // Astronomy Engine (eclipses) is published only on JitPack; nothing else may come from there.
        maven("https://jitpack.io") { content { includeGroup("io.github.cosinekitty") } }
    }
}

rootProject.name = "ArmyKnife"
include(":app")
include(":exactreal")
