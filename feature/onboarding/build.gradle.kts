plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.akoshreyu.seiri.onboarding"
    compileSdk {
        version = release(37)
    }
    defaultConfig { minSdk = 35 }
    buildFeatures { compose = true }
    lint { abortOnError = true }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(libs.androidx.activity.compose)
}
