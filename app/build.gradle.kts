import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.protobuf)
  id("com.mikepenz.aboutlibraries.plugin.android")
}

aboutLibraries { collect { configPath = file("../config") } }

androidComponents {
  beforeVariants { variant ->
    if (variant.buildType == "release") {
      variant.javaClass.methods
          .firstOrNull { it.name == "setEnableUnitTest" }
          ?.invoke(variant, true)
    }
  }
}

android {
  namespace = "io.github.sms2email.sms2email"
  compileSdk { version = release(37) }

  defaultConfig {
    // Own ID so SMS2Email+ installs next to the original SMS2Email app.
    applicationId = "io.github.sms2emailplus"
    // Android 10+: APK Signature Scheme v3 (signing key rotation) and TLS 1.3 by default.
    minSdk = 29
    targetSdk = 37
    // From 2.0.0 on, major x 10000 + minor x 100 + patch, so 2.0.0 is 20000. Releases before it
    // were 1.4.6-plus.N with versionCode 6300 + N, all lower, so updates still install.
    versionCode = 20001
    versionName = "2.0.1"
    base.archivesName = "SMS2Email-Plus-v" + versionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Release signing. The keystore and its passwords never live in this repo: set them in
  // ~/.gradle/gradle.properties or as environment variables (see README, "Release signing").
  // Without them, release builds are unsigned.
  val releaseStoreFile =
      providers.gradleProperty("sms2emailplus.storeFile")
          .orElse(providers.environmentVariable("SMS2EMAILPLUS_STORE_FILE"))
          .orNull
  signingConfigs {
    if (releaseStoreFile != null) {
      create("release") {
        storeFile = file(releaseStoreFile)
        storePassword =
            providers.gradleProperty("sms2emailplus.storePassword")
                .orElse(providers.environmentVariable("SMS2EMAILPLUS_STORE_PASSWORD"))
                .get()
        keyAlias =
            providers.gradleProperty("sms2emailplus.keyAlias")
                .orElse(providers.environmentVariable("SMS2EMAILPLUS_KEY_ALIAS"))
                .orElse("sms2emailplus")
                .get()
        // PKCS12 keystores use one password for the store and the key.
        keyPassword = storePassword
        // v1 (JAR) signing is only needed below Android 7; v2 signs the whole APK and v3
        // allows rotating the signing key later.
        enableV1Signing = false
        enableV2Signing = true
        enableV3Signing = true
      }
    }
  }

  buildTypes {
    release {
      if (releaseStoreFile != null) signingConfig = signingConfigs.getByName("release")
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(
          getDefaultProguardFile("proguard-android-optimize.txt"),
          "proguard-rules.pro",
      )
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_11 } }
  buildFeatures { compose = true }

  // Keep release/device builds small; add x86_64 only for local emulator testing with -Pemulator.
  splits {
    abi {
      isEnable = true
      reset()
      include("arm64-v8a")
      if (providers.gradleProperty("emulator").isPresent) include("x86_64")
      isUniversalApk = false
    }
  }

  testOptions { unitTests { isIncludeAndroidResources = true } }

  packaging {
    // With minSdk 28+ the build stores dex files uncompressed by default, which nearly triples
    // the APK. The APK is downloaded directly (not through Play), so keep them compressed.
    dex { useLegacyPackaging = true }
    resources {
      excludes += "META-INF/LICENSE.md"
      excludes += "META-INF/NOTICE.md"
    }
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }
}

protobuf {
  protoc { artifact = "com.google.protobuf:protoc:${libs.versions.protobufJavaLite.get()}" }
  generateProtoTasks {
    all().forEach { task -> task.builtins { register("java") { option("lite") } } }
  }
}

dependencies {
  implementation(project(":kit"))
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.datastore.proto)
  implementation(libs.protobuf.javalite)
  testImplementation(libs.junit)
  testImplementation(libs.org.json)
  testImplementation(libs.kotlinx.coroutines.test)
  implementation(libs.androidx.work.runtime)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.kotlinx.serialization.core)
  androidTestImplementation(libs.androidx.junit)
  implementation(libs.android.mail)
  implementation(libs.android.activation)
  implementation(libs.openpgp.api)
  implementation(libs.aboutlibraries.core)
  implementation(libs.aboutlibraries.compose.m3)
  implementation(libs.androidx.compose.material.icons.extended)
}
