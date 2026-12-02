# Contributing to BrigLinK

Thanks for helping improve BrigLinK. Contributions to the Android app, translations,
themes, offline model catalog and extension API are welcome.

## Before you start

- Search existing issues and pull requests first.
- Never commit API keys, keystores, screenshots containing private conversations, or
  model weights.
- Keep changes focused. Separate localization, theme, model and behavioral changes
  into independent pull requests when practical.
- By contributing code, you agree that it is licensed under the repository's MIT
  license. Assets and model files may have different licenses; document them.

## Build and test

Requirements: JDK 17 and Android SDK 35.

```bash
python3 scripts/check_localizations.py
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
./gradlew :api:assembleDebug :sample-extension:assembleDebug
```

Before opening a pull request:

1. Run the commands above successfully.
2. Test the affected screen on a physical Android device when possible.
3. Add or update tests for parsing, segmentation, translation batching and extension
   contracts.
4. Update `README.md` or the detailed docs when behavior changes.

## Add or update a UI language

BrigLinK localizes the app interface separately from OCR and translation languages.

1. Add or edit `app/src/main/res/values-<language>/strings.xml`.
2. Keep every string key from the default `values/strings.xml`.
3. Preserve ordered placeholders such as `%1$s`, `%2$d` and `%%`.
4. Add the locale to `app/src/main/res/xml/locales_config.xml`.
5. Add the locale to the language selector in `MainActivity.kt`.
6. Run `python3 scripts/check_localizations.py`.
7. Check RTL layout for Arabic and other RTL languages.

Unsupported system locales fall back to English. UI strings create only a few dozen
kilobytes per language and never include translation model weights.

## Change the built-in theme

Source-level themes can change every visual resource:

- Colors: `app/src/main/res/values/colors.xml`
- Material theme and system bars: `app/src/main/res/values/themes.xml`
- Shapes and interaction states: `app/src/main/res/drawable/`
- Runtime default tokens: `api/src/main/kotlin/com/bubblelens/api/theme/ThemeTokens.kt`

Keep primary content readable and verify light/dark system bars, RTL layouts and the
floating card against bright and dark chat backgrounds.

The runtime `ThemeProvider` contract is experimental and currently covers the floating
bubble/card and runtime-drawn text. XML colors still require source edits.

## Add an offline model pack

1. Add an `OfflineModelPack` entry to
   `app/src/main/java/com/bubblelens/app/translate/offline/OfflineModelCatalog.kt`.
2. Use a stable unique `id`; changing it later resets user selection.
3. Provide the official source page, license and estimated size.
4. Provide SHA-256 checksums for ONNX weights.
5. Keep model files out of Git and GitHub Releases unless redistribution is explicitly
   allowed by the license.
6. Add tests for catalog lookup, language matching and checksum parsing.
7. Verify that the tokenizer and decoder wrapper support the model architecture.

NLLB-200 weights commonly use CC-BY-NC 4.0. They must remain user-downloaded or
user-imported and must not be hosted by the project for commercial distribution.

## Add a runtime extension

See `EXTENSIONS.md` and `sample-extension/`.

Runtime extensions are not sandboxed: their code executes in BrigLinK's process and has
the same Android UID and permissions. By default BrigLinK accepts only extensions signed
with the host certificate or an explicitly reviewed certificate fingerprint in
`app/src/main/res/values/extension_trust.xml`.

- Do not weaken the trust check just to load an arbitrary APK.
- Request review before adding a third-party signer fingerprint.
- Do not expose API keys in logs, exceptions, metadata or extension settings UI.
- Declare the minimum API version your extension actually requires.
- Keep extension IDs stable and reverse-DNS based.

For new API methods, prefer default implementations. Removing or changing existing API
members requires an API version increase.

## Security and privacy

- Screenshots must stay in memory and must never be written to app storage or logs.
- Network engines may receive OCR text only after explicit user configuration.
- API keys must continue to use Android Keystore-backed encryption.
- Redact tokens and personal content from bug reports.
- Report vulnerabilities according to `SECURITY.md`, not in a public issue.

## Pull requests

Describe the user-visible result, tests performed, device/Android version, privacy impact
and license implications. Small, reproducible pull requests are easiest to review.
