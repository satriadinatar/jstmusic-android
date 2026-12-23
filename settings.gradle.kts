pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "jstmusic"

include(
    ":app",
    ":core:model",
    ":core:innertube",
    ":core:queue",
    ":core:lyrics",
    ":core:testing",
    ":core:ui",
    ":data",
    ":feature:collection",
    ":feature:player",
    ":feature:search",
    ":playback",
)
