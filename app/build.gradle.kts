plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.dariush.autofix"
    compileSdk = 35

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "app.dariush.autofix"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk {
            // The target Android device class is 64-bit ARM; omit unused x86 native payloads.
            abiFilters += listOf("arm64-v8a")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // Official sing-box v1.14.9 Android bindings, downloaded from the pinned CI build.
    implementation(files("libs/libbox.aar"))
    testImplementation("junit:junit:4.13.2")
    // Use a real JSON implementation in local JVM tests instead of Android's stubbed android.jar.
    testImplementation("org.json:json:20250517")
}
