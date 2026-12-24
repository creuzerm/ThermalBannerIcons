# Thermal Banner Icons — Project Invariants & Runbook
[Scope: com.creuzerm.thermalbanner.icons | Budget: <60 lines | Release: Obtainium APK + .sha256 + attestation]

## Working Together
- This file is the single source of agent rules (Claude, Antigravity and others). `TODO.md` is the only work list: claim an item before starting, work on a topic branch, and update `TODO.md` in the same change. Say plainly what was not tried on a real device.

## Pinned Toolchain & LiteRT-LM ABI
- Pin Gradle `9.8.1` (`org.gradle.jvmargs=-Xmx4096m`), AGP `9.4.1`, Kotlin + Compose plugin `2.5.0`, `compileSdk` 37.2, `buildToolsVersion = "36.0.0"`, and `com.google.ai.edge.litertlm:litertlm-android:0.16.1`.
- Keep OpenCL native libs (`libOpenCL.so`, `libOpenCL-car.so`, `libOpenCL-pixel.so`, `required="false"`) in `AndroidManifest.xml`.

## Offline FTS4 Index & Asset Packaging
- Keep the compressed index named `app/src/main/assets/icons_index.db.z` with `androidResources { noCompress += "z" }` (Android's `aapt2` strips `.gz` extensions during packaging).
- Use Android-native **`fts4`** (`USING fts4(content="icons", ..., tokenize=unicode61)`) rather than `fts5`, since stock/Samsung Android framework `SQLiteDatabase` omits `fts5`.
- Keep offline keyword search resilient via `searchIconsDetailed` (stop-word/contraction filtering, non-`library_id` ranked FTS4 `AND` → plural-stemmed `AND` → interleaved offline synonyms → interleaved broad terms → `LIKE` fallback) with explicit **Regular Search** and **AI Search** buttons, keyboard `ImeAction.Search`, and a non-blank empty-state card so regular search always works with or without AI.
- Handle `IconPluginContract.EXTRA_CONTEXT_TEXT` in `MainActivity` via `IconSearchQueryHelper.planContextSeed`: short simple phrases seed **Regular Search** directly; complex multi-line/sentence text auto-triggers **AI Search** only when an AI backend is ready (no-op when AI is unconfigured/off) and merges per-keyword hits round-robin via `interleaveIconGroups` (covered in `IconSearchAndSeedingTddTest`).
- Bump `ASSET_INDEX_VERSION` in `IconIndexDatabase.kt` whenever `icons_index.db.z` schema or rows change so installed devices unpack cleanly while preserving `cached_icons`.

## Plugin Contract, Sanitizer & Security
- `IconPackContentProvider` must remain strictly read-only and override **both** `openFile` and `openAssetFile` (`content read` invokes `openFile`).
- The provider authority is `${applicationId}.provider` in the manifest and `IconPluginContract.AUTHORITY`. In a release it must stay `com.creuzerm.thermalbanner.icons.provider` (CI checks it). Debug builds use the `.debug` app ID so they install beside a release.
- Gate `ACTION_PICK_ICON` picker mode on `callingActivity != null`; standalone launches must offer `ACTION_SEND` **Share Icon** instead of exiting via `setResult`.
- Enforce `CompanionSvgSanitizer` (JAXP allowlist, `currentColor` -> `#000000`, `1em` removal, Game-icons dark-background normalization) and Zip-Slip path checks before caching or serving any SVG.

## Optional Local AI & Zero-PII Rules
- AI inspection defaults to **Off**; `LanVisionConfig` defaults to disabled and blank (never hardcode personal LAN IPs, paths, or credentials).
- `ModelDownloadManager` must follow redirects only to `https://` (`resolveRedirectUrl`; the app allows cleartext for the LAN server, so this is the only guard against a downgraded download), accept only plain model file names (`isSafeModelFileName`), verify `downloaded >= total`, and conservative `minExpectedBytes` (below live Hugging Face `Content-Length`), and handle HTTP `416` by promoting `.part` when `existing == Content-Range` total or deleting `.part` and retrying from byte `0`.
- Keep `companion_ai_prefs.xml` (LAN URL and API key) excluded from backup and device transfer in `res/xml/backup_rules.xml` and `data_extraction_rules.xml`.
- Keep `LiteRtLmIconBackend` `maxNumTokens = 2048` with a compact vision prompt (omitting raw SVG dumps when preview PNG bytes are attached) and a 4-step GPU/CPU fallback ladder.
- Workflows default to `permissions: contents: read`, grant write scopes per job, check out with `persist-credentials: false`, pass `${{ }}` values into `run:` through `env:`, and give signing secrets only to the build step. `release.yml` must fail without signing secrets.
- Verify changes with `.\gradlew.bat clean testDebugUnitTest lintDebug assembleDebug assembleRelease --no-daemon` (0 failures, 0 skipped).
