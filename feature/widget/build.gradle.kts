plugins {
    alias(libs.plugins.swan.android.feature)
}

android {
    namespace = "com.luchangcs.swan.feature.widget"
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.playback)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.palette)
    implementation(libs.coil.core)
}
