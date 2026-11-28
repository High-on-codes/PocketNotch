plugins {
    id("com.android.application")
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

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
}
