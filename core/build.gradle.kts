plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    minSdk = 24

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // Optional ABI narrowing for a small installable build:
    //   gradle :app:assembleDebug -PamanAbi=arm64-v8a
    // The default (no property) keeps every ABI, which is what CI publishes.
    (project.findProperty("amanAbi") as String?)?.let { abi ->
      ndk { abiFilters += abi.split(",").map { it.trim() }.filter { it.isNotEmpty() } }
    }

  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
    aidl = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  packaging {
    jniLibs {
      useLegacyPackaging = false
      // sherpa-onnx بيجيب libonnxruntime.so للـx86 بس، والتطبيق عنده نسخته.
      // التطبيق ده للهواتف (arm64)، فبنشيل x86 من غير ما نلمس نسخة arm64.
      excludes += setOf("lib/x86/**", "lib/x86_64/**")
    }
  }
}

// The pyvo 1.7 detector ships as a plain .onnx file in assets/models/. Fail loudly at build time
// if it is missing, instead of shipping an APK whose detector silently reports "model not loaded".
val verifyPyvoModel by tasks.registering {
  val modelsDir = layout.projectDirectory.dir("src/main/assets/models")
  doLast {
    val dir = modelsDir.asFile
    val fp16 = File(dir, "pyvo17_fp16.onnx")
    val fp32 = File(dir, "pyvo17.onnx")
    if (!fp16.exists() && !fp32.exists()) {
      throw GradleException("pyvo model missing: expected app/src/main/assets/models/pyvo17_fp16.onnx")
    }
    val model = if (fp16.exists()) fp16 else fp32
    if (model.length() < 100_000L) {
      throw GradleException("${model.name} looks truncated (${model.length()} bytes)")
    }
    logger.lifecycle("Bundling pyvo model ${model.name} (${model.length()} bytes)")
  }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(verifyPyvoModel) }

dependencies {
    // sherpa-onnx مع onnxruntime مدمج جواه، عشان مايبقاش في نسختين من libonnxruntime.
    implementation(files("libs/sherpa-onnx-2.0.4-static-ort.aar"))

  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.graphics.path)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)

  implementation(libs.kotlinx.coroutines.android)
  implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
  implementation("com.google.firebase:firebase-messaging")
  implementation(libs.kotlinx.coroutines.core)
  // In-app ADB client: wireless-debugging pairing (SPAKE2 + TLS), ADB wire protocol, mDNS discovery.
  implementation(libs.libadb.android)
  implementation(libs.conscrypt.android)
  implementation(libs.sun.security.android)
  implementation(libs.onnxruntime.android)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  // Robolectric needs the desktop JNI of conscrypt, because the app ships conscrypt-android.
  testImplementation("org.conscrypt:conscrypt-openjdk-uber:2.5.2")
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
}
