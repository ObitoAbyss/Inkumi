package upscale.native

import android.content.Context
import android.os.Build

/**
 * Runtime capability probe for the ONNX Runtime upscaler: NNAPI requires Android 10+ and an
 * active ORT NNAPI execution provider; otherwise inference runs cleanly on ORT CPU.
 */
class DeviceProbe(
    @Suppress("unused")
    private val context: Context,
) {
    data class Snapshot(
        val ortRuntimeAvailable: Boolean,
        val nnapiAvailable: Boolean,
        val abi: String,
    ) {
        val computedAtMs: Long = System.currentTimeMillis()

        val nativeAvailable: Boolean
            get() = ortRuntimeAvailable || nnapiAvailable
    }

    @Volatile
    private var cached: Snapshot? = null
    private val lock = Any()
    private val ttlMs = 30_000L

    fun isAvailable(): Boolean = snapshot().nativeAvailable

    fun isVulkanAvailable(): Boolean = false

    fun isNpuAvailable(): Boolean = snapshot().nnapiAvailable

    fun isOrtRuntimeAvailable(): Boolean = snapshot().ortRuntimeAvailable || snapshot().nnapiAvailable

    fun isBackendAvailable(backend: upscale.core.BackendPref): Boolean = when (backend) {
        upscale.core.BackendPref.AUTO -> true
        upscale.core.BackendPref.VULKAN -> false
        upscale.core.BackendPref.NPU -> isNpuAvailable()
        upscale.core.BackendPref.CPU -> isOrtRuntimeAvailable()
    }

    fun availableBackends(): List<upscale.core.BackendPref> = buildList {
        add(upscale.core.BackendPref.AUTO)
        if (isNpuAvailable()) add(upscale.core.BackendPref.NPU)
        if (isBackendAvailable(upscale.core.BackendPref.CPU)) add(upscale.core.BackendPref.CPU)
    }

    fun effectiveBackend(requested: upscale.core.BackendPref): upscale.core.BackendPref {
        if (requested != upscale.core.BackendPref.AUTO && isBackendAvailable(requested)) return requested
        return when {
            isNpuAvailable() -> upscale.core.BackendPref.NPU
            else -> upscale.core.BackendPref.CPU
        }
    }

    fun invalidateCache() {
        synchronized(lock) { cached = null }
    }

    fun diagnostics(): String {
        val value = snapshot()
        return "ort=${value.ortRuntimeAvailable} nnapi=${value.nnapiAvailable} abi=${value.abi}"
    }

    private fun snapshot(): Snapshot {
        val current = cached
        val now = System.currentTimeMillis()
        if (current != null && now - current.computedAtMs < ttlMs) return current
        return synchronized(lock) {
            val second = cached
            if (second != null && System.currentTimeMillis() - second.computedAtMs < ttlMs) return@synchronized second
            val ortRuntime = runCatching { OrtUpscaleSession.isOrtRuntimeAvailable() }.getOrDefault(false)
            val nnapi = ortRuntime && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && runCatching {
                OrtUpscaleSession.isRuntimeAvailable()
            }.getOrDefault(false)
            Snapshot(
                ortRuntimeAvailable = ortRuntime,
                nnapiAvailable = nnapi,
                abi = Build.SUPPORTED_ABIS.joinToString(),
            ).also { cached = it }
        }
    }
}
