plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

import java.io.FileInputStream
import java.util.Properties

android {
    namespace = "com.isotjs.todosian"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.isotjs.todosian"
        minSdk = 30
        targetSdk = 37
        versionCode = 10
        versionName = "2.2"
        // Commit the APK was built from, shown under Settings → About (empty for release builds).
        buildConfigField("String", "BUILD_COMMIT", "\"\"")
    }

    val keystoreProperties = Properties().apply {
        val propsFile = rootProject.file("keystore.properties")
        if (propsFile.exists()) {
            FileInputStream(propsFile).use { load(it) }
        }
    }
    fun signingValue(key: String): String? = System.getenv(key) ?: keystoreProperties.getProperty(key)

    signingConfigs {
        // Fixed debug key for this fork, so APKs from CI (GitHub release "develop-latest") install
        // as updates over each other. Debug keys are not secret; never use this key for releases.
        val forkDebugKeystore = file("fork-debug.keystore")
        if (forkDebugKeystore.exists()) {
            getByName("debug") {
                storeFile = forkDebugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }

        val storeFilePath = signingValue("TODOSIAN_RELEASE_STORE_FILE")
        val storePassword = signingValue("TODOSIAN_RELEASE_STORE_PASSWORD")
        val keyAlias = signingValue("TODOSIAN_RELEASE_KEY_ALIAS")
        val keyPassword = signingValue("TODOSIAN_RELEASE_KEY_PASSWORD")

        val storeFile = storeFilePath?.let { rootProject.file(it) }
        if (storeFile != null && storeFile.exists() && storePassword != null && keyAlias != null && keyPassword != null) {
            create("release") {
                this.storeFile = storeFile
                this.storePassword = storePassword
                this.keyAlias = keyAlias
                this.keyPassword = keyPassword

                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        getByName("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // CI sets GITHUB_SHA; the short form matches the name of the develop-latest APK.
            val commit = providers.environmentVariable("GITHUB_SHA").orNull?.take(7).orEmpty()
            buildConfigField("String", "BUILD_COMMIT", "\"$commit\"")
        }
        // The APK for the phone (GitHub release "develop-latest"): optimized like a release, but with
        // the debug build's app id and key, so it installs over it and keeps folders and settings.
        create("preview") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-preview"
            val commit = providers.environmentVariable("GITHUB_SHA").orNull?.take(7).orEmpty()
            buildConfigField("String", "BUILD_COMMIT", "\"$commit\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

android.sourceSets {
    getByName("debug") {
        res.directories += "src/debug/res"
    }
    // Same app name as the debug build it replaces on the phone.
    getByName("preview") {
        res.directories += "src/debug/res"
    }
}

dependencies {
    implementation(libs.google.material)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.glance.appwidget)
    // Note preview: Markdown renderer (Apache-2.0) with Coil for images from the vault; no network module.
    implementation(libs.mikepenz.markdown.m3)
    implementation(libs.mikepenz.markdown.coil3)
    // Gemini Nano on the device (AICore) for the optional AI cleanup of task text.
    implementation(libs.google.mlkit.genai.prompt)
    implementation(libs.google.mlkit.genai.rewriting)
    implementation(libs.kotlinx.coroutines.guava)
    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.squareup.leakcanary.android)
}

tasks.register("updateChangelogJson") {
    val vCode = android.defaultConfig.versionCode
    val vName = android.defaultConfig.versionName
    doLast {
        val jsonFile = file("src/main/assets/changelog.json")
        if (jsonFile.exists() && vCode != null && vName != null) {
            val content = jsonFile.readText()
            val updated = content
                .replace(Regex("\"versionCode\":\\s*\\d+"), "\"versionCode\": $vCode")
                .replace(Regex("\"versionName\":\\s*\"[^\"]*\""), "\"versionName\": \"$vName\"")
            if (content != updated) {
                jsonFile.writeText(updated)
            }
        }
    }
}

tasks.named("preBuild") {
    dependsOn("updateChangelogJson")
}
