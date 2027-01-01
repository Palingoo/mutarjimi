import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val ksFile = rootProject.file("app/keystore.jks")
if (!ksFile.exists()) {
    val b64 = rootProject.file("app/keystore.b64").readText().trim()
    ksFile.writeBytes(Base64.getDecoder().decode(b64))
}

android {
    namespace = "com.moqaren.translator"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.moqaren.translator"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "1.1.5"
        ndk {
            if (project.hasProperty("emulatorTest")) {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
            } else {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
        }
    }

    signingConfigs {
        create("release") {
            storeFile = ksFile
            storePassword = "mutarjimi2027"
            keyAlias = "mutarjimi"
            keyPassword = "mutarjimi2027"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mediapipe:tasks-genai:0.10.27")
}
