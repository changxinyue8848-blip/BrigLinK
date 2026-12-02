# Privacy

BrigLinK captures the screen only after the user starts a MediaProjection session and taps
the floating button. Screenshot bitmaps are processed in memory and are never saved to
Photos, app cache, logs or backups.

## Network transfers

Local OCR and local translation stay on the device. When a cloud or AI engine is selected,
only OCR text is sent to the configured provider. Screenshots are not uploaded. Provider
pricing and privacy policies apply.

Model downloads request files from their documented official or mirror sources. Third-party
extensions may introduce additional network behavior; review the extension source and only
install trusted, signed extensions.

## API keys and settings

API keys are stored through Android Keystore-backed AES-GCM encryption. Android automatic
backup is disabled. Extension secrets use the same mechanism. Do not include API keys in
logs, bug reports or pull requests.

## Permissions

- `SYSTEM_ALERT_WINDOW`: floating button and translation card
- `FOREGROUND_SERVICE_MEDIA_PROJECTION`: screen capture session
- `POST_NOTIFICATIONS`: session status
- `INTERNET` and `ACCESS_NETWORK_STATE`: optional cloud translation and model downloads

MediaProjection consent is granted separately by the Android system.
