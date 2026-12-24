# TODO — Shared Work List

The one work list for this repository, shared by the owner and AI agents. Rules are in [AGENTS.md](AGENTS.md). This repository is public: no passwords, IP addresses, or personal details here.

To claim an item, put your name and branch next to it and push that change before starting. When done, move it to **Done** with the date.

## Needs the owner
- **Turn on Dependabot alerts and security updates** (Settings → Code security). They are off, so nothing warns about known problems in `litertlm-android`, `androidsvg-aar` or the AndroidX libraries.

## Security
- **Verify model downloads by checksum.** (Not done on 2026-12-24: the cloud agent couldn't reach Hugging Face to read the files' hashes.) Presets download from Hugging Face `resolve/main` URLs, which can change, and nothing checks the file beyond its size. Pin each preset to a commit (`resolve/<sha>`) and check a SHA-256 before using the file. The model is loaded by native LiteRT-LM code, so a tampered file matters.
- **Move models to internal storage.** On Android 8 and 9, `Android/data/.../files/models/` can be written by any app holding storage permission, so another app could swap a model. Moving to `filesDir` needs a one-time migration so users don't re-download gigabytes.
- **Narrow cleartext traffic.** `android:usesCleartextTraffic="true"` exists for `http://` LAN vision servers but applies to the whole app. Consider a network security config, and warn in Advanced settings when the LAN address is `http://` or not a private address, since the API key travels with each request.
- **`androidsvg-aar` 1.4** has had no release in years and parses SVGs from the internet. The sanitizer runs first; keep it that way and look for a maintained alternative.

## Maintenance
- **Toolchain refresh:** AGP 8.5.2, Gradle 8.7, `compileSdk`/`targetSdk` 34 and the AndroidX libraries are a year or more old (Kotlin is already 2.2.21). Update with ThermalBannerPrinter, PrintImposer and ezsign, which share the same setup.
- **Pin GitHub Actions to commit SHAs** (version in a comment). `.github/dependabot.yml` is in place and will keep the pins current.
- **Release concurrency key:** use `github.ref_name` instead of `github.ref` in `release.yml`'s `concurrency.group`, so a tag push and a manual run for the same tag share one group. PR #2 (release tag box), which edits the same file, is merged, so this can go in now.
- **Gradle wrapper checksum:** add `distributionSha256Sum` to `gradle/wrapper/gradle-wrapper.properties` from the official Gradle checksum page, ideally with the toolchain refresh.
- **Tests:** add a test for the picker flow (`ACTION_PICK_ICON` result) and for `openFile` on a real icon, which needs the FTS4 index to load under Robolectric.

## Done
- 2026-12-24 (`claude`): Added `.github/dependabot.yml`: one grouped pull request a month for GitHub Actions, and up to two for Gradle (build tools, libraries). Gradle ones are paused (`open-pull-requests-limit: 0`) until the toolchain refresh merges; set the limit to 5 in that change.
- 2026-12-24 (`claude`): Robolectric tests for `IconPackContentProvider`: types match the contract, every mode but read is refused, paths outside the contract open nothing, and writes throw.
- 2026-12-23 (`claude`): The manual release form no longer starts with `v1.0.0`, an already published release, in its tag box. The box is now empty and has to be filled in. Typing an old tag still replaces that release's files.
- 2026-12-23 (`claude`): Code and security review. Model download redirects must stay on HTTPS; model file names can't leave the models folder; the content provider refuses write modes; the LAN server's address and API key stay out of backups. Release workflow fails without signing secrets, runs lint, validates the tag, keeps passwords to the build step and attests provenance; both workflows use read-only tokens. Not tried on a device; verified by CI only.
