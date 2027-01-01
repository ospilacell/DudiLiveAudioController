plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

val releaseStorePath = System.getenv("DUDI_RELEASE_STORE_PATH")
val releaseStorePassword = System.getenv("DUDI_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = System.getenv("DUDI_RELEASE_KEY_ALIAS")
val releaseKeyPassword = System.getenv("DUDI_RELEASE_KEY_PASSWORD")
val hasReleaseSigning = listOf(releaseStorePath, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
    .all { !it.isNullOrBlank() }

android {
    namespace = "id.dudi.liveaudio"
    compileSdk = 35
    defaultConfig { applicationId = "id.dudi.liveaudio"; minSdk = 26; targetSdk = 35; versionCode = 13; versionName = "1.2.1-ocr-preview" }
    signingConfigs {
        create("release") {
            if ( hasReleaseSigning) {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // Bundled Latin OCR model: available offline immediately after install.
    implementation("com.google.mlkit:text-recognition:16.0.1")
}
