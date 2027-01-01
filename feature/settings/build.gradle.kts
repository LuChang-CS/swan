plugins {
    alias(libs.plugins.swan.android.feature)
}

android {
    namespace = "com.luchangcs.swan.feature.settings"
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.playback)
    // Now Playing's settings are its own composable, shown here and on Now Playing.
    implementation(projects.feature.player)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.appcompat)
}
