import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

// How long a pass takes, on the desktop and in a browser. No other module depends on this one, and no build for others has it.
kotlin {
    jvmToolchain(17)

    jvm()

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("measure")
        browser { commonWebpackConfig { outputFileName = "measure.js" } }
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.sharedLogic)
        }
    }
}

tasks.register<JavaExec>("measure") {
    val main = kotlin.jvm().compilations["main"]
    classpath(main.output.allOutputs, main.runtimeDependencyFiles)
    mainClass.set("dev.pelotasplus.frontier.measure.MainKt")
}

// All of it in one folder, to be made into Android's code.
tasks.register<Sync>("jars") {
    from(tasks.named("jvmJar"), kotlin.jvm().compilations["main"].runtimeDependencyFiles)
    into(layout.buildDirectory.dir("jars"))
}
