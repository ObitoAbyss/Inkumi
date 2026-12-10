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
- Added **Custom Series Folders (Franchise Grouping)** in Library: multi-select related titles (e.g. sequels and spin-offs) to group them into named folder cards with auto collage, member cover, or gallery cover options (respecting NSFW cover blur), custom drag-and-drop reading order, in-folder `+ Add titles`, folder unread/download/count badges, quick resume, `series:` search filtering, and `.tachibk` backup/restore support

### Improve
- Removed old fork sponsor links and the **Support the Original Fork** button from **More**, while keeping the **Support Inkumi's Development** button UI ready for a future link
- Rebranded user-facing app identity, package ID (`app.inkumi`), deep-link schemes (`inkumi://`), updater repository, user agents, crash/export filenames, and achievement titles to **Inkumi**
- Parameterized OAuth tracker client IDs, secrets, and redirect URIs via Gradle properties (`BuildConfig`) for fork branding
- Added per-account controls inside the unified tracking card, readable AniList score scale labels, account summary in Tracking settings, profile sync, and delete confirmation in AniList Accounts
- Updated the **Inkumi** app icon, themed adaptive icon variants, in-app brand emblems, and README artwork to the new sumi-ink Enso & sakura emblem
- Removed the built-in AI translation (MTL / YakuYomi / local LLM) and ONNX AI upscaler pipelines (settings, model downloads, and native runtime dependencies) for a smaller single APK, while keeping WebGPU's built-in **ArtCNN** and custom `.wgsl` shader pipeline

### Fix
- Scoped tracking refresh errors, mismatch badges, and expired-session handling per AniList account instead of logging out or badging all AniList accounts together
