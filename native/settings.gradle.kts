// Sulo 2.0.0: one Kotlin core (shared), a Compose app (android) and a SwiftUI app (ios, built by Xcode).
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
rootProject.name = "sulo-native"
include(":shared", ":android")
