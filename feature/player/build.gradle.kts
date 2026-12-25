plugins {
    alias(libs.plugins.swan.android.feature)
}

android {
    namespace = "com.luchangcs.swan.feature.player"
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.playback)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.reorderable)
    implementation(libs.androidx.palette)
}
