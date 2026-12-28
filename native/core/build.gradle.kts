plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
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
        named("jvmTest") { languageSettings.optIn("dev.ikrar.sulo.core.token.PracticeOnly") }
    }
}

// The golden vectors are read as files, so a changed file must run the tests again.
tasks.withType<Test>().configureEach {
    inputs.dir(layout.projectDirectory.dir("vektor"))
}

// Against a practice Moodle on the home network, never the campus. Its address and accounts come from the
// environment. Apart from the normal tests, which pass without it.
val practiceTests = "**/practice/**"
val jvmTest = tasks.named<Test>("jvmTest") { exclude(practiceTests) }
tasks.register<Test>("practiceTest") {
    description = "Runs the core against the practice server named by SULO_UJI_SIKOLA."
    testClassesDirs = jvmTest.get().testClassesDirs
    classpath = jvmTest.get().classpath
    include(practiceTests)
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
}
