# Notice

**NB AutoConnect is an unofficial build of the NetBird Android client. It is not affiliated with, endorsed by or supported by NetBird GmbH.** "NetBird" is a name of its respective owner; it is used here only to say what this software is based on. This build uses its own application ID, name and icon.

## Licenses

- **netbirdio/android-client** (this repository's base): GNU General Public License v3.0. See [`LICENSE`](LICENSE).
- **netbirdio/netbird** (the `netbird/` submodule, compiled into the app): BSD 3-Clause, Copyright (c) 2022-2026 NetBird GmbH & AUTHORS, except the `management/`, `signal/`, `relay/` and `combined/` directories, which are AGPLv3. The BSD-3 license text is attached to every release as `LICENSE-netbird-BSD3.txt` and lives in `netbird/LICENSE` in the source.
- Third-party libraries keep their own licenses.

## Modifications compared to upstream

This repository is a standalone copy of `netbirdio/android-client`, not a GitHub fork.

| Date | Change |
|------|--------|
| 2026-09-19 | Auto-connect feature (connect or disconnect by Wi-Fi network or cellular), by rehti02, from [netbirdio/android-client#274](https://github.com/netbirdio/android-client/pull/274). |
| 2026-12-09 to 2026-12-19 | Merged with upstream `main`; review fixes, manual-override and pause behaviour, status and Resume action, MDM `disableAutoConnect`. See [netbirdio/android-client#312](https://github.com/netbirdio/android-client/pull/312). |
| 2026-12-20 | Release setup: own application ID, app name and launcher icon, `AD_ID` permission removed, GitHub release workflow, README and this notice. |
| 2026-12-20 | `build-android-lib.sh`: the wireguard socket directory follows `NETBIRD_APPLICATION_ID` instead of being fixed to `io.netbird.client`. |
| 2026-12-20 | In-app updater from GitHub Releases, release builds only (`app/src/release`), plus one dependency line in `app/build.gradle.kts`. |
| 2026-12-20 | Release branding (`app/src/release`): app, notification and channel names read "NB AutoConnect" instead of "NetBird"; new orange launcher, notification and banner icons; updater logging (`NBUpdater`) and install-status handling. |
| 2026-12-20 | Release in-app branding (`app/src/release`): "NB AutoConnect" wordmark replaces the NetBird logo on Home, About and first-install; About screen shows the unofficial-build notice, GPLv3 license link and source link. |
| 2026-12-20 | Release: Quick Settings tile icon and the Cloud label logo replaced by the lightning ring (`app/src/release/res/drawable`). |

The full history is in the git log.

## Source code

The complete corresponding source of each released APK is this repository at the matching tag (for example `v0.6.5-ac.1`), together with the `netbird` submodule commit that tag pins.
