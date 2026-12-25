import com.luchangcs.swan.buildlogic.SwanConfig
import com.luchangcs.swan.buildlogic.configureKotlin
import com.luchangcs.swan.buildlogic.lib
import com.luchangcs.swan.buildlogic.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.jvm")
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = SwanConfig.JAVA_VERSION
            targetCompatibility = SwanConfig.JAVA_VERSION
        }
        configureKotlin()
        dependencies {
            add("testImplementation", libs.lib("junit"))
            add("testImplementation", libs.lib("truth"))
        }
    }
}
