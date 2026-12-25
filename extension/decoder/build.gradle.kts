plugins {
    alias(libs.plugins.swan.android.application)
}

android {
    namespace = "com.luchangcs.swan.decoder"
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "com.luchangcs.swan.decoder"
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        externalNativeBuild {
            ndkBuild { arguments += listOf("-j8") }
        }
    }

    externalNativeBuild {
        // FFmpeg itself is prebuilt by build_ffmpeg.sh into src/main/jni/ffmpeg/<abi>.
        ndkBuild { path = file("src/main/jni/Android.mk") }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation(projects.extension.api)
}
