# Zennmux

Android terminal app scaffold (Kotlin + Jetpack Compose), package `com.zenn.zennmux`.
The app starts a persistent shell process per tab, bootstraps the official Termux
userspace on first launch, and configures the Termux main repository plus its CDN
mirror. The terminal transcript is capped in memory; command suggestions and
palette shortcuts are local, lightweight lists.

## Build

Install JDK 17, Android SDK Platform 35, and Gradle 8.9, then run:

```sh
gradle assembleDebug
```

The app targets API 34, has min API 24, and sets `VERSION_NAME=1.0.0` in
`gradle.properties`. Pass `-PversionCode=<positive integer>` for release builds.

## Signed releases

The GitHub Actions workflow publishes `Zennmux-v{versionName}.apk` when manually
run or when a `v*` tag is pushed. Configure `ZENNMUX_KEYSTORE_BASE64`,
`ZENNMUX_STORE_PASSWORD`, `ZENNMUX_KEY_ALIAS`, and `ZENNMUX_KEY_PASSWORD` as
repository Actions secrets. Keep the keystore and its passwords out of git; a
committed keystore with a public, fixed password would let anyone impersonate
future app updates.

## Current implementation boundaries

This initial app version provides a pipe-backed persistent shell, not a PTY.
It can run ordinary non-interactive commands, but full VT100/ANSI screen
emulation, reliable interactive programs (for example `vim`/`top`), true
terminal key modifiers, foreground-service lifetime management, shared-storage
integration, mini editor/file manager/settings, animated splash, dynamic repo
package autocomplete, and complete Termux `pkg` compatibility still require
additional implementation and device validation. The download and safe
archive extraction are implemented, but bootstrap execution and the package
manager must be verified on supported Android devices before claiming the
requested package-install acceptance tests.