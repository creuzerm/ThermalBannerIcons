import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.creuzerm.thermalbanner.icons"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "36.0.0"

    val propVersionCode = (project.findProperty("versionCode")?.toString()?.toIntOrNull())
        ?: System.getenv("VERSION_CODE")?.toIntOrNull()
        ?: 10000
    val propVersionName = (project.findProperty("versionName")?.toString()?.takeIf { it.isNotBlank() })
        ?: System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() }
        ?: "1.0.0"

    val releaseStorePath = (project.findProperty("RELEASE_STORE_FILE")?.toString())
        ?: System.getenv("RELEASE_STORE_FILE")
    val releaseStorePassword = (project.findProperty("RELEASE_STORE_PASSWORD")?.toString())
        ?: System.getenv("RELEASE_STORE_PASSWORD")
    val releaseKeyAlias = (project.findProperty("RELEASE_KEY_ALIAS")?.toString())
        ?: System.getenv("RELEASE_KEY_ALIAS")
    val releaseKeyPassword = (project.findProperty("RELEASE_KEY_PASSWORD")?.toString())
        ?: System.getenv("RELEASE_KEY_PASSWORD")

    val hasReleaseSigning = !releaseStorePath.isNullOrBlank() &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank() &&
        File(releaseStorePath).exists()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = File(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "com.creuzerm.thermalbanner.icons"
        minSdk = 26
        targetSdk = 34
        versionCode = propVersionCode
        versionName = propVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // Its own app ID, so a test build installs beside the released app and leaves its data alone.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true // IconPluginContract.AUTHORITY follows the app ID
    }

    androidResources {
        noCompress += "z"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Robolectric tests need the merged manifest (for the content provider) and resources.
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.16.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20261213")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core-ktx:1.7.0")
    testImplementation("androidx.test.ext:junit-ktx:1.3.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
