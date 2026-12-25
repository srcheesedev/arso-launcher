plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "dev.launcher.core"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
}

kotlin { jvmToolchain(21) }

dependencies {
    api(libs.coroutines.android)
    api(project(":iconpacks"))
    implementation(libs.core.ktx)
    implementation(libs.datastore.preferences)
    testImplementation(libs.junit)
}
