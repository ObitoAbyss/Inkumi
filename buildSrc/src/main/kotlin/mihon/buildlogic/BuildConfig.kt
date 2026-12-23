package mihon.buildlogic

import org.gradle.api.Project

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

private fun Project.stringProp(name: String, default: String): String =
    (findProperty(name) as String?)?.takeIf { it.isNotBlank() } ?: default

val Project.Config: BuildConfig get() = object : BuildConfig {
    override val includeTelemetry: Boolean = project.hasProperty("include-telemetry")
    override val enableUpdater: Boolean = project.hasProperty("enable-updater")
    override val enableCodeShrink: Boolean = !project.hasProperty("disable-code-shrink")
    override val includeDependencyInfo: Boolean = project.hasProperty("include-dependency-info")
    // INKUMI --> Parameterized OAuth tracker registrations so Inkumi (and downstream forks) can
    // swap in their own app client IDs/secrets/redirects via gradle.properties or -P flags.
    override val anilistClientId: String = stringProp("anilistClientId", "59386")
    // KMK --> Inkumi's own MyAnimeList application client id; forks or CI builds can override
    // via -PmalClientId=... (issue #72).
    override val malClientId: String = stringProp("malClientId", "7f894083413c5361016fafb32fc3d9fc")
    override val bangumiClientId: String = stringProp("bangumiClientId", "bgm31586666817a5d03b")
    override val bangumiClientSecret: String = stringProp("bangumiClientSecret", "3dad27cf8edcac6f55361d7971d219e1")
    override val bangumiRedirectUri: String = stringProp("bangumiRedirectUri", "houri://bangumi-auth")
    override val shikimoriClientId: String = stringProp("shikimoriClientId", "hst3O_VlZ0HrrXcnZAd6m-SCIc1_mv5cQV-3nQCdJ0E")
    override val shikimoriClientSecret: String = stringProp("shikimoriClientSecret", "n1Pn9AIKvUhDzjehfPt_5nk7xbr4wSnas6djggw_AjE")
    override val shikimoriRedirectUri: String = stringProp("shikimoriRedirectUri", "houri://shikimori-auth")
    override val mangaBakaClientId: String = stringProp("mangaBakaClientId", "CuaYouAFTwwKTccLrtfZUGyohgzizZgV")
    override val mangaBakaRedirectUri: String = stringProp("mangaBakaRedirectUri", "inkumi://mangabaka-auth")
    override val hikkaClientReference: String = stringProp("hikkaClientReference", "7171aaf1-b90f-4d2a-a49e-5b04db56bd72")
    override val hikkaClientSecret: String = stringProp("hikkaClientSecret", "ASCxVtxSXGRI3IGyBSLL30fFUpsYERzvSwY1d9fBJ-layAXc_b2uB7J6T48E3mfMnqFznfUW4CtFKP3YYtiA8ZrPsIc8mygoq8VPAoeSiDDmCrSiBoMxt-jCIPAhCGSi")
    override val comickClientId: String = stringProp("comickClientId", "AMhciAjHWsydFchqXgsZJjxiXrtxIcgG")
    override val comickRedirectUri: String = stringProp("comickRedirectUri", "app.inkumi:/comick-auth")
    // INKUMI <--
    // A fork whose own Google OAuth client is registered for its application id passes the matching
    // redirect; the default is the one the inherited client (and the manifest's legacy scheme)
    // already uses, so an existing secrets file keeps working unchanged (issue #73).
    override val googleDriveRedirect: String = stringProp("googleDriveRedirect", "app.inkumi:/oauth2redirect")
    // KMK <--
}
