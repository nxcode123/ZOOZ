plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.nxc.zooz.core.testing"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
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
    implementation(project(":core:container"))
    implementation(libs.junit)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
