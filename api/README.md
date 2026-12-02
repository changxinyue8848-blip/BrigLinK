# BrigLinK extension API

The `:api` module contains interfaces only. Extension APKs use it as a compile-time
dependency so the host remains the single provider of API classes at runtime.

```kotlin
dependencies {
    compileOnly(project(":api"))
}
```

When developing against a standalone copy of this repository, the extension and host
debug builds should be signed with the same certificate. Production third-party
extensions require a reviewed certificate fingerprint in
`app/src/main/res/values/extension_trust.xml`.

Do not add host implementation classes, API keys or Android permissions to this module.
Interface changes that remove or alter existing members require an API version bump in
`BrigLinkApi.kt`.
