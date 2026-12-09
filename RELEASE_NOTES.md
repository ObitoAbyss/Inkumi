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

### Improve
- Rebranded user-facing app identity, package ID (`app.inkumi`), deep-link schemes (`inkumi://`), updater repository, user agents, crash/export filenames, and achievement titles to **Inkumi**
- Parameterized OAuth tracker client IDs, secrets, and redirect URIs via Gradle properties (`BuildConfig`) for fork branding
- Added per-account controls inside the unified tracking card, readable AniList score scale labels, account summary in Tracking settings, profile sync, and delete confirmation in AniList Accounts
- Updated the **Inkumi** app icon, themed adaptive icon variants, in-app brand emblems, and README artwork to the new sumi-ink Enso & sakura emblem
- Removed the built-in AI translation (MTL / YakuYomi / local LLM) pipeline and simplified builds to a single unified APK with no flavor split
- Streamlined AI upscaling around ONNX Runtime (NNAPI NPU/CPU), WebGPU ArtCNN, and simple resampling fallbacks — removing NCNN C++ native libraries and unused submodules for smaller builds and cleaner project setup

### Fix
- Scoped tracking refresh errors, mismatch badges, and expired-session handling per AniList account instead of logging out or badging all AniList accounts together
