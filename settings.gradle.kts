pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories { google(); mavenCentral() }
}
rootProject.name = "lifestyle-agent"
include(":core")
// The app module needs the Android SDK; :core builds and tests without it.
if (providers.gradleProperty("coreOnly").orNull != "true") include(":app")
