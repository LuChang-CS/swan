plugins {
    alias(libs.plugins.swan.android.library)
    alias(libs.plugins.swan.room)
}

android {
    namespace = "com.luchangcs.swan.core.database"
    // The exported schemas, for the migration tests.
    sourceSets.getByName("test").assets.directories.add("$projectDir/schemas")
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
