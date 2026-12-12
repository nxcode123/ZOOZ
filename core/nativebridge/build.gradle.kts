plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.nxc.zooz.core.nativebridge"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("src/main/keepRules/rules.keep")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation("androidx.annotation:annotation:1.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}

tasks.register("buildRustBackend") {
    val crateDir = project.layout.projectDirectory.dir("../../native/crates/zooz-backend")
    val workspaceTargetDir = project.layout.projectDirectory.dir("../../native/target")
    val jniArm64Dir = project.layout.projectDirectory.dir("src/main/jniLibs/arm64-v8a")
    val jniArmv7Dir = project.layout.projectDirectory.dir("src/main/jniLibs/armeabi-v7a")

    inputs.dir(crateDir)
    outputs.dir(jniArm64Dir)
    outputs.dir(jniArmv7Dir)
    outputs.upToDateWhen { false }

    doLast {
        println("Executing Rust backend build check at: ${crateDir.asFile.absolutePath}")

        val cargoCmd = System.getenv("CARGO") ?: "cargo"
        try {
            val process = ProcessBuilder(cargoCmd, "ndk", "-t", "arm64-v8a", "-t", "armeabi-v7a", "-o", "../../../core/nativebridge/src/main/jniLibs", "build", "--release")
                .directory(crateDir.asFile)
                .redirectErrorStream(true)
                .start()

            val output = process.inputStream.bufferedReader().readText()
            val exitCode = process.waitFor()
            if (output.isNotBlank()) {
                println(output)
            }
            if (exitCode == 0) {
                println("cargo ndk executed successfully.")
            } else {
                println("cargo ndk exited with code $exitCode. Falling back to target directory copy.")
            }
        } catch (e: Exception) {
            println("cargo ndk execution skipped or unavailable (${e.message}). Copying compiled binaries from target directory.")
        }

        val targetArm64So = workspaceTargetDir.file("aarch64-linux-android/release/libzooz_backend.so").asFile
            .takeIf { it.exists() } ?: crateDir.file("target/aarch64-linux-android/release/libzooz_backend.so").asFile
        val targetArmv7So = workspaceTargetDir.file("armv7-linux-androideabi/release/libzooz_backend.so").asFile
            .takeIf { it.exists() } ?: crateDir.file("target/armv7-linux-androideabi/release/libzooz_backend.so").asFile

        val jniArm64So = jniArm64Dir.file("libzooz_backend.so").asFile
        val jniArmv7So = jniArmv7Dir.file("libzooz_backend.so").asFile

        jniArm64Dir.asFile.mkdirs()
        jniArmv7Dir.asFile.mkdirs()

        if (targetArm64So.exists()) {
            targetArm64So.copyTo(jniArm64So, overwrite = true)
            println("Copied arm64-v8a libzooz_backend.so to jniLibs")
        }
        if (targetArmv7So.exists()) {
            targetArmv7So.copyTo(jniArmv7So, overwrite = true)
            println("Copied armeabi-v7a libzooz_backend.so to jniLibs")
        }

        check(jniArm64So.exists() || jniArmv7So.exists()) {
            "libzooz_backend.so tidak ditemukan di jniLibs! Kompilasi Rust backend dengan cargo-ndk atau sertakan file .so di src/main/jniLibs."
        }
    }
}

tasks.named("preBuild") {
    dependsOn("buildRustBackend")
}

tasks.configureEach {
    if (name.startsWith("merge") && name.endsWith("JniLibFolders")) {
        dependsOn("buildRustBackend")
    }
}
