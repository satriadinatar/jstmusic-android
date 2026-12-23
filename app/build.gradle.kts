plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.satriadinatar.jstmusic"

    defaultConfig {
        applicationId = "com.satriadinatar.jstmusic"
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

dependencies {
    implementation(projects.core.innertube)
    implementation(projects.core.model)
    implementation(projects.core.testing)
    implementation(projects.core.ui)
    implementation(projects.data)
    implementation(projects.feature.collection)
    implementation(projects.feature.player)
    implementation(projects.feature.search)
    implementation(projects.playback)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.coil.network.okhttp)
}
