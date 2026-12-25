import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    id("com.google.gms.google-services")
}

// Load Google Play Upload Keystore credentials strictly from root-level keystore.properties.
// Never hardcode passwords or fall back to debug signing for release builds.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.isFile) {
    FileInputStream(keystorePropertiesFile).use { input ->
        keystoreProperties.load(input)
    }
}

val releaseStoreFilePath = keystoreProperties.getProperty("storeFile")?.trim().orEmpty()
val releaseStorePassword = keystoreProperties.getProperty("storePassword")?.trim().orEmpty()
val releaseKeyAlias = keystoreProperties.getProperty("keyAlias")?.trim().orEmpty()
val releaseKeyPassword = keystoreProperties.getProperty("keyPassword")?.trim().orEmpty()
val resolvedReleaseStoreFile = releaseStoreFilePath
    .takeIf { it.isNotBlank() }
    ?.let { rootProject.file(it) }

val releaseSigningIssues = buildList {
    if (!keystorePropertiesFile.isFile) {
        add("Missing root-level keystore.properties file (expected at ${keystorePropertiesFile.path}).")
    } else {
        if (releaseStoreFilePath.isBlank()) {
            add("Missing 'storeFile' property in keystore.properties.")
        } else if (resolvedReleaseStoreFile == null || !resolvedReleaseStoreFile.isFile) {
            add("Keystore file not found at '${resolvedReleaseStoreFile?.path ?: releaseStoreFilePath}'.")
        } else if (resolvedReleaseStoreFile.name.equals("debug.keystore", ignoreCase = true)) {
            add("Production release signing must not use debug.keystore.")
        }
        if (releaseStorePassword.isBlank() || releaseStorePassword == "YOUR_LOCAL_PASSWORD") {
            add("Missing or placeholder 'storePassword' property in keystore.properties.")
        }
        if (releaseKeyAlias.isBlank()) {
            add("Missing 'keyAlias' property in keystore.properties.")
        } else if (releaseKeyAlias.equals("androiddebugkey", ignoreCase = true)) {
            add("Production release signing must not use 'androiddebugkey'.")
        }
        if (releaseKeyPassword.isBlank() || releaseKeyPassword == "YOUR_LOCAL_PASSWORD") {
            add("Missing or placeholder 'keyPassword' property in keystore.properties.")
        }
    }
}
val hasValidReleaseSigning = releaseSigningIssues.isEmpty()

val rootDebugKeystore = rootProject.file("debug.keystore")

android {
    namespace = "com.ajyra.amarhishab"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ajyra.amarhishab"
        minSdk = 26
        targetSdk = 36
        versionCode = 29
        versionName = "1.3.5"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            // Keep debug builds independent from production signing.
            // Preserve the existing project-root debug.keystore when present.
            if (rootDebugKeystore.isFile) {
                storeFile = rootDebugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            if (hasValidReleaseSigning && resolvedReleaseStoreFile != null) {
                storeFile = resolvedReleaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // Real production AdMob App ID (overridable via Gradle property `-PadmobAppId=ca-app-pub-...`).
            val releaseAdmobAppId = (project.findProperty("admobAppId") as? String)
                ?.takeIf { it.isNotBlank() }
                ?: "ca-app-pub-6208705517596475~3431483621"
            manifestPlaceholders["admobAppId"] = releaseAdmobAppId
            buildConfigField("String", "ADMOB_APP_ID", "\"$releaseAdmobAppId\"")
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            // Official Google AdMob test App ID for safe development and testing
            val debugAdmobAppId = "ca-app-pub-3940256099942544~3347511713"
            manifestPlaceholders["admobAppId"] = debugAdmobAppId
            buildConfigField("String", "ADMOB_APP_ID", "\"$debugAdmobAppId\"")
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        jvmToolchain(21)
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

gradle.taskGraph.whenReady {
    val invokesReleaseSigning = allTasks.any { task ->
        task.project == project && (
            task.name == "assembleRelease" ||
                task.name == "bundleRelease" ||
                task.name == "packageRelease" ||
                task.name == "packageReleaseBundle" ||
                task.name == "signReleaseBundle" ||
                task.name == "validateSigningRelease" ||
                task.name.startsWith("publishRelease")
            )
    }
    if (invokesReleaseSigning && !hasValidReleaseSigning) {
        throw GradleException(
            buildString {
                appendLine("Release signing is not configured. Refusing to fall back to debug signing.")
                releaseSigningIssues.forEach { issue ->
                    appendLine("  - $issue")
                }
                appendLine()
                appendLine("Configure your Google Play Upload Keystore locally:")
                appendLine("  1. Generate keystore/amar-hishab-upload.jks locally with keytool.")
                appendLine("  2. Copy keystore.properties.example to keystore.properties at the project root.")
                appendLine("  3. Set storeFile, storePassword, keyAlias, and keyPassword.")
                appendLine("  4. Keep keystore/ and keystore.properties out of Git.")
            }
        )
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.moshi)
    implementation(libs.moshi)
    implementation(libs.moshi.kotlin)
    ksp(libs.moshi.kotlin.codegen)

    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.firebase.bom))
    implementation("com.google.firebase:firebase-analytics")

    // Google AdMob Banner-Only + UMP Consent SDK
    implementation(libs.play.services.ads)
    implementation(libs.user.messaging.platform)

    // Google Play In-App Updates API
    implementation(libs.play.app.update)
    implementation(libs.play.app.update.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)
}
