plugins {
    alias(libs.plugins.swan.android.application)
    alias(libs.plugins.swan.android.compose)
    alias(libs.plugins.swan.hilt)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.luchangcs.swan"

    defaultConfig {
        applicationId = "com.luchangcs.swan"
        versionCode = 11
        versionName = "0.11.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        generateLocaleConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.i18n)
    implementation(projects.core.designsystem)
    implementation(projects.core.data)
    implementation(projects.core.playback)
    implementation(projects.feature.player)
    implementation(projects.feature.library)
    implementation(projects.feature.home)
    implementation(projects.feature.stats)
    implementation(projects.feature.settings)
    implementation(projects.feature.lyrics)
    implementation(projects.feature.widget)
    implementation(libs.coil.core)
    implementation(libs.coil.compose)
    implementation(libs.media3.session)
    // Installs the bundled baseline profile on devices without Play's cloud profiles (F-Droid, sideloading).
    implementation(libs.androidx.profileinstaller)
    baselineProfile(projects.baselineprofile)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.palette)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
}
