import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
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
    // Upstream versionCode x 100 + fork release, so 6301 = upstream 1.4.6 (63), plus.1.
    versionCode = 6301
    versionName = "1.4.6-plus.1"
    base.archivesName = "SMS2Email-Plus-v" + versionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  buildTypes {
    release {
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
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.datastore.proto)
  implementation(libs.protobuf.javalite)
  testImplementation(libs.junit)
  androidTestImplementation(libs.androidx.junit)
  implementation(libs.android.mail)
  implementation(libs.android.activation)
  implementation(libs.openpgp.api)
  implementation(libs.aboutlibraries.core)
  implementation(libs.aboutlibraries.compose.m3)
  implementation(libs.androidx.compose.material.icons.extended)
}
