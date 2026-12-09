// KMK --> The upscaling stack: the spine (policy/identity/schedule/status/models) plus the
// runtime backends (ONNX Runtime NNAPI/CPU and simple resample). Compiled once without NDK/CMake.
plugins {
    id("mihon.library")
    kotlin("plugin.serialization")
}

android {
    namespace = "upscale"
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.serialization.ExperimentalSerializationApi",
        )
    }
}

dependencies {
    api(projects.core.common)
    api(projects.core.concurrency)
    api(kotlinx.coroutines.core)
    api(kotlinx.serialization.json)
    api(libs.okhttp.core)
    // ONNX Runtime for the NNAPI/CPU upscaler path.
    implementation(libs.onnxruntime.android)
}
// KMK <--
