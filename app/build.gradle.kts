plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.tillmark.app"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.tillmark.app"
        minSdk = 28
        targetSdk = 36
        versionCode = 6
        versionName = "1.5.0"
        // Phones. The text reader ships native code for each kind of processor.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // With this key, which is kept outside the repository, a build can update the app already on a phone.
    // Without it, Android's own test key is used. Neither is for the Play Store.
    val sharedKey = file("debug.keystore")
    if (sharedKey.exists()) {
        signingConfigs.getByName("debug") {
            storeFile = sharedKey
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Compressed code makes the download about half the size.
    packaging.jniLibs.useLegacyPackaging = true
    packaging.dex.useLegacyPackaging = true

    buildFeatures {
        compose = true
    }

    testOptions.unitTests.isIncludeAndroidResources = true
    // Room and Compose keep state for the life of a process, so each screen test class gets its own.
    testOptions.unitTests.all { it.setForkEvery(1); it.maxParallelForks = 2 }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.navigation.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.work)
    implementation(libs.biometric.compose)
    implementation(libs.mlkit.text)
    implementation(libs.anthropic)
    // The Claude library brings an older one than the app's Kotlin.
    implementation(libs.kotlin.reflect)
    ksp(libs.room.compiler)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.work.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
}
