# TODO — Shared Work List

The one work list for this repository, shared by the owner and AI agents. Rules are in [AGENTS.md](AGENTS.md). This repository is public: no passwords, IP addresses, or personal details here.

To claim an item, put your name and branch next to it and push that change before starting. When done, move it to **Done** with the date.

## Needs the owner
- **Turn on Dependabot alerts and security updates** (Settings → Code security). They are off, so nothing warns about known problems in `litertlm-android`, `androidsvg-aar` or the AndroidX libraries.

## Security
- **Verify model downloads by checksum.** (Not done on 2026-12-24: the cloud agent couldn't reach Hugging Face to read the files' hashes.) Presets download from Hugging Face `resolve/main` URLs, which can change, and nothing checks the file beyond its size. Pin each preset to a commit (`resolve/<sha>`) and check a SHA-256 before using the file. The model is loaded by native LiteRT-LM code, so a tampered file matters.
- **Move models to internal storage.** On Android 8 and 9, `Android/data/.../files/models/` can be written by any app holding storage permission, so another app could swap a model. Moving to `filesDir` needs a one-time migration so users don't re-download gigabytes.
- **`androidsvg-aar` 1.4** has had no release in years and parses SVGs from the internet. The sanitizer runs first; keep it that way and look for a maintained alternative.

## Maintenance
- **Raise `targetSdk` above 34.** `targetSdk` stays at 34, which sideloading allows, because raising it changes behaviour. 35 makes every screen draw edge to edge; 36 turns on predictive back and ignores fixed orientation and size limits on large screens. Check the icon picker and model downloads on a phone afterwards.
- **Tests:** add a test for the picker flow (`ACTION_PICK_ICON` result) and for `openFile` on a real icon, which needs the FTS4 index to load under Robolectric.

## Done
- 2026-12-25 (`claude`): With the owner's OK, plain `http://` for the vision server is accepted only for an address on your own network (`LanUrlPolicy`: private and loopback IPs, `localhost`, one-word names, `.local`, `.lan`, `.home.arpa`, `.internal`); anything else must use `https://`, and the settings field says why. The app-wide `usesCleartextTraffic` stays, because Android's network security config can't name IP ranges; every other connection already requires HTTPS. Covered by `LanUrlPolicyTest`. Not tried on a phone.
- 2026-12-25 (`claude`): GitHub Actions pinned to full commit SHAs with the version in a comment; Dependabot keeps them current.
- 2026-12-24 (`claude`): Release concurrency key uses `github.ref_name`, so a tag push and a manual run for the same tag share one group (from a Codex review on PR #1).
- 2026-12-24 (`claude`): Debug builds have their own app ID (`.debug`), name and provider authority, so a test build installs beside the released app and leaves its data alone. The release keeps its app ID and authority; CI now checks both on the release APK. Not tried on a phone.
- 2026-12-24 (`claude`): Build tools and libraries updated and Gradle download checksum added: AGP 9.4.1, Gradle 9.8.1 (with checksum), Kotlin 2.5.0, `compileSdk` 37.2, Compose BOM 2026.12.00 and current AndroidX libraries. LiteRT-LM stays pinned at 0.16.1. Same versions as the other three Android repos. Not tried on a phone; verified by CI only.
- 2026-12-24 (`claude`): Added `.github/dependabot.yml`: one grouped pull request a month for GitHub Actions, and up to two for Gradle (build tools, libraries). The Gradle ones started with the build tools update.
- 2026-12-24 (`claude`): Robolectric tests for `IconPackContentProvider`: types match the contract, every mode but read is refused, paths outside the contract open nothing, and writes throw.
- 2026-12-23 (`claude`): The manual release form no longer starts with `v1.0.0`, an already published release, in its tag box. The box is now empty and has to be filled in. Typing an old tag still replaces that release's files.
- 2026-12-23 (`claude`): Code and security review. Model download redirects must stay on HTTPS; model file names can't leave the models folder; the content provider refuses write modes; the LAN server's address and API key stay out of backups. Release workflow fails without signing secrets, runs lint, validates the tag, keeps passwords to the build step and attests provenance; both workflows use read-only tokens. Not tried on a device; verified by CI only.
