import java.io.File
import java.io.FileInputStream
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
  if (keystorePropertiesFile.exists()) {
    FileInputStream(keystorePropertiesFile).use { load(it) }
  }
}

val signingStorePath = keystoreProperties.getProperty("storeFile")
  ?: System.getenv("SIGNING_STORE_FILE")
val signingStoreFile = signingStorePath?.takeIf { it.isNotBlank() }?.let { path ->
  val f = File(path)
  if (f.isAbsolute) f else rootProject.file(path)
}
val signingStorePassword = keystoreProperties.getProperty("storePassword")
  ?: System.getenv("SIGNING_STORE_PASSWORD")
val signingKeyAlias = keystoreProperties.getProperty("keyAlias")
  ?: System.getenv("SIGNING_KEY_ALIAS")
val signingKeyPassword = keystoreProperties.getProperty("keyPassword")
  ?: System.getenv("SIGNING_KEY_PASSWORD")

val hasReleaseSigning = signingStoreFile != null &&
  signingStoreFile.exists() &&
  !signingStorePassword.isNullOrBlank() &&
  !signingKeyAlias.isNullOrBlank() &&
  !signingKeyPassword.isNullOrBlank()

android {
  namespace = "com.ons.audioplayer"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.ons.audioplayer"
    minSdk = 26
    targetSdk = 36
    versionCode = 6
    versionName = "1.1.4"
  }

  signingConfigs {
    if (hasReleaseSigning) {
      create("release") {
        storeFile = signingStoreFile
        storePassword = signingStorePassword
        keyAlias = signingKeyAlias
        keyPassword = signingKeyPassword
      }
    }
  }

  buildTypes {
    debug {
      if (hasReleaseSigning) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
    release {
      isMinifyEnabled = false
      if (hasReleaseSigning) {
        signingConfig = signingConfigs.getByName("release")
      }
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.documentfile)

  // Architecture Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose & Material 3
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  debugImplementation(libs.androidx.compose.ui.tooling)

  // Media3 (ExoPlayer & MediaSession)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.session)
  implementation(libs.androidx.media3.common)

  // Images, Dynamic Colors & Preferences
  implementation(libs.coil.compose)
  implementation(libs.androidx.palette.ktx)
  implementation(libs.androidx.datastore.preferences)

  // Unit Tests
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented Tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)
}
