plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing comes from environment variables (set by CI from repository secrets).
// Without them, the release build falls back to the debug key so it still installs.
val releaseKeystore = System.getenv("POCKETNOTCH_KEYSTORE")
val hasReleaseKey = !releaseKeystore.isNullOrBlank() && file(releaseKeystore).exists()

android {
    namespace = "io.github.highoncodes.pocketnotch"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.highoncodes.pocketnotch"
        minSdk = 26
        targetSdk = 37
        versionCode = (System.getenv("POCKETNOTCH_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("POCKETNOTCH_VERSION_NAME") ?: "1.0.0"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(releaseKeystore!!)
                storePassword = System.getenv("POCKETNOTCH_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("POCKETNOTCH_KEY_ALIAS")
                keyPassword = System.getenv("POCKETNOTCH_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")

    // Companion app UI (the overlay itself stays on a hand-drawn View).
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
}
