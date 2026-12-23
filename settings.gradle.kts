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
rootProject.name = "PathFinder"
include(":app")
// Performance: startup and frame timing on the play release build, and the on-device engine (not run on CI).
include(":benchmark", ":microbenchmark")
