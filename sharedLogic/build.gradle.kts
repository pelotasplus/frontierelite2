import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
}

// Files, rules, drawing, sound. Must NOT depend on Compose.
kotlin {
    // Must match :desktopApp, or the desktop run fails with UnsupportedClassVersionError.
    jvmToolchain(17)

    jvm()

    android {
        namespace = "dev.pelotasplus.frontier.logic"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    // No iosX64: CMP 1.11 does not publish for it, kept in step with :sharedUI.
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { it.binaries.framework { baseName = "SharedLogic"; isStatic = true } }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs { browser() }

    sourceSets {
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.kotlinx.serialization.json)
        }
    }
}

apply(from = rootProject.file("gradle/original.gradle.kts"))
