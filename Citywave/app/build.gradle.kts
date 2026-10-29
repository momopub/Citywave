import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val signingFile = rootProject.file("signing.properties")
val personalSigning = Properties().apply {
    if (signingFile.exists()) signingFile.inputStream().use { load(it) }
}

android {
    namespace = "com.fm.citywave"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.fm.citywave"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "3.0.0"
    }

    // strings.bin / catalog.bin 需要 openFd + mmap，不能被压缩。
    androidResources {
        noCompress += listOf("bin")
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (signingFile.exists()) {
            create("personal") {
                storeFile = rootProject.file(personalSigning.getProperty("storeFile"))
                storePassword = personalSigning.getProperty("storePassword")
                keyAlias = personalSigning.getProperty("keyAlias")
                keyPassword = personalSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(
                if (signingFile.exists()) "personal" else "debug"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
}
