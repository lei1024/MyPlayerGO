plugins {
    id("com.android.application") version "8.12.0"
    id("org.jetbrains.kotlin.android") version "2.2.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.0"
}
android {
    namespace = "lei.myplayergo"
    compileSdk = 36
    defaultConfig {
        applicationId = "lei.myplayergo.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 200
        versionName = "0.2.0-android"
        ndk { abiFilters += "arm64-v8a" }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
    buildFeatures { compose = true; buildConfig = true }
    val keyPath = System.getenv("ANDROID_KEYSTORE_PATH")
    signingConfigs {
        if (!keyPath.isNullOrBlank()) create("release") {
            storeFile = file(keyPath)
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            enableV1Signing = true
            enableV2Signing = true
        }
    }
    buildTypes { release {
        if (!keyPath.isNullOrBlank()) signingConfig = signingConfigs.getByName("release")
        isMinifyEnabled = false
    } }
    packaging { jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/libopenlist.so" }; resources.excludes += setOf("META-INF/LICENSE*","META-INF/NOTICE*","META-INF/DEPENDENCIES") }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.07.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.core:core-ktx:1.16.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
