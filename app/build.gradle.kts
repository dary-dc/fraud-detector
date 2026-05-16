plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.fraud.detector"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.fraud.detector"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Placeholder release config. Override the four properties below in
        // ~/.gradle/gradle.properties (or via -P) before shipping; the keystore
        // file is intentionally not committed.
        create("release") {
            val keystorePath = (findProperty("FRAUD_KEYSTORE") as String?)
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = findProperty("FRAUD_KEYSTORE_PASSWORD") as String?
                keyAlias = findProperty("FRAUD_KEY_ALIAS") as String?
                keyPassword = findProperty("FRAUD_KEY_PASSWORD") as String?
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Only attach the signing config if the keystore was actually
            // provided; otherwise leave unsigned so `assembleRelease` still
            // succeeds in CI without secrets.
            if ((findProperty("FRAUD_KEYSTORE") as String?) != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        // Needed so MainActivity can gate the debug-only Simulator route on
        // BuildConfig.DEBUG (AGP 8 turns this off by default).
        buildConfig = true
    }

    sourceSets {
        getByName("main").kotlin.srcDirs("src/main/kotlin")
        getByName("test").kotlin.srcDirs("src/test/kotlin")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.libphonenumber)

    implementation(libs.tflite)
    implementation(libs.tflite.support)
    implementation(libs.vosk.android)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
}
