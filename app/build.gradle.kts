plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Set by the release workflow only. Without them the release APK is left unsigned.
val releaseKeystore = providers.environmentVariable("RELEASE_KEYSTORE_FILE")
val releasePassword = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD")

android {
    namespace = "com.satriadinatar.jstmusic"

    defaultConfig {
        applicationId = "com.satriadinatar.jstmusic"
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        if (releaseKeystore.isPresent) {
            create("release") {
                storeFile = file(releaseKeystore.get())
                storePassword = releasePassword.get()
                keyAlias = "jstmusic"
                keyPassword = releasePassword.get()
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

dependencies {
    implementation(projects.core.innertube)
    implementation(projects.core.lyrics)
    implementation(projects.core.model)
    implementation(projects.core.ui)
    implementation(projects.data)
    implementation(projects.feature.collection)
    implementation(projects.feature.player)
    implementation(projects.feature.search)
    implementation(projects.playback)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.kotlinx.serialization.json)
}
