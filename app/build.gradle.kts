plugins {
    alias(libs.plugins.android)
    alias(libs.plugins.compose)
    alias(libs.plugins.serialization)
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
        versionCode = 1
        versionName = "0.0.1"
    }

    compileOptions {
        // NewPipeExtractor пользуется Java, которой нет в старых версиях Android.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar)
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.coroutines)
    implementation(libs.extractor)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.media3.exoplayer)
    implementation(libs.okhttp)
    implementation(libs.protobuf)
    testImplementation(libs.junit)
}

tasks.withType<Test>().configureEach {
    // Ссылка для проверки на настоящих YouTube и Яндексе: ./gradlew test -Plive=https://youtu.be/...
    providers.gradleProperty("live").orNull?.let { systemProperty("live", it) }
    testLogging { showStandardStreams = true }
}
