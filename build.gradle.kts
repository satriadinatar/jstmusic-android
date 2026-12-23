import com.android.build.api.dsl.CommonExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

val compileSdkVersion = libs.versions.compileSdk.get().toInt()
val compileSdkMinorVersion = libs.versions.compileSdkMinor.get().toInt()
val minSdkVersion = libs.versions.minSdk.get().toInt()

// Settings shared by every module; module build files only hold what differs.
subprojects {
    fun configureAndroid() {
        extensions.configure<CommonExtension> {
            compileSdk {
                version = release(compileSdkVersion) { minorApiLevel = compileSdkMinorVersion }
            }
            defaultConfig.minSdk = minSdkVersion
            defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            compileOptions.sourceCompatibility = JavaVersion.VERSION_17
            compileOptions.targetCompatibility = JavaVersion.VERSION_17
            lint.warningsAsErrors = true
            lint.abortOnError = true
            // Upgrades are deliberate; a new release elsewhere must not break CI.
            lint.disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
        }
    }
    plugins.withId("com.android.application") { configureAndroid() }
    plugins.withId("com.android.library") { configureAndroid() }
    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
    }
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
            allWarningsAsErrors = true
        }
    }
}
