import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

val apiKeyProperties = Properties().apply {
    val apiFile = rootProject.file("apikeys.properties")
    if (apiFile.exists()) {
        apiFile.inputStream().use { load(it) }
    }
}

val localProps = Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
        localFile.inputStream().use { load(it) }
    }
}

fun resolveBundledSecret(key: String): String {
    val raw = apiKeyProperties.getProperty(key)
        ?: localProps.getProperty(key)
        ?: System.getenv(key)
        ?: ""
    val escaped = raw.trim()
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
    return "\"$escaped\""
}

// Release signing: read the keystore from the environment so CI can sign a release
// without the keystore ever being committed. Without RELEASE_KEYSTORE_FILE the
// release build stays unsigned and debug builds are unaffected.
val releaseKeystoreFile = System.getenv("RELEASE_KEYSTORE_FILE")
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
val hasReleaseKeystore = releaseKeystoreFile?.exists() == true

android {
    namespace = "com.localcine.player"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.localcine.player"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "BUNDLED_TMDB_API_KEY", resolveBundledSecret("TMDB_API_KEY"))
        buildConfigField("String", "BUNDLED_GEMINI_API_KEY", resolveBundledSecret("GEMINI_API_KEY"))
        buildConfigField("String", "BUNDLED_OPENSUBTITLES_API_KEY", resolveBundledSecret("OPENSUBTITLES_API_KEY"))
        buildConfigField("String", "BUNDLED_OPENSUBTITLES_USERNAME", resolveBundledSecret("OPENSUBTITLES_USERNAME"))
        buildConfigField("String", "BUNDLED_OPENSUBTITLES_PASSWORD", resolveBundledSecret("OPENSUBTITLES_PASSWORD"))
        buildConfigField("String", "BUNDLED_SUBDL_API_KEY", resolveBundledSecret("SUBDL_API_KEY"))
        buildConfigField("String", "BUNDLED_TRAKT_CLIENT_ID", resolveBundledSecret("TRAKT_CLIENT_ID"))
        buildConfigField("String", "BUNDLED_TRAKT_CLIENT_SECRET", resolveBundledSecret("TRAKT_CLIENT_SECRET"))
        buildConfigField("String", "BUNDLED_SKIP_PROVIDER_API_KEY", resolveBundledSecret("SKIP_PROVIDER_API_KEY"))
    }

    androidResources {
        localeFilters += listOf("en", "ar")
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = System.getenv("RELEASE_STORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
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
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/*.kotlin_module"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/LICENSE*"
            excludes += "/META-INF/NOTICE*"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.documentfile)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
}
