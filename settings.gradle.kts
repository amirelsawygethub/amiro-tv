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
rootProject.name = "amiro-tv"
include(":core")
// -PcoreOnly builds only the pure-Kotlin core (no Android SDK needed).
if (!providers.gradleProperty("coreOnly").isPresent) include(":app")
