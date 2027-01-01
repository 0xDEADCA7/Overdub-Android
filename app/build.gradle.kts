plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
}

android {
    namespace = "app.overdub"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.overdub"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "0.1.0"
    }

    compileOptions {
        // NewPipeExtractor пользуется Java, которой нет в старых версиях Android.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    coreLibraryDesugaring(libs.desugar)
    implementation(project(":playback"))
    implementation(project(":storage"))
    implementation(project(":translation"))
    implementation(project(":youtube"))
    implementation("bitrix.ui:bitrix-ui")
    implementation(libs.activity.compose)
    implementation(libs.coroutines)
    implementation(libs.lifecycle.compose)
    implementation(libs.media3.session)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.test)
    testImplementation(libs.robolectric)
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.test.manifest)
}
