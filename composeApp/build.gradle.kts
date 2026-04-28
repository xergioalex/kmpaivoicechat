import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
    alias(libs.plugins.kotlinSerialization)
}

// Read OPENAI_API_KEY from a top-level `.env` file (git-ignored, see .env.example).
// Falls back to the OPENAI_API_KEY environment variable when running on CI.
val openAiApiKey: String = run {
    val envFile = rootProject.file(".env")
    val fromEnv: String? = if (envFile.exists()) {
        envFile.readLines()
            .map { it.trim() }
            .firstNotNullOfOrNull { line ->
                if (line.isEmpty() || line.startsWith("#")) return@firstNotNullOfOrNull null
                val idx = line.indexOf('=')
                if (idx <= 0) return@firstNotNullOfOrNull null
                val key = line.substring(0, idx).trim()
                if (key != "OPENAI_API_KEY") return@firstNotNullOfOrNull null
                line.substring(idx + 1).trim().trim('"', '\'')
            }
    } else null

    fromEnv
        ?: System.getenv("OPENAI_API_KEY")
        ?: ""
}

// Generate a tiny BuildKonfig-style Kotlin file in commonMain so every target can read the key
// from the same call site. The file is overwritten on every build, never checked into git.
val generatedConfigDir = layout.buildDirectory.dir("generated/buildconfig/commonMain/kotlin")
val generateBuildConfig by tasks.registering {
    val outDir = generatedConfigDir
    val key = openAiApiKey
    inputs.property("openAiApiKey", key)
    outputs.dir(outDir)
    doLast {
        val pkgDir = outDir.get().asFile.resolve("com/xergioalex/kmpaivoicechat/config")
        pkgDir.mkdirs()
        pkgDir.resolve("BuildConfig.kt").writeText(
            """
            package com.xergioalex.kmpaivoicechat.config

            // Generated at build time from the project-root `.env` file (or the OPENAI_API_KEY env var).
            // Do not edit by hand; do not commit a real key to source control.
            internal object BuildConfig {
                const val OPENAI_API_KEY: String = "$key"
            }
            """.trimIndent() + "\n"
        )
    }
}

kotlin {
    applyDefaultHierarchyTemplate()

    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            // FORK-RENAME (optional): the iOS framework name is referenced from
            // iosApp/iosApp/ContentView.swift via `import ComposeApp`. If you rename
            // here, also update the Swift import. Most forks keep "ComposeApp" — it
            // is an internal name no end user sees. See docs/FORK_CUSTOMIZATION.md.
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    jvm()

    js {
        browser()
        binaries.executable()
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        binaries.executable()
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generatedConfigDir)
        }
        androidMain.dependencies {
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.ktor.client.okhttp)
        }
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.materialIconsCore)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.kotlinx.coroutinesCore)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.serialization.json)
            implementation(libs.ktor.client.logging)
            implementation(libs.ktor.client.websockets)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutinesSwing)
            implementation(libs.ktor.client.cio)
        }
        jsMain.dependencies {
            implementation(libs.ktor.client.js)
        }
        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
        }
    }
}

tasks.withType(org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask::class).configureEach {
    dependsOn(generateBuildConfig)
}

android {
    // FORK-RENAME: namespace must match the Kotlin package; both change together when forking.
    // See docs/FORK_CUSTOMIZATION.md.
    namespace = "com.xergioalex.kmpaivoicechat"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        // FORK-RENAME: applicationId is the Play Store identity. NEVER change after publishing.
        // Pick the final value before your first Play upload. See docs/FORK_CUSTOMIZATION.md.
        applicationId = "com.xergioalex.kmpaivoicechat"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    debugImplementation(libs.compose.uiTooling)
}

compose.desktop {
    application {
        // FORK-RENAME: mainClass must match the Kotlin package of jvmMain/main.kt.
        // See docs/FORK_CUSTOMIZATION.md.
        mainClass = "com.xergioalex.kmpaivoicechat.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            // FORK-RENAME: packageName is the desktop installer identifier.
            packageName = "com.xergioalex.kmpaivoicechat"
            packageVersion = "1.0.0"
        }
    }
}
