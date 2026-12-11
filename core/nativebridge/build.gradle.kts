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
