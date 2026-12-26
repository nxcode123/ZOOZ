import java.io.File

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
        println("Locating prebuilt Rust backend binaries...")
        val arm64Jni = jniArm64Dir.file("libzooz_backend.so").asFile
        val armv7Jni = jniArmv7Dir.file("libzooz_backend.so").asFile

        jniArm64Dir.asFile.mkdirs()
        jniArmv7Dir.asFile.mkdirs()

        fun findSo(targetDir: File, arch: String): File? {
            if (!targetDir.exists()) return null
            val direct = File(targetDir, "$arch/release/libzooz_backend.so")
            if (direct.exists()) return direct
            val buildDir = File(targetDir, "$arch/release/build")
            if (buildDir.exists()) {
                val found = buildDir.walkTopDown().find { it.name == "libzooz_backend.so" }
                if (found != null) return found
            }
            return null
        }

        val arm64So = findSo(workspaceTargetDir.asFile, "aarch64-linux-android")
            ?: findSo(crateDir.dir("target").asFile, "aarch64-linux-android")
        val armv7So = findSo(workspaceTargetDir.asFile, "armv7-linux-androideabi")
            ?: findSo(crateDir.dir("target").asFile, "armv7-linux-androideabi")

        if (arm64So != null && arm64So.exists()) {
            if (!arm64Jni.exists() || arm64So.lastModified() > arm64Jni.lastModified()) {
                arm64So.copyTo(arm64Jni, overwrite = true)
                println("Copied arm64-v8a libzooz_backend.so from ${arm64So.absolutePath}")
            } else {
                println("arm64-v8a libzooz_backend.so in jniLibs is up-to-date.")
            }
        }
        if (armv7So != null && armv7So.exists()) {
            if (!armv7Jni.exists() || armv7So.lastModified() > armv7Jni.lastModified()) {
                armv7So.copyTo(armv7Jni, overwrite = true)
                println("Copied armeabi-v7a libzooz_backend.so from ${armv7So.absolutePath}")
            } else {
                println("armeabi-v7a libzooz_backend.so in jniLibs is up-to-date.")
            }
        }

        check(arm64Jni.exists() || armv7Jni.exists()) {
            "libzooz_backend.so tidak ditemukan! Harap sediakan file .so di native/target atau src/main/jniLibs."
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
