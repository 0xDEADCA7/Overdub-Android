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
        versionName = "0.2.0"
        // 1.2.3 становится числом 10203: Android сравнивает версии по нему.
        versionCode = versionName!!.split(".").fold(0) { code, part -> code * 100 + part.toInt() }
    }
    buildFeatures.buildConfig = true

    // Ключ для релизов в проекте не лежит. Без него релиз собирается неподписанным.
    val key = providers.environmentVariable("OVERDUB_KEY").orNull
    if (key != null) {
        signingConfigs.create("release") {
            storeFile = file(key)
            storePassword = providers.environmentVariable("OVERDUB_KEY_PASSWORD").get()
            keyAlias = "overdub"
            keyPassword = storePassword
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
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
    implementation(project(":words"))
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
