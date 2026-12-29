plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.ikrar.sulo.coba"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // The trial installs beside the real app and never touches its data.
        applicationId = "dev.ikrar.sulo.coba"
        minSdk = 26
        targetSdk = 36
        versionCode = 20_000
        versionName = "2.0.0-coba"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Trial only: signed with the debug key so speed can be measured on a release build.
            signingConfig = signingConfigs.getByName("debug")
        }
        // The real reading and signing in, against the practice server alone. Its address comes from the environment.
        create("latihan") {
            initWith(getByName("debug"))
            matchingFallbacks += "debug"
            applicationIdSuffix = ".latihan"
            for (site in listOf("SIKOLA", "NEOSIA", "NEOSIA_API", "SIPAKAMASE", "SULO_DATA")) {
                buildConfigField("String", site, "\"${providers.environmentVariable("SULO_UJI_$site").getOrElse("").trimEnd('/')}\"")
            }
        }
    }

    sourceSets {
        listOf("debug", "release").forEach { getByName(it).kotlin.srcDir("src/contoh/kotlin") }
        getByName("latihan").assets.srcDir(rootProject.file("../packages/core/src/calendar/data"))
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":shared"))
    "latihanImplementation"(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    // Passes what NEOSIA's own pages were told to Sulo, for that origin alone. The app of 1.2.0 has it too.
    implementation(libs.webkit)
    // Looks for something new while Sulo is closed. The app of 1.2.0 has it too.
    implementation(libs.work)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.coroutines.android)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.zxing.core)
}
