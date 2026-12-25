pluginManagement {
    includeBuild("build-logic")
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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google\\.android.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "Swan"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")
include(":core:model")
include(":core:i18n")
include(":core:metadata")
include(":core:database")
include(":core:data")
include(":core:playback")
include(":feature:player")
include(":feature:library")
include(":feature:home")
include(":feature:stats")
include(":feature:settings")
include(":feature:lyrics")
include(":feature:widget")
include(":core:designsystem")
include(":extension:api")
include(":extension:decoder")
include(":baselineprofile")
