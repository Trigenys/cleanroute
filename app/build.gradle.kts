plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.roborazzi)
}

// Pilot signing: a stable keystore is injected by CI through environment variables
// (see docs/deployment/pilot-signing.md). Without it the pilot build falls back to the
// debug key, which changes on every CI runner and forces a reinstall on devices.
val pilotKeystore = System.getenv("PILOT_KEYSTORE_PATH")
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
    ?.takeIf { it.isFile }
val pilotVersionCode = System.getenv("PILOT_VERSION_CODE")?.toIntOrNull()

android {
    namespace = "com.trigenys.cleanroute"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.trigenys.cleanroute"
        minSdk = 26
        targetSdk = 36
        versionCode = pilotVersionCode ?: 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (pilotKeystore != null) {
            create("pilot") {
                storeFile = pilotKeystore
                storePassword = System.getenv("PILOT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PILOT_KEY_ALIAS")
                keyPassword = System.getenv("PILOT_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        create("pilot") {
            initWith(getByName("release"))
            isDebuggable = true
            applicationIdSuffix = ".pilot"
            versionNameSuffix = "-pilot"
            signingConfig = signingConfigs.findByName("pilot") ?: signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    testImplementation(composeBom)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.tooling.preview)

    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.core)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.maplibre.compose)
    debugRuntimeOnly(libs.maplibre.runtime.vulkan.android)

    testImplementation(libs.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.jsprit.core)
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}
