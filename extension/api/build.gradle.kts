plugins {
    alias(libs.plugins.swan.android.library)
}

android {
    namespace = "com.luchangcs.swan.decoder.api"
    buildFeatures.aidl = true
}
