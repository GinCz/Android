pluginManagement {
    repositories {
        providers.gradleProperty("googleMavenMirror").orNull?.let { mirror ->
            maven(mirror) {
                content { includeGroupByRegex("com\\.android(\\..*)?"); includeGroupByRegex("androidx(\\..*)?") }
            }
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        providers.gradleProperty("googleMavenMirror").orNull?.let { mirror ->
            maven(mirror) {
                content {
                    includeGroupByRegex("androidx(\\..*)?")
                    includeGroupByRegex("com\\.android(\\..*)?")
                }
            }
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "GIN-BusJam"
include(":app")
