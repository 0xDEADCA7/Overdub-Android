plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "app.overdub.playback"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":words"))
    api(libs.media3.exoplayer)
    api(libs.media3.okhttp)
    implementation(libs.coroutines)
    implementation(libs.media3.transformer)
    testImplementation(libs.junit)
}
