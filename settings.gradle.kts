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
        maven("https://jitpack.io")
    }
}

rootProject.name = "AntennaLab"

include(":app")
include(":core:domain")
include(":core:protocol-sark100")
include(":device:api")
include(":device:sark100")
include(":device:simulator")
include(":feature:diagnostics")
include(":feature:updater")
