import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

/**
 * Optional prebuilt emulator core.
 *
 * The runtime core is a separate native project (see libs/README.md). To package
 * it, either drop `libgow3_upstream.so` into `app/src/main/jniLibs/<abi>/` or
 * point Gradle at a directory that already holds the per-ABI folders:
 *
 *   ./gradlew assembleDebug -Pgow3CoreJniLibs=/path/to/core/jniLibs
 *
 * Nothing in this module depends on it, so the APK always builds.
 */
val extraJniLibs: String? = providers.gradleProperty("gow3CoreJniLibs").orNull

android {
    namespace = "com.gow3.nexus"
    compileSdk = 35

    // Pinned so a runner with a different NDK preinstalled cannot change results.
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "com.gow3.nexus"
        minSdk = 28
        targetSdk = 35
        versionCode = 3000001
        versionName = "3.0.1-nexus"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        // `ndk { }` belongs inside `defaultConfig`. At the `android { }` level the
        // DSL has no such block, which is an unresolved-reference script error.
        //
        // The upstream emulator core is arm64; x86_64 is kept so the launcher and
        // its shim also run in an emulator.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }

        externalNativeBuild {
            cmake {
                // Keep the C++ runtime shared: the optional upstream core is a
                // separate .so and must agree on the same STL.
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1+"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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
        // Extracts the .so on install so the shim can be hot-swapped on device.
        // This already emits android:extractNativeLibs="true", so the debug
        // manifest overlay must NOT set it again (manifest merger conflict).
        jniLibs.useLegacyPackaging = true
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/DEPENDENCIES",
        )
    }

    sourceSets.named("main") {
        jniLibs.srcDir("src/main/jniLibs")
        if (extraJniLibs != null) jniLibs.srcDir(extraJniLibs)
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.animation)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)
}