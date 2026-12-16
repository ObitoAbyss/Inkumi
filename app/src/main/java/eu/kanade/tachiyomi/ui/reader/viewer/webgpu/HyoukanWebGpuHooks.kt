// KMK -->
package eu.kanade.tachiyomi.ui.reader.viewer.webgpu

import ca.mpreg.webgpuviewer.viewer.ImagePage

internal fun WebGpuViewer.installFeatureExtensions() {
    installBuiltinWebGpuExtensions()
}

internal fun WebGpuViewer.featurePageContext(page: ViewerReaderPage) = WebGpuPageRef(
    chapterId = page.page.chapter.chapter.id ?: -1L,
    pageIndex = page.page.index,
    mangaId = page.page.chapter.chapter.manga_id ?: -1L,
)

internal suspend fun WebGpuViewer.transformFeatureBytes(
    page: ViewerReaderPage,
    sourceBytes: ByteArray,
): ByteArray = applyByteTransforms(WebGpuExtensions.active(), featurePageContext(page), sourceBytes)

internal suspend fun WebGpuViewer.bypassStreamingForFeatures(page: ViewerReaderPage): Boolean =
    requiresWholeFile(WebGpuExtensions.active(), featurePageContext(page))

internal fun WebGpuViewer.displayFeaturePage(
    @Suppress("unused") page: ViewerReaderPage,
    original: ImagePage,
): ImagePage = original

internal fun WebGpuViewer.onFeatureImageCleanup(@Suppress("unused") image: ImagePage) = Unit

internal fun WebGpuViewer.onFeatureViewerDestroyed() {
    closeFeatureDiagnostics()
    destroyFeatureDecodeObservability()
    destroyFeaturePageRefetch()
    destroyFeatureScheduling()
    destroyHyoukanPresentation()
    destroyHyoukanMemory()
    destroyFeatureRestore()
}
// KMK <--
