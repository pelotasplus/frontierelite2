import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(17)

    jvm()

    android {
        namespace = "dev.pelotasplus.frontier.ui"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { it.binaries.framework { baseName = "SharedUI"; isStatic = true } }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs { browser() }

    // Skiko-backed targets share the PixelImage uploader; Android has its own actual.
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("skia") {
                withJvm()
                group("ios") { withIos() }
                withWasmJs()
            }
        }
    }

    sourceSets {
        // The desktop and Android have Java's threads.
        val javaMain by creating { dependsOn(commonMain.get()) }
        jvmMain.get().dependsOn(javaMain)
        androidMain.get().dependsOn(javaMain)
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
            implementation(compose.uiTest)
            implementation(compose.desktop.currentOs)
        }
        commonMain.dependencies {
            api(projects.sharedLogic)

            // Deprecated accessors, but they map Material3's independent versioning
            // correctly; naming the artifacts directly fails to resolve on CMP 1.11.1.
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
        }
    }
}

apply(from = rootProject.file("gradle/original.gradle.kts"))
