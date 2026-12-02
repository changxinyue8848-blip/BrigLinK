# Releasing BrigLinK

Debug APKs are for development only. Public releases should use a maintainer-controlled
keystore that is never committed.

## Create the local signing file

Create `keystore.properties` in the repository root:

```properties
storeFile=release-key.jks
storePassword=CHANGE_ME
keyAlias=briglink
keyPassword=CHANGE_ME
```

The file, `*.jks`, `*.keystore` and `keystore.properties` are ignored by Git. Keep an
offline backup of the keystore and credentials; losing them prevents Android upgrades for
existing users.

## Build and verify

```bash
python3 scripts/check_localizations.py
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
apksigner verify --verbose app/build/outputs/apk/release/app-release.apk
sha256sum app/build/outputs/apk/release/app-release.apk
```

Before publishing:

1. Test installation over the previous release.
2. Test capture, OCR, local and cloud translation, long paragraphs and all theme modes.
3. Confirm no API key, private screenshot or model weight is bundled.
4. Attach the APK and SHA-256 file to a GitHub Release.
5. Update `CHANGELOG.md` and `versionCode`/`versionName`.

The package ID `com.bubblelens.app` is retained intentionally so existing users can
upgrade without losing data.
