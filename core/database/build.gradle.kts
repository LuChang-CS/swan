plugins {
    alias(libs.plugins.swan.android.library)
    alias(libs.plugins.swan.room)
}

android {
    namespace = "com.luchangcs.swan.core.database"
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
