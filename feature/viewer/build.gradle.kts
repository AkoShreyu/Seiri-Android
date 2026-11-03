plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.akoshreyu.seiri.viewer"
    compileSdk {
        version = release(37)
    }
    defaultConfig { minSdk = 35 }
    buildFeatures { compose = true }
    lint { abortOnError = true }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.telephoto.zoomable.coil3)
    implementation(libs.coil.compose)
}
