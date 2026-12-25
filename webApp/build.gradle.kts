import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// Nothing of game-data/ may come into the distribution; webpack.config.d serves it to the development server only.
kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("frontier")
        browser {
            commonWebpackConfig {
                outputFileName = "frontier.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        wasmJsMain {
            dependencies {
                implementation(projects.sharedUI)
                implementation(compose.runtime)
                implementation(compose.ui)
            }
        }
    }
}
