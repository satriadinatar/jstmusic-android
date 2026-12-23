plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.satriadinatar.jstmusic.playback"
    defaultConfig.testInstrumentationRunner = "com.satriadinatar.jstmusic.playback.PlaybackTestRunner"
}

dependencies {
    api(projects.core.model)
    api(libs.okhttp)
    implementation(projects.core.queue)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.media3.common)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.session)

    testImplementation(projects.core.testing)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(projects.core.innertube)
    androidTestImplementation(projects.core.testing)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
