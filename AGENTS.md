# Thermal Banner Icons — Project Invariants & Runbook
[Scope: com.creuzerm.thermalbanner.icons | Budget: <60 lines | Release: Obtainium APK + .sha256]

## Pinned Toolchain & LiteRT-LM ABI
- Pin Gradle `8.7` (`org.gradle.jvmargs=-Xmx4096m`), AGP `8.5.2`, Kotlin + Compose plugin `2.2.21`, `compileSdk = 34`, `buildToolsVersion = "34.0.0"`, and `com.google.ai.edge.litertlm:litertlm-android:0.16.1`.
- Keep OpenCL native libs (`libOpenCL.so`, `libOpenCL-car.so`, `libOpenCL-pixel.so`, `required="false"`) in `AndroidManifest.xml`.

## Offline FTS4 Index & Asset Packaging
- Keep the compressed index named `app/src/main/assets/icons_index.db.z` with `androidResources { noCompress += "z" }` (Android's `aapt2` strips `.gz` extensions during packaging).
- Use Android-native **`fts4`** (`USING fts4(content="icons", ..., tokenize=unicode61)`) rather than `fts5`, since stock/Samsung Android framework `SQLiteDatabase` omits `fts5`.
- Keep offline keyword search resilient via `searchIconsDetailed` (exact prefix FTS4 `AND` → plural-stemmed `AND` → offline synonyms `OR` → broad multi-word `OR` → `LIKE` fallback) with explicit **Regular Search** and **AI Search** buttons, keyboard `ImeAction.Search`, and a non-blank empty-state card so regular search always works with or without AI.
- Bump `ASSET_INDEX_VERSION` in `IconIndexDatabase.kt` whenever `icons_index.db.z` schema or rows change so installed devices unpack cleanly while preserving `cached_icons`.

## Plugin Contract, Sanitizer & Security
- `IconPackContentProvider` must remain strictly read-only and override **both** `openFile` and `openAssetFile` (`content read` invokes `openFile`).
- Gate `ACTION_PICK_ICON` picker mode on `callingActivity != null`; standalone launches must offer `ACTION_SEND` **Share Icon** instead of exiting via `setResult`.
- Enforce `CompanionSvgSanitizer` (JAXP allowlist, `currentColor` -> `#000000`, `1em` removal, Game-icons dark-background normalization) and Zip-Slip path checks before caching or serving any SVG.

## Optional Local AI & Zero-PII Rules
- AI inspection defaults to **Off**; `LanVisionConfig` defaults to disabled and blank (never hardcode personal LAN IPs, paths, or credentials).
- `ModelDownloadManager` must verify HTTP redirects, `downloaded >= total`, and conservative `minExpectedBytes` (below live Hugging Face `Content-Length`), and handle HTTP `416` by promoting `.part` when `existing == Content-Range` total or deleting `.part` and retrying from byte `0`.
- Keep `LiteRtLmIconBackend` `maxNumTokens = 2048` with a compact vision prompt (omitting raw SVG dumps when preview PNG bytes are attached) and a 4-step GPU/CPU fallback ladder.
- Verify changes with `.\gradlew.bat clean testDebugUnitTest lintDebug assembleDebug assembleRelease --no-daemon` (0 failures, 0 skipped).
