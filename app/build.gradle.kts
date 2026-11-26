plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val focusKeystorePath = providers.environmentVariable("FOCUS_ANDROID_KEYSTORE").orNull
val focusKeystoreAlias = providers.environmentVariable("FOCUS_ANDROID_KEY_ALIAS").orNull
val focusStorePassword = providers.environmentVariable("FOCUS_ANDROID_STORE_PASSWORD").orNull
val focusKeyPassword = providers.environmentVariable("FOCUS_ANDROID_KEY_PASSWORD").orNull
val focusReleaseSigningConfigured = listOf(
    focusKeystorePath,
    focusKeystoreAlias,
    focusStorePassword
).all { !it.isNullOrBlank() }

android {
    namespace = "io.github.mustafashahriar.pomodorofocus"
    compileSdk = 34

    defaultConfig {
        applicationId = "io.github.mustafashahriar.pomodorofocus"
        minSdk = 29
        targetSdk = 34
        versionCode = 1003
        versionName = "0.1.3"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    if (focusReleaseSigningConfigured) {
        signingConfigs {
            create("zigRelease") {
                storeFile = rootProject.file(focusKeystorePath!!)
                storePassword = focusStorePassword
                keyAlias = focusKeystoreAlias
                keyPassword = focusKeyPassword?.takeIf { it.isNotBlank() } ?: focusStorePassword
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (focusReleaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("zigRelease")
            }
        }
    }
}

val verifyReleaseSigning = tasks.register("verifyReleaseSigning") {
    doLast {
        if (!focusReleaseSigningConfigured) {
            throw GradleException(
                "Release signing requires FOCUS_ANDROID_KEYSTORE, FOCUS_ANDROID_KEY_ALIAS, and FOCUS_ANDROID_STORE_PASSWORD."
            )
        }
        if (!rootProject.file(focusKeystorePath!!).isFile) {
            throw GradleException("FOCUS_ANDROID_KEYSTORE does not point to an existing keystore file.")
        }
    }
}

tasks.configureEach {
    if (name == "packageRelease") {
        dependsOn(verifyReleaseSigning)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
}
