import com.android.build.api.dsl.ApplicationExtension
import com.luchangcs.swan.buildlogic.SwanConfig
import com.luchangcs.swan.buildlogic.configureAndroidCommon
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import java.io.File
import java.util.Properties

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        extensions.configure<ApplicationExtension> {
            configureAndroidCommon(this)
            defaultConfig.targetSdk = SwanConfig.TARGET_SDK
            configureReleaseSigning(this)
        }
    }

    /**
     * Signs release builds when a keystore.properties file exists (outside the repository):
     * `-Pswan.signing=<path>`, `$SWAN_SIGNING`, or `~/.swan-keys/keystore.properties`.
     * Without it release APKs stay unsigned, which is what F-Droid expects.
     */
    private fun Project.configureReleaseSigning(android: ApplicationExtension) {
        val path = (findProperty("swan.signing") as String?) ?: System.getenv("SWAN_SIGNING")
            ?: File(System.getProperty("user.home"), ".swan-keys/keystore.properties").path
        val file = File(path)
        if (!file.isFile) return
        val props = Properties().apply { file.inputStream().use(::load) }
        val config = android.signingConfigs.create("swanRelease") {
            storeFile = File(file.parentFile, props.getProperty("storeFile"))
            storePassword = props.getProperty("storePassword")
            keyAlias = props.getProperty("keyAlias")
            keyPassword = props.getProperty("keyPassword")
        }
        android.buildTypes.getByName("release").signingConfig = config
    }
}
