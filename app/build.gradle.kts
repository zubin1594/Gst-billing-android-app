plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example.gstbilling"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.gstbilling.rkmxvp"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.10.88"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val defaultSyncUrl = (System.getenv("DEFAULT_SYNC_SERVER_URL") ?: "").trim().replace("\"", "\\\"")
        val defaultSyncWorkspace = (System.getenv("DEFAULT_SYNC_WORKSPACE_ID") ?: "").trim().replace("\"", "\\\"")
        buildConfigField("String", "DEFAULT_SYNC_SERVER_URL", "\"$defaultSyncUrl\"")
        buildConfigField("String", "DEFAULT_SYNC_WORKSPACE_ID", "\"$defaultSyncWorkspace\"")
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    // implementation(libs.androidx.material.icons.extended) // Replaced with lightweight ExtendedIconsSubset.kt to cut AAB size & build time
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
}
