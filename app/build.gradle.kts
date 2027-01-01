plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "id.dudi.liveaudio"
    compileSdk = 35
    defaultConfig { applicationId = "id.dudi.liveaudio"; minSdk = 26; targetSdk = 35; versionCode = 12; versionName = "1.2.0-ocr-preview" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // Bundled Latin OCR model: available offline immediately after install.
    implementation("com.google.mlkit:text-recognition:16.0.1")
}
