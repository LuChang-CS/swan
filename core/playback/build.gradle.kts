plugins {
    alias(libs.plugins.swan.android.library)
    alias(libs.plugins.swan.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.luchangcs.swan.core.playback"
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.data)
    implementation(projects.extension.api)
    api(libs.media3.session)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.common.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
