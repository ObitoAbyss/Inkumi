<div align="center">

<br/>
<img src="./.github/readme-images/inkumi-icon.svg" width="180" height="180" alt="Inkumi icon"/>
<br/>

# Inkumi

*A lean, customizable manga & novel reader built for clean library organization and smooth reading.*

[![Stable](https://img.shields.io/github/v/release/ObitoAbyss/Inkumi?label=Stable&labelColor=27303D&color=043b69)](https://github.com/ObitoAbyss/Inkumi/releases/latest)
[![Nightly](https://img.shields.io/github/v/release/ObitoAbyss/inkumi-nightly?include_prereleases&label=Nightly&labelColor=27303D&color=e66a2c)](https://github.com/ObitoAbyss/inkumi-nightly/releases/latest)
[![CI](https://img.shields.io/github/actions/workflow/status/ObitoAbyss/Inkumi/build_push.yml?labelColor=27303D&label=CI)](https://github.com/ObitoAbyss/Inkumi/actions/workflows/build_push.yml)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?labelColor=27303D&logo=android&logoColor=white)](https://github.com/ObitoAbyss/Inkumi/releases)
[![Stars](https://img.shields.io/github/stars/ObitoAbyss/Inkumi?labelColor=27303D&color=f5a623)](https://github.com/ObitoAbyss/Inkumi/stargazers)
[![Downloads](https://img.shields.io/github/downloads/ObitoAbyss/Inkumi/total?label=Downloads&labelColor=27303D&color=2b7bb9)](https://github.com/ObitoAbyss/Inkumi/releases)
[![License: Apache-2.0](https://img.shields.io/github/license/ObitoAbyss/Inkumi?labelColor=27303D&color=0877d2)](/LICENSE)

## Download

| Channel | Description | Download |
|---|---|---|
| **Stable** | Tested public releases | [![Stable Release](https://img.shields.io/github/release/ObitoAbyss/Inkumi.svg?maxAge=3600&label=Stable&labelColor=06599d&color=043b69)](https://github.com/ObitoAbyss/Inkumi/releases/latest) |
| **Nightly** | Automated builds from `master` for testing upcoming changes | [![Nightly Release](https://img.shields.io/github/release/ObitoAbyss/inkumi-nightly.svg?maxAge=3600&label=Nightly&labelColor=27303D&color=e66a2c)](https://github.com/ObitoAbyss/inkumi-nightly/releases/latest) |

*Requires Android 8.0 (API 26) or higher.*

</div>

<div align="left">

**Inkumi** is a free, open-source manga & novel reader forked from [Hyoukan](https://github.com/PineappleTwilight/hyoukan) and [Komikku](https://github.com/komikku-app/komikku) (based on TachiyomiSY & Mihon).

## Goal

Inkumi focuses on delivering a **fast, lightweight, and customizable** reading experience without heavy bundled AI translation or ONNX/NCNN model bloat—combining modern Material 3 UI customization, better franchise/library organization, multi-account tracking, and hardware-accelerated WebGPU rendering in a single lean APK.

## What's Unique in Inkumi

- **Multi-Account AniList Tracking**
  - Sign in to multiple AniList accounts simultaneously and set a default account for searches.
  - Link a single series to multiple AniList accounts with independent score/progress sync inside a unified tracking card.
  - Per-account error, mismatch, and expired-session handling with quick profile sync and clean account removal.
- **Custom Series Folders (Franchise Grouping)**
  - Group related titles (sequels, spin-offs, side stories) into named folder cards inside your library.
  - Customize folder covers with an **auto 2×2 collage**, **member cover**, **gallery image**, or **custom image URL** (respecting NSFW cover blur).
  - Drag-and-drop reading order, unread/download/title badges, in-folder `+ Add titles`, `series:` search filtering, scoped `"Updating series…"` progress, and full `.tachibk` backup/restore support.
- **Floating Navigation Bar & Full Tab Customization**
  - Switch between **Docked** and **Floating Pill** navigation bar styles.
  - Drag-and-drop tab reordering, hide/show individual tabs (with shortcuts automatically added to **More**), live preview, label visibility modes (`Always show`, `Selected tab only`, `Icons only`), and customizable default startup tab.
- **Auto-Hide Header & Navigation Bar on Scroll**
  - Independently toggle auto-hide for the top app bar and bottom navigation bar while scrolling down, bringing them back smoothly on scroll up.
- **Lean Single-APK Architecture**
  - Stripped bundled on-device AI translation (MTL / YakuYomi / local LLM) and ONNX/NCNN upscaling runtimes for a smaller, cleaner build, while keeping the **WebGPU (Vulkan)** reader with built-in **ArtCNN** and custom `.wgsl` shader support.
- **Inkumi Identity**
  - Sumi-ink Enso & sakura adaptive icon (light, dark, and monochrome variants), independent `app.inkumi` package ID, `inkumi://` deep links, and dedicated Inkumi tracker/Discord RPC registrations.

## Future Plans & Roadmap

- [ ] Complete final UI polish and first public stable release
- [ ] Explore a dedicated, lightweight upscaling pipeline
- [ ] Expand multi-account support to additional trackers
- [ ] Community-requested library & reader enhancements

## Inherited Features

<details>
  <summary>Features from Hyoukan & Komikku</summary>

- **Full EPUB & Novel Reader** — native typography, custom fonts (`.ttf`/`.otf`/`.woff`/`.woff2`), in-chapter search, ToC navigation, continuous reading, and character-accurate reading positions.
- **WebGPU Reader (Vulkan)** — HDR/UltraHDR tone-mapping, page entry & transition animations, LUT color presets, smart dark mode, e-ink preset, ArtCNN shader sharpening, and dual-page spreads.
- **Library Subcategories & Smart Categories** — nested folder categories, tracker-status-bound smart categories, per-category reader settings & update intervals, and duplicate finder.
- **Extra Trackers & Relations** — MangaBaka, Anime-Planet, ComicK, Hikka, plus sequel/prequel relations and MangaDex recommendations.
- **Smart Scanlator Filter & Chapter Deduplication** — priority-based scanlator filtering and coverage view.
- **Extensions, Hardened DB & Privacy** — private extension installer, background extension updates, extension error diagnostics, FlareSolverr support, SQLCipher encryption, rolling DB corruption recovery, Discord RPC, webhooks, and Achievements.

</details>

<details>
  <summary>Features from Mihon & TachiyomiSY</summary>

- Online & local reading across extensions, configurable reader modes, and categories.
- Trackers: [MyAnimeList](https://myanimelist.net/), [AniList](https://anilist.co/), [Kitsu](https://kitsu.app/), [MangaUpdates](https://mangaupdates.com), [Shikimori](https://shikimori.one), [Bangumi](https://bgm.tv/).
- Feed tab, automatic webtoon detection, source migration, manga info editing, merge entries from multiple sources, custom source categories, E-Hentai/ExHentai enhancements, and library search operators.

</details>

## Issues, Feature Requests & Contributing

Pull requests are welcome. For major changes, please open an issue first to discuss what you would like to change.

<details><summary>Reporting Bugs & Feature Requests</summary>

1. Check existing [releases](https://github.com/ObitoAbyss/Inkumi/releases) and [issues](https://github.com/ObitoAbyss/Inkumi/issues) before opening a new one.
2. Include your app version (`More → About → Version`), steps to reproduce, and screenshots or crash logs if applicable.
3. Submit via [issue forms](https://github.com/ObitoAbyss/Inkumi/issues/new/choose).

</details>

<details><summary>Contributing & Code of Conduct</summary>

- See [CONTRIBUTING.md](./CONTRIBUTING.md)
- See [CODE_OF_CONDUCT.md](./CODE_OF_CONDUCT.md)

</details>

<div align="center">

### Credits

Thank you to all the people who have contributed to Inkumi and its upstream projects!

<a href="https://github.com/ObitoAbyss/Inkumi/graphs/contributors">
    <img src="https://contrib.rocks/image?repo=ObitoAbyss/Inkumi" alt="Inkumi contributors" title="Inkumi contributors" width="800"/>
</a>

### Disclaimer

The developer(s) of this application have no affiliation with any content providers, and this application hosts zero content.

</div>

## License

    Copyright 2015 Javier Tomás

    Licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.
    You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.
