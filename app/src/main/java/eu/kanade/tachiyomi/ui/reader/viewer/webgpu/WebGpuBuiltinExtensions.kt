// KMK -->
package eu.kanade.tachiyomi.ui.reader.viewer.webgpu

import upscale.app.UpscaleReaderBridge

// The reader's own extensions, installed so they are present before any viewer can ask for them.
//
// [UpscaleReaderBridge] is shared with the pager and webtoon readers. Moving it here means the
// reader stops knowing it exists; the behaviour a user gets is byte-for-byte what it was.
//
// Registered from [WebGpuExtensions]' initialiser rather than from a call site, so there is no window
// in which a viewer exists without them. A user switching a feature off goes through
// [WebGpuExtensions.setEnabled], which leaves the instance registered and the behaviour out.

/**
 * On-device upscaling as a [WebGpuExtension].
 *
 * Occupies the transform compartment because that is exactly what it is: the display bytes the
 * decoder receives, with the originals kept for spread height matching. Order is low
 * so it runs before anything else sees the bytes.
 */
internal object UpscaleExtension : WebGpuExtension {

    override val id: String = "houri.upscale"

    /** Before everything else, so later extensions see the upscaled bytes. */
    override val order: Int = 0

    override val transformsBytes: Boolean = true

    override suspend fun transformBytes(context: WebGpuPageContext, bytes: ByteArray): ByteArray? =
        UpscaleReaderBridge.upscaleDisplayBytes(
            mangaId = context.mangaId.takeIf { it > 0 },
            chapterId = context.chapterId,
            pageIndex = context.pageIndex,
            bytes = bytes,
            readerKind = upscale.core.ReaderKind.WEBGPU,
        )
}

/**
 * Installs the reader's built-in extensions.
 *
 * Idempotent, and deliberately not guarded against being called twice: [WebGpuExtensions.install]
 * replaces by id, so a second call cannot end up with two upscales chained.
 */
internal fun installBuiltinWebGpuExtensions() {
    WebGpuExtensions.install(UpscaleExtension)
}
// KMK <--
