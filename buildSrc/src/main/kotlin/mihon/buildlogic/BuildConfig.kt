package mihon.buildlogic

import org.gradle.api.Project
import java.util.Properties
import java.util.WeakHashMap

interface BuildConfig {
    val includeTelemetry: Boolean
    val enableUpdater: Boolean
    val enableCodeShrink: Boolean
    val includeDependencyInfo: Boolean
    val anilistClientId: String
    val malClientId: String
    val bangumiClientId: String
    val bangumiClientSecret: String
    val bangumiRedirectUri: String
    val shikimoriClientId: String
    val shikimoriClientSecret: String
    val shikimoriRedirectUri: String
    val mangaBakaClientId: String
    val mangaBakaRedirectUri: String
    val hikkaClientReference: String
    val hikkaClientSecret: String
    val comickClientId: String
    val comickRedirectUri: String
    val googleDriveRedirect: String
}

private val localPropsLock = Any()
private val localPropsCache = WeakHashMap<Project, Properties>()
private val warnedMissingSecrets = WeakHashMap<Project, Boolean>()

private fun Project.localProperties(): Properties = synchronized(localPropsLock) {
    localPropsCache.getOrPut(rootProject) {
        Properties().apply {
            val file = rootProject.file("local.properties")
            if (file.isFile) {
                file.reader(Charsets.UTF_8).use { load(it) }
            }
        }
    }
}

private fun Project.stringProp(name: String, default: String): String =
    (findProperty(name) as? String)?.takeIf { it.isNotBlank() }
        ?: localProperties().getProperty(name)?.takeIf { it.isNotBlank() }
        ?: default

private fun Project.warnIfMissingTrackerSecrets(config: BuildConfig) {
    val shouldWarn = synchronized(localPropsLock) {
        if (warnedMissingSecrets[rootProject] == true) {
            false
        } else {
            warnedMissingSecrets[rootProject] = true
            true
        }
    }
    if (!shouldWarn) return

    val missing = buildList {
        if (config.shikimoriClientSecret.isBlank()) add("shikimoriClientSecret")
        if (config.hikkaClientReference.isBlank()) add("hikkaClientReference")
        if (config.hikkaClientSecret.isBlank()) add("hikkaClientSecret")
        if (config.bangumiClientSecret.isBlank()) add("bangumiClientSecret")
    }
    if (missing.isNotEmpty()) {
        logger.warn(
            "Missing confidential tracker OAuth credentials: ${missing.joinToString(", ")}. " +
                "Set them in local.properties or pass via -P<key>=<value> flags.",
        )
    }
}

val Project.Config: BuildConfig get() = object : BuildConfig {
    override val includeTelemetry: Boolean = project.hasProperty("include-telemetry")
    override val enableUpdater: Boolean = project.hasProperty("enable-updater")
    override val enableCodeShrink: Boolean = !project.hasProperty("disable-code-shrink")
    override val includeDependencyInfo: Boolean = project.hasProperty("include-dependency-info")
    // INKUMI --> Parameterized OAuth tracker registrations so Inkumi (and downstream forks) can
    // swap in their own app client IDs/secrets/redirects via gradle.properties, local.properties, or -P flags.
    override val anilistClientId: String = stringProp("anilistClientId", "59386")
    // KMK --> Inkumi's own MyAnimeList application client id; forks or CI builds can override
    // via -PmalClientId=... (issue #72).
    override val malClientId: String = stringProp("malClientId", "7f894083413c5361016fafb32fc3d9fc")
    override val bangumiClientId: String = stringProp("bangumiClientId", "bgm81476b2fe87bec3c8")
    override val bangumiClientSecret: String = stringProp("bangumiClientSecret", "")
    override val bangumiRedirectUri: String = stringProp("bangumiRedirectUri", "inkumi://bangumi-auth")
    override val shikimoriClientId: String = stringProp("shikimoriClientId", "41ae5104001f11ad406e4d77f18ebc92a23ca65ae58b81f4a7ca0565372b4e5a")
    override val shikimoriClientSecret: String = stringProp("shikimoriClientSecret", "")
    override val shikimoriRedirectUri: String = stringProp("shikimoriRedirectUri", "inkumi://shikimori-auth")
    override val mangaBakaClientId: String = stringProp("mangaBakaClientId", "CuaYouAFTwwKTccLrtfZUGyohgzizZgV")
    override val mangaBakaRedirectUri: String = stringProp("mangaBakaRedirectUri", "inkumi://mangabaka-auth")
    override val hikkaClientReference: String = stringProp("hikkaClientReference", "")
    override val hikkaClientSecret: String = stringProp("hikkaClientSecret", "")
    override val comickClientId: String = stringProp("comickClientId", "AMhciAjHWsydFchqXgsZJjxiXrtxIcgG")
    override val comickRedirectUri: String = stringProp("comickRedirectUri", "app.inkumi:/comick-auth")
    // INKUMI <--
    // A fork whose own Google OAuth client is registered for its application id passes the matching
    // redirect; the default is the one the inherited client (and the manifest's legacy scheme)
    // already uses, so an existing secrets file keeps working unchanged (issue #73).
    override val googleDriveRedirect: String = stringProp("googleDriveRedirect", "app.inkumi:/oauth2redirect")
    // KMK <--
}.also { warnIfMissingTrackerSecrets(it) }
