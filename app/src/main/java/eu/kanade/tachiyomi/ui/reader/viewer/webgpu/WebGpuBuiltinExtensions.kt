// KMK -->
package eu.kanade.tachiyomi.ui.reader.viewer.webgpu

/**
 * Installs the reader's built-in extensions.
 *
 * Retained as the registration entry point on [WebGpuExtensions] so future custom byte-level
 * page processors can register here by id without modifying the viewer pipeline.
 */
internal fun installBuiltinWebGpuExtensions() = Unit
// KMK <--
