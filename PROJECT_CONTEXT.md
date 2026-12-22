# Inkumi — Conversation & Project Context

> Local handoff file generated on **2026-12-21** so any new chat window or AI agent has the complete, accurate state of Inkumi without re-discovering everything.
> **Note:** Keep this file local unless you intentionally want to commit it.

---

## 1. Repository & Fork Identity
- **Project name:** `Inkumi` (fork chain: `Tachiyomi` → `Mihon` → `Komikku` → `Hyoukan` [formerly `Houri`] → **`Inkumi`**)
- **GitHub repo:** `https://github.com/ObitoAbyss/Inkumi.git` *(old remote URL `obitoabyss-forks/Inkumi` redirects here)*
- **Nightly releases repo:** `https://github.com/ObitoAbyss/inkumi-nightly`
- **Upstream repo:** `https://github.com/PineappleTwilight/hyoukan` (`upstream/master`)
- **Application IDs:**
  - `release`: `app.inkumi`
  - `preview`: `app.inkumi.beta` (R8-minified like release, signed with local debug keystore)
  - `debug`: `app.inkumi.dev`
  - `releaseTest`: `app.inkumi.rt` (`isMinifyEnabled = false`, `isShrinkResources = false`, unsigned — ~137 MB vs ~65.9 MB for `preview`)
- **Local workspace path:** `d:\Disk D\sarca\Coding Projects\projects\Inkumi`
- **Current branch:** `feat/readium-epub-reader` (tracks `origin/feat/readium-epub-reader`, HEAD `7ae784a8f`)
- **Deleted old branches:** `feat/epub-series-previews`, `feat/epub-previews-drive-sync`, `pr/auto-hide-bars`, `pr/floating-navbar`, `pr/multi-account-anilist`, `pr/series-folders`

---

## 2. Mandatory Workflow Rules (`AGENTS.md`)
Added to the top of `## Mandatory rules for AI agents` in `AGENTS.md`:
1. **Ask follow-up questions before starting any task** — check if the user has anything else to add, clarify, or adjust.
2. **Require double confirmation before any code changes** — do NOT edit/create code files until the user confirms **twice** (1st: agree on plan/scope; 2nd: explicit go-ahead right before editing code).
3. **Always update `PROJECT_CONTEXT.md`** whenever new information, decisions, commits, fixes, or status changes occur.
4. **Builds are opt-in** — do not run Gradle unless requested.
5. **Never commit or push** unless the user asks.
6. **Strings:** Komikku/Inkumi strings go ONLY in `i18n-kmk/src/commonMain/moko-resources/base/strings.xml` (`KMR`), never non-`base` locales.
7. **Never touch** `local.properties` or `external/*/local.properties`.
8. **On Windows:**
   - Gradle requires `BypassSandbox: true` and `$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'`.
   - Git lock/network commands and `gh.exe` require `BypassSandbox: true`.
   - Use PowerShell syntax (no `&&` / `||`, no bash flags).

---

## 3. Completed Milestones (Earlier in Conversation)
1. **Full rebranding to Inkumi:** app identity, `app.inkumi`, `inkumi://`, updater repo (`ObitoAbyss/inkumi-nightly`), user agents, crash/export filenames, achievement titles, new sumi-ink Enso & sakura app icon, README artwork.
2. **OAuth Tracker branding:** Parameterized tracker client IDs/secrets/redirects in `buildSrc/src/main/kotlin/mihon/buildlogic/BuildConfig.kt` & `app/build.gradle.kts` (MAL client ID set to `7f894083413c5361016fafb32fc3d9fc`).
3. **Multi-account AniList support:** Sign into multiple AniList accounts, set primary account, bind/sync a series to multiple accounts, per-account error/mismatch scoping.
4. **Removed AI MTL (YakuYomi / local LLM) & ONNX AI upscaler:** Kept WebGPU's built-in ArtCNN + custom `.wgsl` shader pipeline.
5. **Floating Navbar & Customization:** Docked/floating pill styles, tab reordering & visibility, label modes, auto-hide on scroll, default startup tab, fixed bottom clipping & removed redundant arrow buttons.
6. **Auto-hide header on scroll:** Toggle in Appearance settings; fixed scroll freeze/lag bugs.
7. **Custom Series Folders (Franchise Grouping):** DB-backed folders in Library with auto 2×2 collage / member cover / gallery image / URL cover, drag-and-drop reading order, `+ Add titles`, folder badges, `series:` search, `.tachibk` backup/restore, fixed `"Updating library"` label bug, smooth `AnimatedContent` open/close transitions.
8. **More & About cleanup:** Removed old fork sponsor links & "Support the Original Fork", kept "Support Inkumi's Development" UI ready for a future link, updated Discord RPC App ID (`1525909888817954836`), enlarged More tab icon.
9. **Fixed Notes crash:** Rich-text clipboard incompatibility in `RichTextClipboardTransform.kt`.
10. **Synced upstream Hyoukan** via PR #1 into `master` (`535164a00`).

---

## 4. Commits on `feat/epub-preview-pull-gdrive`
| Commit | Summary |
|---|---|
| `20f67222f` | `feat: fix EPUB continuous scroll, add chapter previews, and fix Google Drive sync` |
| `026d78ad1` | `chore: add workflow rules and gitignore local client_secrets.json` |
| `3e17f8b46` | `fix: resolve EPUB continuous scroll CSS leaks, base64 freezes, and trim jumps` |
| `8dace9a62` | `fix: default Google Drive OAuth redirect to app.inkumi` |
| `2fd40a7b9` | `feat: polish Chapter Preview UI with GridView icon, single-chapter view, and pull arrow` |
| `258269227` | `feat: add optional pull-to-switch chapter setting for continuous reader` |
| `cd6b92688` | `style: apply spotless formatting to WebtoonViewer` |
| `329188b27` | `feat: switch Google Drive OAuth to Android client ID with PKCE` |
| `1a3b7ce1b` | `fix: set tokenServerEncodedUrl and clientAuthentication on Drive Credential.Builder` |

---

## 5. Key Feature Details & Current State

### A. EPUB / Novel Reader (`app/.../ui/reader/viewer/novel/`)
- **Tap zones added:** `NovelTypographySettingsPage.kt`, `ReaderSettingsDialog.kt`, `NovelWebViewer.kt` (`scrollTap(x, y)` honors `ViewerNavigation` + `invertMode`).
- **Continuous scroll fixes applied:**
  - `NovelInline.kt`: Removed `loading="lazy"` (kept `decoding="async"`). Added `inlineImages: Boolean = true`; `fragmentInline` passes `inlineImages = false` so continuous fragments stream images via `shouldInterceptRequest` instead of pushing multi-MB base64 strings through `evaluateJavascript`.
  - `NovelTypographyCss.kt`: Scoped `body.kmk-cover`'s `display: flex; height: 100vh; overflow: hidden;` away when `.kmk-seg` exists; added `.kmk-seg` block/full-width rule and `svg:has(> image)` block rule.
  - `NovelContinuous.kt`:
    - Fixed `prependScript` double-jump bug (`delta = div.offsetHeight - applied`).
    - Added `250ms` fallback timeout on image decode waits.
    - Removed `kmk-cover` class from `document.body` in `appendScript`.
    - Widened `WINDOW_EDGE` from `2` to `4`.
    - Made `pf = 1` when `h <= viewport` (fixes seekbar `100% ↔ 0%` flicker).
    - Guarded horizontal `scrollTo` reset (`abs(scrollX) > 2`, `scrollBehavior = 'auto'`).
    - Added `sanitizeAppendedStyle()` in `bodyFragment()` to strip `overflow: hidden`, `100vh`/`100%` heights, `position: fixed/sticky`, and `html`/`body` flex rules from appended publisher `<style>` tags.
  - `NovelWebViewer.kt`: Paused `trimToWindow` during active scrolling/flinging (`TRIM_IDLE_DELAY_MS = 400L`).
- **Decision (2026-12-21):** After deep read-only audit of `NovelWebViewer.kt` (3,058 lines), `NovelContinuous.kt`, `NovelInline.kt`, and `ArchiveReader.kt` (sequential libarchive O(N) header walks per image), replaced the EPUB viewer layer with **Readium Kotlin Toolkit `3.4.0`** (Option B1) for local and downloaded `.epub` files while keeping 100% of Inkumi's own Compose UI, theme, typography controls, tap zones, TOC sheet, seekbar, and position saving.
  - Added `BookViewer` interface (`app/.../ui/reader/viewer/novel/BookViewer.kt`) implemented by both `ReadiumEpubViewer` and `NovelWebViewer`.
  - Added `ReadiumEpubViewer` (`app/.../ui/reader/viewer/novel/ReadiumEpubViewer.kt`) hosting `EpubNavigatorFragment`, mapping `NovelTypographyPreferences` + reader theme to Readium `EpubPreferences`, handling Inkumi tap zones, TOC `jumpTo`, prev/next section navigation, progress percent, and `Locator` persistence in `SharedPreferences("readium_epub_locators")`.
  - Exposed `epubUri: Uri?` on `TextPageLoader` from `DownloadedBookPageLoaderProvider` and `LocalSource` (`Format.Epub`).
  - `NovelViewerProvider` chooses `ReadiumEpubViewer` when `loader.epubUri != null`; online HTML-only web novels keep using `NovelWebViewer`.
- **Status:** Committed & pushed (`388888b5f`, `9b7165b35`, `7ae784a8f`) on `feat/readium-epub-reader`; built `app-arm64-v8a-preview.apk` (`70,143,817 bytes` / `66.9 MB`, `initWith(release)` R8-minified, debug-signed because `inkumi-release.jks` at repo root has no password/alias configured in `gradle.properties` or env).
- **Latest commit `9b7165b35` (`ReadiumEpubViewer` full Inkumi features):**
  - Built-in 16 variable fonts (`NovelBuiltinFonts.all`) via `EpubNavigatorFragment.Configuration.servedAssets` + `addFontFamilyDeclaration` (`FontStyle.NORMAL`).
  - User-imported fonts (`user/<name>`) injected as `@font-face` inside `<style id="kmk-readium-extra">`.
  - Extra CSS overrides: `boldText`, `italicText`, `textShadow`, `textOutline`, `forceDark` neutralizer + `#ffab66` link color, `!showImages` hiding, and user `customCss`.
  - User `customJs` injected once per document load.
  - Auto-scroll (`NovelAutoScroll`) in continuous scroll mode.
  - Highlights (`NovelHighlights`) applied on document load.
  - Text-to-Speech (`NovelTts`) with section advance on end.
  - In-book Search wired via `BookViewer.jumpToFraction(documentIndex, fraction)` in `ReaderActivity.kt`.
  - Scroll mode (`CONTINUOUS` = `0`) is already the default in `NovelTypographySettingKeys.PAGE_MODE`.
  - Note: footnotes rely on Readium's built-in EPUB3 link handling (no `addJavascriptInterface` bridge for `NovelFootnotes.CLICK_SCRIPT`).
- **On-device feedback (2026-12-21):** Paged mode (`388888b5f`) is **no longer lagging**! Stabilization commit `7ae784a8f` in `ReadiumEpubViewer.kt` fixes startup reload storm (`.drop(1)` + `.debounce(100)`), fragment lifecycle cleanup + `asset.close()` on error, removal of conflicting `!important` CSS / `NovelAutoScroll` / `NovelHighlights` JS injections, proper separation of `moveForward`/`moveBackward` vs `nextSection`/`previousSection`, `dispatchTouchEvent` tap detector + `InputListener.onTap` returning `false`, normalized href matching for `currentReaderPage`, and `chapterPage` via `pub.positionsByReadingOrder()`. Built `:app:assemblePreview` (`BUILD SUCCESSFUL`).
- **Previous legacy fixes on `NovelWebViewer` (kept for online web novels):**

### B. Chapter Previews (Kotatsu-style, Zero Side Effects)
- **Route & Screen:** `ChapterPreviewRoute(mangaId, chapterId)` in `core/navigation/src/main/kotlin/mihon/core/navigation/AppRoutes.kt`, registered in `AppNavGraph.kt`, implemented in `app/src/main/java/eu/kanade/tachiyomi/ui/manga/ChapterPreviewScreen.kt`.
- **Entry point:** `Icons.Outlined.GridView` button on each chapter row (`MangaChapterListItem.kt`), hidden on novel/book entries and during multi-selection.
- **Behavior:**
  - Uses `PageLoaderRegistry` (works for online, downloaded, local archive/dir, and merged chapters).
  - **Zero side effects:** never writes reading history, `lastPageRead`, read status, trackers, or Discord RPC.
  - Top horizontal thumbnail-size slider with auto-adapting column count (`GridCells.Fixed`).
  - Defaults to 1-column seamless webtoon mode (by reading mode *or* tall aspect ratio `height > width * 2.0`).
  - **Single-chapter mode** with reusable `ChapterPullContainer` / `PullArrowPill` (`app/src/main/java/eu/kanade/presentation/reader/ChapterPullTransition.kt`) — growing arrow (`small → big`) pull-up/pull-down transition to switch chapters.
  - Tap-to-inspect overlay with explicit **Open at page X** button (`ReaderActivity.newIntent(..., page = pageIndex)`).
  - 24 MB LRU bitmap cache; recycles `PageLoader` on chapter switch and exit.
- **Prototype UI demo artifact:** `C:\Users\Vasim\.gemini\antigravity\brain\e4a62473-df91-4750-9044-658d5e953043\chapter_preview_demo.html`

### C. Optional Pull-to-Switch Chapter in Normal Reader
- **Preference:** `ReaderPreferences.pullToSwitchChapter()` (`pref_pull_to_switch_chapter`, **OFF by default**).
- **UI:** Toggle in **Settings → Reader → Webtoon viewer** (`SettingsReaderRoute.kt`) and in the **in-reader settings sheet** (`ReadingModePage.kt`).
- **Behavior:** Webtoon / Continuous vertical only (`WebtoonViewer.kt`). Uses `RecyclerView.SimpleOnItemTouchListener` + `ComposeView` overlay rendering `PullArrowPill`, calling `viewModel.loadPreviousChapter()` / `loadNextChapter()` on release past `96.dp`.

### D. Google Drive Sync (Android OAuth 2.0 + PKCE)
- **Switched from Desktop `client_secrets.json` (caused `Error 400: redirect_uri_mismatch`) to public Android OAuth Client IDs + PKCE (S256)** — no `client_secret` in APK.
- **Google Cloud project:** `Inkumi` (`inkumi-518313`), Google Drive API enabled, scopes `drive.file` & `drive.appdata`.
- **Android OAuth Client IDs:**
  - `release` (`app.inkumi`): `338374070943-socvervhedtd22k69vm50l38fk4rgmgv.apps.googleusercontent.com`
  - `preview` (`app.inkumi.beta`): `338374070943-c9kikjon2ekf303kkt6ibrn9h0otjs26.apps.googleusercontent.com`
  - Local debug/preview keystore SHA-1: `98:92:B1:86:3B:05:4E:33:F4:E6:6B:F1:42:B3:D1:A6:16:0F:F4:53`
- **Manifest:** `AndroidManifest.xml` includes `<data android:scheme="${googleDriveRedirectScheme}" />` on `GoogleDriveLoginActivity`.
- **Bug fixes applied in `GoogleDriveSyncService.kt`:**
  - Fixed upload/query MIME mismatch (`name = '...' and trashed = false`).
  - Reused shared singleton `GoogleDriveService` from `globalAppGraph`.
  - Guarded startup init and purge `refreshToken()`.
  - Stored PKCE `code_verifier` in `SharedPreferences("gdrive_oauth_pkce")`.
  - **Latest fix:** Added `.setTokenServerEncodedUrl(GoogleOAuthConstants.TOKEN_SERVER_URL)` and `.setClientAuthentication(ClientParametersAuthentication(CLIENT_ID, null))` to `Credential.Builder` inside `setupGoogleDriveService()` to prevent crash on `credential.refreshToken = refreshToken`.
- **Note:** Local `app/src/main/assets/client_secrets.json` (from the old Desktop attempt) is gitignored in `.gitignore` and no longer used by the code.

---

## 6. Pending / Next Topics
1. **Verify `ReadiumEpubViewer` (`9b7165b35`) on-device** (especially continuous scroll mode, *Slime Vol. 1* cover/illustrations/TOC, built-in & user fonts, custom CSS/JS, search, highlights, auto-scroll, and TTS). Remember to switch Reading mode back to Continuous scroll if `pref_novel_page_mode` was previously saved as Paged.
2. **Chapter Preview UI tweaks** (small UI polish queued right after EPUB).
3. **Verify the latest Google Drive `Credential.Builder` fix on-device** (`1a3b7ce1b`).
4. **Verify optional Webtoon pull-to-switch (`258269227`) on-device.**
5. **Plan & design Multi-Account AniList Tracker UI improvements.**
6. **Optional follow-ups for Readium:** custom footnote popup overlay via JS interface if Readium's native `epub:type="noteref"` handling isn't sufficient; configure `inkumi-release.jks` credentials (Android Studio / CI) to produce a signed `release` APK.
7. **Update `origin` git URL** when convenient from `obitoabyss-forks/Inkumi` to `https://github.com/ObitoAbyss/Inkumi.git`.
8. **Create Google Cloud Android OAuth client for `debug` (`app.inkumi.dev`)** if testing Drive sync on debug builds.
