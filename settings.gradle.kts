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
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "zooz"
include(":app")
include(":core:common")
include(":core:ui")
include(":core:nativebridge")
include(":core:container")
include(":core:testing")
include(":feature:editor")
include(":feature:terminal")
include(":feature:gui")
include(":feature:wizard")
include(":feature:home")
include(":feature:settings")
include(":feature:browser")
