plugins {
    alias(libs.plugins.swan.android.library)
    alias(libs.plugins.swan.android.compose)
}

android {
    namespace = "com.luchangcs.swan.core.designsystem"
}

dependencies {
    api(libs.compose.material3)
    api(libs.compose.material.icons.extended)
    api(libs.compose.animation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.palette)
}
