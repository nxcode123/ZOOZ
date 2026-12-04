Setiap sesi saya bisa menuliskan **sekitar 6 sampai 8 file sekaligus** dengan kode lengkap (tanpa dipotong atau diringkas) agar tetap rapi, mudah disalin, dan tidak terpotong batas output.

Untuk **Sesi 1 (Nomor 1–7)**, berikut kode lengkap file konfigurasi build dan manifest utama proyek **ZOOZ** (`com.nxc.zooz`):

---

### 1. `app/build.gradle.kts`

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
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

        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17", "-O2", "-Wall", "-Wextra")
            }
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            pickFirsts += listOf(
                "**/libproot.so",
                "**/load-libproot.so",
                "**/libbusybox.so"
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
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
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.9")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

```

---

### 2. `settings.gradle.kts`

```kotlin
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "zooz"
include(":app")

```

---

### 3. `gradle.properties`

```properties
org.gradle.jvmargs=-Xmx4096m -Dfile.encoding=UTF-8
org.gradle.parallel=true
org.gradle.caching=true
org.gradle.configuration-cache=true

android.useAndroidX=true
android.nonTransitiveRClass=true
kotlin.code.style=official

```

---

### 4. `app/proguard-rules.pro`

```proguard
-keep class com.nxc.zooz.data.nativebridge.NativePtyBridge {
    public <methods>;
    native <methods>;
}

-keepclasseswithmembernames class * {
    native <methods>;
}

-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**

```

---

### 5. `app/src/main/AndroidManifest.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />
    <uses-permission
        android:name="android.permission.READ_EXTERNAL_STORAGE"
        android:maxSdkVersion="32" />
    <uses-permission
        android:name="android.permission.READ_MEDIA_IMAGES"
        tools:ignore="PhotoAndVideoPolicy" />
    <uses-permission
        android:name="android.permission.READ_MEDIA_VIDEO"
        tools:ignore="PhotoAndVideoPolicy" />
    <uses-permission
        android:name="android.permission.READ_MEDIA_AUDIO" />

    <application
        android:name=".ZoozApp"
        android:allowBackup="false"
        android:extractNativeLibs="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/Theme.Material3.Dark.NoActionBar"
        tools:targetApi="35">

        <activity
            android:name=".MainActivity"
            android:configChanges="orientation|screenSize|screenLayout|keyboardHidden|uiMode"
            android:exported="true"
            android:launchMode="singleTask"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <service
            android:name=".service.ZoozSessionService"
            android:enabled="true"
            android:exported="false"
            android:foregroundServiceType="specialUse">
            <property
                android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
                android:value="Linux PRoot terminal sessions and rootfs extraction" />
        </service>
    </application>

</manifest>

```

---

### 6. `app/src/main/res/values/strings.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">ZOOZ</string>
    <string name="wizard_title">ZOOZ OS Installer</string>
    <string name="settings_title">Pengaturan ZOOZ</string>

    <string name="fgs_channel_name">ZOOZ Terminal Session</string>
    <string name="fgs_channel_description">Menjaga proses PRoot Linux &amp; instalasi rootfs tetap berjalan</string>
    <string name="fgs_default_title">ZOOZ Terminal</string>
    <string name="fgs_default_content">Sesi Linux PRoot aktif</string>
    <string name="fgs_action_stop">Hentikan</string>

    <string name="action_back">Kembali</string>
    <string name="action_next">Lanjut</string>
    <string name="action_install_now">Pasang Sekarang</string>
    <string name="action_retry_install">Ulangi Instalasi</string>
    <string name="action_safe_mode_no_seccomp">Mode Aman (No Seccomp)</string>
    <string name="action_open_terminal">Buka Terminal</string>
    <string name="action_save">Simpan</string>
    <string name="action_cancel">Batal</string>
    <string name="action_confirm">Konfirmasi</string>
    <string name="action_delete">Hapus</string>
    <string name="action_restore">Restore</string>
    <string name="action_create_backup">Buat Backup</string>
    <string name="action_reset_rootfs">Reset Rootfs</string>
    <string name="action_send">Kirim</string>

    <string name="terminal_input_hint">Ketik perintah Linux...</string>
    <string name="terminal_copied">Teks disalin</string>
    <string name="terminal_new_session">+ Sesi</string>
    <string name="terminal_menu">Menu</string>
</resources>

```

---

### 7. `app/src/main/cpp/CMakeLists.txt`

```cmake
cmake_minimum_required(VERSION 3.22.1)
project("zooz_pty")

add_library(
    zooz_pty
    SHARED
    pty_bridge.cpp
    pty_control.cpp
    fd_io.cpp
)

target_include_directories(
    zooz_pty
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

find_library(
    log-lib
    log
)

target_link_libraries(
    zooz_pty
    ${log-lib}
)

```