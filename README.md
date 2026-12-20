# NB AutoConnect

An **unofficial** build of the [NetBird](https://netbird.io) Android client that adds **auto-connect**: the VPN connects or disconnects by itself depending on the Wi-Fi network or cellular connection you are on.

This project is not affiliated with, endorsed by or supported by NetBird GmbH. See [NOTICE.md](NOTICE.md) for licenses and the list of changes.

## Install

APKs are attached to the [releases](../../releases) and signed with this project's own key.

With [Obtainium](https://obtainium.imranr.dev/):

1. Add app and enter `https://github.com/Starzark/android-client-autoconnect`.
2. Leave **Include prereleases** off.

It installs **alongside the official NetBird app** (application ID `io.github.starzark.netbird.autoconnect`). It is not an update of the official app, and the two do not share settings or profiles. Only one of them can hold the Android VPN at a time.

## Server

The default management server is `https://api.netbird.io`. Change it in the app for a self-hosted server.

## Issues

Report problems with this build in this repository's [issues](../../issues). Do not send them to NetBird; they cannot support this build.

## Upstream

The code is based on [netbirdio/android-client](https://github.com/netbirdio/android-client) and tracks it through a git remote named `upstream`. Releases are tagged `v<upstream version>-ac.<n>`, for example `v0.6.5-ac.1`.

## Building

```
git clone --recurse-submodules https://github.com/Starzark/android-client-autoconnect.git
```

The Go library needs the toolchain described in [`build-android-lib.sh`](build-android-lib.sh); `.github/workflows/release-apk.yml` shows a full CI build.
