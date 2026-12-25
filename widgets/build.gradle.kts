plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "dev.launcher.widgets"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
}

kotlin { jvmToolchain(21) }

dependencies {
    api(libs.coroutines.android)
    implementation(libs.datastore.preferences)
    testImplementation(libs.junit)
}
