plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(projects.core.model)

    testImplementation(libs.junit)
}
