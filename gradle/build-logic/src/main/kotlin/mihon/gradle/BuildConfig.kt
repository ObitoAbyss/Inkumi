package mihon.gradle

import org.gradle.api.Project

interface BuildConfig {
    val includeTelemetry: Boolean
    val enableUpdater: Boolean
    val enableCodeShrink: Boolean
    val includeDependencyInfo: Boolean
    val anilistClientId: String
    val malClientId: String
    val shikimoriClientId: String
    val shikimoriClientSecret: String
    val shikimoriRedirectUri: String
    // INKUMI -->
    val hikkaClientReference: String
    val hikkaClientSecret: String
    val mangabakaClientId: String
    val comickClientId: String
    // INKUMI <--
}

private fun Project.stringProp(name: String, default: String): String =
    (findProperty(name) as String?)?.takeIf { it.isNotBlank() } ?: default

val Project.Config: BuildConfig get() = object : BuildConfig {
    override val includeTelemetry: Boolean = project.hasProperty("include-telemetry")
    override val enableUpdater: Boolean = project.hasProperty("enable-updater")
    override val enableCodeShrink: Boolean = !project.hasProperty("disable-code-shrink")
    override val includeDependencyInfo: Boolean = project.hasProperty("include-dependency-info")
    // INKUMI --> Parameterized OAuth tracker registrations (secrets supplied via ~/.gradle/gradle.properties or CI)
    override val anilistClientId: String = stringProp("anilistClientId", "59386")
    override val malClientId: String = stringProp("malClientId", "7f894083413c5361016fafb32fc3d9fc")
    override val shikimoriClientId: String = stringProp("shikimoriClientId", "41ae5104001f11ad406e4d77f18ebc92a23ca65ae58b81f4a7ca0565372b4e5a")
    override val shikimoriClientSecret: String = stringProp("shikimoriClientSecret", "")
    override val shikimoriRedirectUri: String = stringProp("shikimoriRedirectUri", "inkumi://shikimori-auth")
    override val hikkaClientReference: String = stringProp("hikkaClientReference", "")
    override val hikkaClientSecret: String = stringProp("hikkaClientSecret", "")
    override val mangabakaClientId: String = stringProp("mangabakaClientId", "")
    override val comickClientId: String = stringProp("comickClientId", "")
    // INKUMI <--
}
