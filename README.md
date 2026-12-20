# NB AutoConnect

An **unofficial** build of the [NetBird](https://netbird.io) Android client that adds **auto-connect**: the VPN connects or disconnects by itself depending on the Wi-Fi network or cellular connection you are on.

This project is not affiliated with, endorsed by or supported by NetBird GmbH. See [NOTICE.md](NOTICE.md) for licenses and the list of changes.

## Install

APKs are attached to the [releases](../../releases) and signed with this project's own key.

With [Obtainium](https://obtainium.imranr.dev/):

1. Add app and enter `https://github.com/Starzark/android-client-autoconnect`.
2. Leave **Include prereleases** off.

It installs **alongside the official NetBird app** (application ID `io.github.starzark.netbird.autoconnect`). It is not an update of the official app, and the two do not share settings or profiles. Only one of them can hold the Android VPN at a time.

## Updates

Release builds can update themselves from this repository's GitHub releases:

- **Daily check.** Once a day, while a network connection is available, the app asks GitHub for the latest release. Drafts and prereleases are ignored. If the release is newer, a notification offers **Update**.
- **Check for updates** in Settings opens the update screen: check now, download, install, and the switch **Check for updates automatically** (on by default). Turn it off to stop the daily check; the manual check keeps working.
- **Safety.** The APK is downloaded over HTTPS from this repository's releases by Android's download manager, into the app's own storage, so a download keeps going if you leave the screen and you get a notification when it is ready. Before it can be installed the app checks that it is this app (same package name), signed with the same certificate as the installed copy, and newer. A file that fails is deleted and never installed. Android still asks you to confirm the installation, and may first ask you to allow this app to install apps.
- **The VPN drops.** Installing an update restarts the app, so an active VPN connection ends. Auto-connect monitoring is re-armed after the update when one of its triggers is on.
- **Network use.** The updater talks only to `api.github.com` (release check) and GitHub's download servers (the APK). Nothing else.

[Obtainium](https://obtainium.imranr.dev/) keeps working the same way; use either one, not both.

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
