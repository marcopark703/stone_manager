import java.io.File
import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// v2.2.3 — permanent fixed signing key (never committed).
// CI (GitHub Actions) passes STONE_KEYSTORE_PATH + STONE_KEYSTORE_PASSWORD / STONE_KEY_ALIAS /
// STONE_KEY_PASSWORD from repository secrets; a base64 STONE_KEYSTORE_BASE64 is accepted too and
// decoded into build/keystore/. Without these variables (local dev, plain CI) the build falls back
// cleanly to the default debug keystore.
val stoneKeystorePath: String? = System.getenv("STONE_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val stoneKeystoreBase64: String? = System.getenv("STONE_KEYSTORE_BASE64")?.takeIf { it.isNotBlank() }
val stoneKeystorePassword: String? =
    System.getenv("STONE_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val stoneKeyAlias: String =
    System.getenv("STONE_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "stone"
val stoneKeyPassword: String? =
    System.getenv("STONE_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: stoneKeystorePassword

val fixedKeystoreFile: File? = run {
    stoneKeystorePath?.let { File(it) }?.takeIf { it.isFile }?.let { return@run it }
    if (stoneKeystoreBase64 != null) {
        val decoded = try {
            Base64.getMimeDecoder().decode(stoneKeystoreBase64)
        } catch (e: IllegalArgumentException) {
            null
        }
        if (decoded != null && decoded.isNotEmpty()) {
            val out = layout.buildDirectory.file("keystore/stone-fixed.jks").get().asFile
            out.parentFile.mkdirs()
            out.writeBytes(decoded)
            return@run out
        }
    }
    null
}

val hasFixedSigning: Boolean =
    fixedKeystoreFile != null && stoneKeystorePassword != null && stoneKeyPassword != null

android {
    namespace = "com.pantech.stonemanager"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pantech.stonemanager"
        minSdk = 29
        targetSdk = 36
        versionCode = 7
        versionName = "2.2.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasFixedSigning) {
            val keystore = requireNotNull(fixedKeystoreFile)
            val storePass = requireNotNull(stoneKeystorePassword)
            val keyPass = requireNotNull(stoneKeyPassword)
            create("fixed") {
                storeFile = keystore
                storePassword = storePass
                keyAlias = stoneKeyAlias
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasFixedSigning) {
                signingConfig = signingConfigs.getByName("fixed")
            }
        }
        debug {
            isMinifyEnabled = false
            if (hasFixedSigning) {
                signingConfig = signingConfigs.getByName("fixed")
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
        buildConfig = true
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
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material3.window.size)
    implementation(libs.androidx.material3.adaptive)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.ui.tooling)
}
