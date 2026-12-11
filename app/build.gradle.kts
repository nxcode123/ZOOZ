plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.nxc.zooz"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nxc.zooz"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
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
        }
        debug {
            isMinifyEnabled = false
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
        jniLibs {
            // useLegacyPackaging = true ensures executable native binaries (libproot.so, libbusybox.so)
            // are extracted to context.applicationInfo.nativeLibraryDir at install time for execve execution,
            // aligned to 16 KB page size boundaries when compiled with max-page-size=16384.
            useLegacyPackaging = true
            pickFirsts += listOf(
                "**/libproot.so",
                "**/load-libproot.so",
                "**/libbusybox.so",
                "**/libzooz_backend.so"
            )
            doNotStrip += listOf(
                "**/libzooz_backend.so"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:ui"))
    implementation(project(":core:nativebridge"))
    implementation(project(":core:container"))
    implementation(project(":feature:editor"))
    implementation(project(":feature:terminal"))
    implementation(project(":feature:gui"))
    implementation(project(":feature:wizard"))
    implementation(project(":feature:home"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:browser"))

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    debugImplementation("androidx.compose.ui:ui-tooling")
}

tasks.register("buildRustBackend") {
    val crateDir = project.layout.projectDirectory.dir("../native/crates/zooz-backend")
    val workspaceTargetDir = project.layout.projectDirectory.dir("../native/target")
    val jniArm64Dir = project.layout.projectDirectory.dir("../core/nativebridge/src/main/jniLibs/arm64-v8a")
    val jniArmv7Dir = project.layout.projectDirectory.dir("../core/nativebridge/src/main/jniLibs/armeabi-v7a")

    doLast {
        println("Checking Rust backend sources at: ${crateDir.asFile.absolutePath}")

        val targetArm64So = workspaceTargetDir.file("aarch64-linux-android/release/libzooz_backend.so").asFile
            .takeIf { it.exists() } ?: crateDir.file("target/aarch64-linux-android/release/libzooz_backend.so").asFile
        val targetArmv7So = workspaceTargetDir.file("armv7-linux-androideabi/release/libzooz_backend.so").asFile
            .takeIf { it.exists() } ?: crateDir.file("target/armv7-linux-androideabi/release/libzooz_backend.so").asFile

        val jniArm64So = jniArm64Dir.file("libzooz_backend.so").asFile
        val jniArmv7So = jniArmv7Dir.file("libzooz_backend.so").asFile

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