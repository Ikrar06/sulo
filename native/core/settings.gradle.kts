// Builds the core by itself, without the Android SDK: ./gradlew -p core jvmTest (from native/).
// When native/settings.gradle.kts includes ":core" later, this file is ignored.
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories { mavenCentral() }
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}
rootProject.name = "core"
