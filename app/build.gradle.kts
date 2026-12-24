import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Clave de firma fija: así cada APK nuevo se instala SOBRE el anterior sin perder los chats.
// (Es la clave de la app; no protege nada secreto. No la cambies o tendrás que desinstalar otra vez.)
val bitacoraKeystoreB64: String =
        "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"
val bitacoraKeystoreFile = layout.buildDirectory.file("bitacora-fixed.jks").get().asFile
bitacoraKeystoreFile.parentFile.mkdirs()
bitacoraKeystoreFile.writeBytes(Base64.getDecoder().decode(bitacoraKeystoreB64))

android {
    namespace = "com.bitacora.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.bitacora.nativa"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = bitacoraKeystoreFile
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
