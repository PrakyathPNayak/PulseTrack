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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PulseTrack"

include(
    ":app",
    ":core:model",
    ":core:designsystem",
    ":core:database",
    ":core:biometrics",
    ":core:sensors",
    ":feature:dashboard",
    ":feature:tracking",
    ":feature:hydration",
    ":feature:utility",
    ":feature:widgets",
    ":feature:nutrition",
)
