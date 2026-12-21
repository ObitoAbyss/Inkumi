<!--
Curated release notes for the NEXT version. Append user-facing bullets here as
work lands, grouped under the headings below, then bump versionName and push.
CI renders this into the release body, and `--cut` archives it into
CHANGELOG.md and clears it after the release.

Write for someone deciding whether to update: what changed for them, not which
files moved. See .github/scripts/release_notes.py.
-->

### New
- Added multi-account support for **AniList** (Settings → Tracking → AniList): sign into multiple AniList accounts, set a primary account, and bind/sync a series to multiple AniList accounts at once
- Added a **Floating Navigation Bar** option and full **Navigation Bar Customization** (Settings → Appearance → Navbar): switch between docked and floating pill styles, customize tab order and visibility (with live preview and More shortcuts for hidden tabs), choose label visibility (`Always show`, `Selected tab only`, `Icons only`), enable scroll-based auto-hide, and pick the default startup tab
- Added an **Auto-hide header on scroll** toggle (Settings → Appearance → Display) to hide the top app bar while scrolling down and bring it back when scrolling up
- Added **Custom Series Folders (Franchise Grouping)** in Library: multi-select related titles (e.g. sequels and spin-offs) to group them into named folder cards with auto collage, member cover, gallery image, or image URL options (respecting NSFW cover blur), custom drag-and-drop reading order, in-folder `+ Add titles`, folder unread/download/count badges, quick resume, `series:` search filtering, and `.tachibk` backup/restore support
- Added **Chapter Previews** on chapter rows (`GridView` icon): full-screen, zero-side-effect preview for online, downloaded, local, and merged image chapters with a top thumbnail-size slider (auto-adapting column count), automatic 1-column stitched webtoon mode, single-chapter view with animated growing-arrow pull-up/pull-down chapter switching, and tap-to-inspect overlay with an explicit **Open at page** button so browsing never modifies reading history or progress
- Added an optional **Pull transition between chapters** toggle (Settings → Reader and the in-reader settings sheet, off by default) for continuous/webtoon reading mode

### Improve
- Replaced the EPUB rendering engine for local and downloaded `.epub` books with **Readium Kotlin Toolkit (`3.4.0`)** while keeping Inkumi's own reader theme, typography controls, tap zones, TOC sheet, seekbar, and position saving — eliminating DOM-splicing lag, CSS leaks, and layout jumps (online HTML-only web novels continue using the existing viewer)
- Added smooth open/close slide-and-fade transitions when entering and leaving **Custom Series Folders**
- Added **Tap zone** layout and inversion options to the **EPUB / Novel reader** settings sheet (honored in both continuous and paged modes)
- Removed old fork sponsor links and the **Support the Original Fork** button from **More**, while keeping the **Support Inkumi's Development** button UI ready for a future link
- Removed old fork site links, translation links, and Discord invites from **About** (keeping the icon buttons ready for future links), pointed repository links to `ObitoAbyss/Inkumi`, and updated Discord Rich Presence with Inkumi's own Application ID
- Enlarged the Inkumi logo header in **More** for better visual balance
- Simplified custom navbar tab and series reading-order lists by using drag handles directly without redundant arrow buttons
- Rebranded user-facing app identity, package ID (`app.inkumi`), deep-link schemes (`inkumi://`), updater repository, user agents, crash/export filenames, and achievement titles to **Inkumi**
- Parameterized OAuth tracker client IDs, secrets, and redirect URIs via Gradle properties (`BuildConfig`) for fork branding
- Added per-account controls inside the unified tracking card, readable AniList score scale labels, account summary in Tracking settings, profile sync, and delete confirmation in AniList Accounts
- Updated the **Inkumi** app icon, themed adaptive icon variants, in-app brand emblems, and README artwork to the new sumi-ink Enso & sakura emblem
- Removed the built-in AI translation (MTL / YakuYomi / local LLM) and ONNX AI upscaler pipelines (settings, model downloads, and native runtime dependencies) for a smaller single APK, while keeping WebGPU's built-in **ArtCNN** and custom `.wgsl` shader pipeline

### Fix
- Scoped tracking refresh errors, mismatch badges, and expired-session handling per AniList account instead of logging out or badging all AniList accounts together
- Fixed series folder updates showing `"Updating library"` in progress banners/notifications instead of `"Updating series…"` and prevented already-queued manual updates from shadowing series updates
- Fixed bottom content clipping above the floating navigation bar in Browse Sources, Migrate, Multi-Feed, Feed Order, and Achievements
- Fixed UI scroll freezing, heavy scroll lag, and header collapse not triggering when **Auto-hide header on scroll** is enabled
- Fixed a crash when opening manga **Notes** caused by rich-text clipboard incompatibility with newer Compose UI
- Fixed **EPUB / Novel reader** continuous-scroll freezes, jumping, side-by-side cover/illustration layout, blank gaps, and seekbar flicker by removing `loading="lazy"` layout collapse, fixing the prepend double-jump height compensation, releasing the single-page cover `flex`/`overflow: hidden` lock when continuous segments are loaded, stacking SVG illustration blocks cleanly, guarding decode waits, and widening the continuous window buffer
- Fixed **Google Drive sync** file lookup (removed brittle MIME-type mismatch between upload and query), guarded startup initialization and purge token refresh against crashes when credentials or tokens are invalid/missing, reused the shared `GoogleDriveService` instance, and replaced raw `client_secrets.json` errors with a clear message
- EH favorites sync now leaves custom subcategories and their contents intact. Remote favorite slots map only to top-level categories instead of renaming or reassigning nested categories by position.
- The Cloudflare popup now shows only the verification captcha once it appears, rather than displaying a manga page, cover, or other website content while verification is still loading. Expanding the popup remains available as an explicit full-page fallback.
