plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "dev.launcher.iconpacks"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
}

kotlin { jvmToolchain(21) }

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.kxml2) // real XmlPullParser for JVM tests (BSD licence)
}
