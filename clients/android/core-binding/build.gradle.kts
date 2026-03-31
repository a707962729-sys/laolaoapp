// core-binding — Rust core JNI binding stubs for Android.
// For the skeleton phase, this is a pure-Kotlin module with stub implementations.
// Real JNI integration (ZeroMQ + Rust core) will be added in the next phase.
//
// To enable real JNI:
//   1. Add Rust source to src/main/rust/src/lib.rs
//   2. Un-comment the cmake {} block in android { }
//   3. Run: ./build_rust.sh && ./gradlew assembleDebug

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.laolao.app.binding"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // ── JNI / CMake ──────────────────────────────────────────────────────────
    // Uncomment to enable real Rust JNI binding:
    //
    // buildFeatures { prefab = true }
    // externalNativeBuild {
    //     cmake {
    //         path = file("src/main/rust/CMakeLists.txt")
    //         version = "3.22.1"
    //     }
    // }
    // defaultConfig {
    //     ndk { abiFilters.addAll(listOf("arm64-v8a", "x86_64")) }
    // }
}

dependencies {
    // No dependency on :app — this is a library consumed by app
}
