plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // Same version as Kotlin in the catalog; it writes the JSON code for @Serializable classes.
    kotlin("plugin.serialization") version "2.5.0"
}

kotlin {
    explicitApi()

    jvm()
    // Never linked here. They keep java.* out of commonMain, because the iPhone app uses the same code.
    linuxX64()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.coroutines.core)
            implementation(libs.datetime)
            // JSON, with the same accept-or-refuse rules as Zod in packages/core.
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
    }
}

// The golden vectors are read as files, so a changed file must run the tests again.
tasks.withType<Test>().configureEach {
    inputs.dir(layout.projectDirectory.dir("vektor"))
}
