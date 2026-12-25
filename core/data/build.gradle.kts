plugins {
    alias(libs.plugins.swan.android.library)
    alias(libs.plugins.swan.hilt)
}

android {
    namespace = "com.luchangcs.swan.core.data"
}

dependencies {
    api(projects.core.model)
    api(projects.core.i18n)
    api(projects.core.metadata)
    implementation(projects.core.database)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.core)
    implementation(libs.room.ktx)
    testImplementation(libs.icu4j)
}
