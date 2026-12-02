import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.aisalt.meter"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aisalt.meter"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "0.4.1"
        // ONNX Runtime ships native code per ABI (~20 MB each); current phones are arm64.
        ndk {
            // Phones are arm64; pass -Pabis=x86_64 to build for an emulator on an Intel Mac.
            abiFilters += ((project.findProperty("abis") as String?) ?: "arm64-v8a").split(",")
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
    // The bundled ONNX model is copied out once; storing it uncompressed avoids inflating 99 MB.
    androidResources {
        noCompress += "onnx"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-core")
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.nordic.ble.ktx)
    implementation(libs.onnxruntime.android)

    testImplementation(libs.junit)
}

// Depth Anything V2 Small (Apache-2.0, 99 MB) is bundled in the APK but not kept in git
// (GitHub's 100 MB file limit). It is downloaded once into assets and checked by SHA-256.
// Build without it: -PskipDepthModel (the app then falls back to the 8x8 ToF method).
val depthModelFile = layout.projectDirectory.file("src/main/assets/depth/model.onnx").asFile
val fetchDepthModel by tasks.registering {
    description = "Downloads the bundled depth model into assets if it is missing"
    onlyIf { !depthModelFile.exists() && !project.hasProperty("skipDepthModel") }
    doLast {
        val url = "https://huggingface.co/onnx-community/depth-anything-v2-small/resolve/main/onnx/model.onnx"
        val expected = "afb6a5c28f3b6bf1618c6e43f02073ef9dfdc70e937502d51603e57b0a1df10c"
        val tmp = File(depthModelFile.parentFile, "model.onnx.part")
        tmp.parentFile.mkdirs()
        logger.lifecycle("Downloading depth model from $url")
        URI(url).toURL().openStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
        val digest = MessageDigest.getInstance("SHA-256")
        tmp.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) { val n = input.read(buf); if (n < 0) break; digest.update(buf, 0, n) }
        }
        val sha = digest.digest().joinToString("") { b -> "%02x".format(b) }
        if (sha != expected) { tmp.delete(); throw GradleException("Depth model checksum mismatch: $sha") }
        check(tmp.renameTo(depthModelFile)) { "Could not move the depth model into assets" }
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(fetchDepthModel) }
