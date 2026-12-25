# Thermal Banner Icons (Companion Plugin)

An open-source, lightweight Android companion icon browser and plugin provider (`com.creuzerm.thermalbanner.icons`) for **[Thermal Banner Printer](https://github.com/creuzerm/ThermalBannerPrinter)**.

It keeps the core print driver APK 100% offline (`zero INTERNET`) and free of bundled icon bloat by supplying:
- A compact **offline SQLite FTS4 search index** (`assets/icons_index.db.z`, ~1.7 MB) across **8 open-source icon libraries (35,681 icons)** with contraction/stop-word filtering, non-`library_id` relevance ranking, offline synonym expansion, and round-robin diversity interleaving.
- **Context-seeded icon picking (`EXTRA_CONTEXT_TEXT`)**: simple banner/label phrases (e.g., `"Happy Birthday"`) auto-seed fast offline search; complex multi-line, bulleted, or long text auto-triggers **AI Theme Search** when an AI backend is ready (staying silent when AI is Off).
- **On-demand single-SVG HTTPS fetching** and local LRU + pinned caching (zero unused icons stored).
- **Deterministic XML allowlist SVG sanitization** and automatic dark-background normalization (e.g., Game-icons `#000` canvas stripping).
- **Optional Pluggable Local AI Inspector** using on-device **LiteRT-LM** (`Gemma 4 E2B`, `Gemma 4 E4B`, `North Micro Vision`, or user-picked `.litertlm` files) or an optional user-configured LAN vision endpoint (disabled and blank by default).
- Full conformance with the open `ACTION_ICON_PACK`, `ACTION_PICK_ICON` (**Use in Banner Printer** when opened from Thermal Banner Printer; **Share Icon** when opened standalone), and read-only `ContentProvider` (`openFile` + `openAssetFile`) v1 contract.

---

## About This Project

This is an **Antigravity AI-coded companion utility** built for personal use alongside Thermal Banner Printer. It is unaffiliated with any icon library maintainer or printer manufacturer.

> **Security Note:** Prebuilt APKs are provided via GitHub Releases with SHA-256 checksums for convenience; inspect the source and verify signatures or build from source if you do not trust third-party binaries.

---

## Included Open-Source Icon Libraries & Licenses

Only metadata (names, categories, tags, and paths) is indexed offline in the APK; individual SVGs are fetched on demand from public repositories/Iconify CDN and retain their respective upstream licenses:

| Library | Upstream Repository | License (SPDX) | Attribution Required |
| :--- | :--- | :--- | :--- |
| **Game-icons.net** | `game-icons/icons` | `CC-BY-3.0` | Yes |
| **Pictogrammers / MDI** | `Templarian/MaterialDesign` | `Apache-2.0` | Notice |
| **Tabler Icons** | `tabler/tabler-icons` | `MIT` | Notice |
| **Noto Emoji** | `googlefonts/noto-emoji` | `Apache-2.0` | Notice |
| **Phosphor Icons** | `phosphor-icons/core` | `MIT` | Notice |
| **Lucide** | `lucide-icons/lucide` | `ISC` | Notice |
| **Font Awesome 6 Free** | `FortAwesome/Font-Awesome` | `CC-BY-4.0` | Yes |
| **OpenMoji** | `hfg-gmuend/openmoji` | `CC-BY-SA-4.0` | Yes (ShareAlike) |

---

## Download & Obtainium Auto-Updates

Track and update directly in **[Obtainium](https://github.com/ImranR98/Obtainium)** using:
```text
https://github.com/creuzerm/ThermalBannerIcons
```
Every tagged release (`vX.Y.Z`) ships `ThermalBannerIcons-vX.Y.Z.apk` and `ThermalBannerIcons-vX.Y.Z.apk.sha256`. Releases made after December 23, 2026 also carry a GitHub build-provenance attestation: `gh attestation verify ThermalBannerIcons-vX.Y.Z.apk --repo creuzerm/ThermalBannerIcons`.

Releases are always signed with the same key, so Obtainium updates install in place; the release workflow fails rather than publish an APK signed with any other key.

> **Sideloading and Android developer verification:** Google has announced that certified Android devices will require sideloaded apps to come from verified developers, rolling out from 2026. This app is distributed outside Google Play, so check Google's current guidance on installing apps from unverified developers if a future Android update blocks installing or updating it.

---

## Optional Local AI Printability Inspector

AI inspection is **off by default** and never required to search, fetch, sanitize, or send icons to Thermal Banner Printer.

- **On-Device LiteRT-LM:** Download or pick a `.litertlm` model (e.g., `gemma-4-E2B-it.litertlm` ~2.48 GB, `gemma-4-E4B-it.litertlm` ~3.49 GB, or a custom `.litertlm` file) into app-private external storage (`Android/data/com.creuzerm.thermalbanner.icons/files/models/`). Uses Adreno OpenCL GPU acceleration with automatic CPU fallback.
- **Optional LAN Vision Endpoint:** Advanced settings allow pointing to a user-owned local Ollama (`/api/chat`) or OpenAI-compatible (`/v1/chat/completions`) vision server (blank and disabled by default). Its address and API key are kept out of Android backups and device transfers. Plain `http://` is accepted only for a server on your own network (a private or loopback IP address, `localhost`, a one-word host name, or a `.local`, `.lan`, `.home.arpa` or `.internal` name); anything else needs `https://`. Even on your own network, `http://` sends icons and the API key unencrypted, so prefer `https://` where the server supports it.
- **Download safety:** model downloads follow redirects only to `https://` addresses, and model file names cannot point outside the models folder.

### Smart Search & Context Seeding

- **Simple vs. Complex Routing:** When launched via `ACTION_PICK_ICON` with `EXTRA_CONTEXT_TEXT`, short single-line phrases (`≤ 4` words, `≤ 40` chars, no bullets/sentence punctuation) immediately populate and run **Regular Search**; complex multi-line or bulleted banners automatically trigger **AI Theme Search** only if an AI backend is configured and ready.
- **Concrete Icon-Noun AI Prompts & Keyword Chips:** AI Theme Search translates jokes, rules, idioms, and warnings into 6–10 concrete drawable single-word icon nouns, resolves each keyword with offline synonym fallback, interleaves top results round-robin across concepts, and displays clickable keyword chips for one-tap filtering.

---

## Building from Source

```powershell
# 1. Regenerate the compressed offline FTS4 index (requires Python 3.10+)
python scripts/build_icon_index.py

# 2. Configure local.properties with sdk.dir=... and run tests + builds
.\gradlew.bat clean testDebugUnitTest lintDebug assembleDebug assembleRelease --no-daemon
```

On Linux or macOS use `./gradlew` with the same tasks.

### CI & Releases
- **[CI](.github/workflows/ci.yml)** runs unit tests, Android Lint and debug/release builds on every push and pull request to `main`.
- **[Release](.github/workflows/release.yml)** runs on `v*` tags (or manual dispatch). It checks the tag looks like `vX.Y.Z` with minor and patch at 99 or below, fails if the signing secrets are missing, runs tests and lint, builds the signed APK, attests its provenance and publishes it with a `.sha256` file.
- Both workflows use a read-only token by default (the release job alone can write releases and attestations), don't keep checkout credentials, and pass tag names and secrets through environment variables rather than pasting them into scripts.

Open work is tracked in [TODO.md](TODO.md).
