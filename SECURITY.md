# Security policy

## Supported versions

Security fixes target the latest release and the `master` branch. Development snapshots
and debug APKs are not guaranteed to be production-ready.

## Reporting a vulnerability

Please use GitHub's private **Report a vulnerability** / Security Advisory feature for
the repository. Do not open a public issue containing an exploit, API key, screenshot or
private conversation text.

Include:

- Affected version and Android version
- Reproduction steps or a minimal proof of concept
- Whether screenshots, OCR text, API keys or network traffic are exposed
- Suggested mitigation, if known

## Extension trust boundary

Runtime extension APKs are trusted native code. They execute inside BrigLinK's process,
receive a host `Context`, and therefore inherit the app's UID, storage access, network
permissions and in-memory data. This is not a sandbox.

BrigLinK rejects extension packages unless they are:

1. signed by the same certificate as the installed host, or
2. signed by a SHA-256 certificate fingerprint explicitly reviewed and listed in
   `app/src/main/res/values/extension_trust.xml`, or
3. explicitly enabled by the user through the unverified third-party extension switch.

Do not install extension APKs from untrusted sources. Uninstall an extension immediately
if its provenance becomes uncertain. Runtime theme and DLC extensions are experimental.
After disabling unverified extensions, restart the app process to unload already
instantiated plugin code.

## Sensitive data

- Screenshots are processed in memory and must never be written to disk or logs.
- API keys are encrypted with Android Keystore AES-GCM and are excluded from backups.
- Cloud and AI engines receive OCR text only after user configuration.
- Extension code in the host process is inside the same trust boundary as the host and
  must be reviewed accordingly.
