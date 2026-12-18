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
        // GeckoView (Firefox-Engine) gibt es nur bei Mozilla
        maven("https://maven.mozilla.org/maven2/")
    }
}

rootProject.name = "DammBrowser"
include(":app")
