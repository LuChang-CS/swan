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
        versionCode = 18
        versionName = "0.16.0"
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

/**
 * The store changelogs (fastlane, one file per versionCode and language) as assets for the in-app changelog, with the
 * version name each versionCode was released as: [versions] plus the version being built.
 */
abstract class BundleChangelogs : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val metadata: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val versions: RegularFileProperty

    @get:Input
    abstract val currentCode: Property<Int>

    @get:Input
    abstract val currentName: Property<String>

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun bundle() {
        val out = output.get().asFile.resolve("changelogs")
        out.deleteRecursively()
        metadata.get().asFile.listFiles().orEmpty().filter { it.resolve("changelogs").isDirectory }.forEach { locale ->
            locale.resolve("changelogs").listFiles { f -> f.extension == "txt" }.orEmpty().forEach { it.copyTo(out.resolve("${locale.name}/${it.name}"), overwrite = true) }
        }
        val names = versions.get().asFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            .associate { it.substringBefore('=').trim().toInt() to it.substringAfter('=').trim() } + (currentCode.get() to currentName.get())
        out.resolve("versions.txt").writeText(names.toSortedMap().entries.joinToString("\n") { "${it.key}=${it.value}" })
    }
}

val bundleChangelogs = tasks.register<BundleChangelogs>("bundleChangelogs") {
    metadata = rootProject.layout.projectDirectory.dir("fastlane/metadata/android")
    versions = layout.projectDirectory.file("changelog-versions.txt")
    currentCode = android.defaultConfig.versionCode ?: 0
    currentName = android.defaultConfig.versionName.orEmpty()
    output = layout.buildDirectory.dir("generated/changelogs")
}

androidComponents {
    onVariants { variant -> variant.sources.assets?.addGeneratedSourceDirectory(bundleChangelogs, BundleChangelogs::output) }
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
