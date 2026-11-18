<div align="center">

# Nuvio Agent

**Nuvio for Android TV, with a TiviMate-style Live TV guide, a Sports hub, a Calendar, a News page, a built-in VPN, and a small HTTP API so scripts and assistants on your network can drive it.**

[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
[![Based on NuvioTV](https://img.shields.io/badge/based%20on-NuvioMedia%2FNuvioTV-8A2BE2)](https://github.com/NuvioMedia/NuvioTV)
[![Fork of Nuvio + IPTV](https://img.shields.io/badge/fork%20of-NuvioPlusIPTV-555)](https://github.com/homelessbrian/NuvioPlusIPTV)

</div>

> **Bring your own everything.** This app ships with **no channels, playlists, addons or accounts**. You add your own IPTV subscription or M3U/Xtream login, your own Stremio-compatible addons, and (optionally) your own debrid, Trakt, Simkl or MDBList accounts, all inside the app. Nothing in this repository gives you access to any content.

Nuvio Agent is an unofficial fork of [Nuvio + IPTV](https://github.com/homelessbrian/NuvioPlusIPTV), which is itself a fork of [NuvioTV](https://github.com/NuvioMedia/NuvioTV). It is **not affiliated with or endorsed by NuvioMedia, the Nuvio + IPTV project or TiviMate**. Please report problems with this fork here, not upstream.

## Screenshots

<!-- Taken on the Android TV emulator from a fresh build: no account, no playlist, default public catalog. -->
| Home | News |
|---|---|
| ![Home](docs/screenshots/home.png) | ![News](docs/screenshots/news.png) |
| **Sports** | **Settings** |
| ![Sports](docs/screenshots/sports.png) | ![Settings](docs/screenshots/settings.png) |

## What is in it

Everything in Nuvio (addon-based movies and series, profiles, trailers, Trakt/Simkl/MDBList, debrid), plus what Nuvio + IPTV added:

- **Live TV**: M3U and Xtream Codes playlists, XMLTV guides, a TiviMate-style guide with a playlist and group panel, catch-up, recordings, favourites, a parental PIN.
- **Sports**: scores and schedules, and which of *your own* channels show each game.
- **Calendar**: new episodes of your shows, movie releases and games in one list.
- **Built-in VPN**: WireGuard and OpenVPN profiles that protect playback only (by [ghbarker](https://github.com/ghbarker)).

And what this fork adds:

- **News**: free public news channels from the community-maintained [iptv-org](https://github.com/iptv-org/iptv) lists, fetched at runtime. They are not bundled, and they can go offline at any time.
- **Agent API**: an optional HTTP API on your LAN (search, catalogs, streams, play, Live TV playlists, state) so a script or a voice assistant can drive the TV. Off unless you set a token. See [docs/agent-api.md](docs/agent-api.md).
- **Smaller, quieter defaults**: no update checks, no crash reporting and no cloud sync unless you configure your own (see [Privacy](#privacy)).

## Devices

| Tested on | Android | APK |
|---|---|---|
| onn. 4K Pro (Google TV) | 14 (API 34) | `armeabi-v7a` |
| Android TV emulator | 16 (API 36) | `arm64-v8a` |

Requires Android 7.0 (API 24) or newer. Other Android TV, Google TV and Fire TV devices should work but are untested. Not sure which APK? Run `adb shell getprop ro.product.cpu.abi` against the device, or use the `universal` APK.

There are no prebuilt downloads. You build your own copy, which also means your keys stay yours.

## Building

You need:

- JDK 17
- Android SDK 36, NDK `29.0.14206865`, CMake `3.22.1` (install from Android Studio's SDK Manager)
- Go on your `PATH` (the build pins Go 1.27.3 through `GOTOOLCHAIN` and downloads it if needed)
- A checkout path **without spaces**: the native VPN code cannot build from one. `scripts/build-local.sh` copies the tree to `~/nuvio-build` automatically if needed.

```bash
git clone https://github.com/muen-dev/nuvio-agent.git
```

```bash
cd nuvio-agent && cp local.example.properties local.properties
```

Edit `local.properties`: set `sdk.dir` to your Android SDK. Everything else is optional and documented in the file. Then:

```bash
scripts/build-local.sh
```

APKs land in `app/build/outputs/apk/full/release/`. To build and install on a device in one go:

```bash
scripts/build-local.sh install emulator-5554
```

(For a TV, use its `adb connect` address, for example `192.168.x.y:5555`; the script picks the APK for the device's ABI.)

### Signing

With no keystore configured, the build signs with the Android debug key and prints a warning. That is fine for installing on your own TV. To sign with your own key:

```bash
keytool -genkeypair -v -keystore ../my-release.jks -alias agent -keyalg RSA -keysize 4096 -validity 10000
```

Then fill in the four `NUVIO_RELEASE_*` lines in `local.properties` (the path is relative to `app/`). **Never commit the keystore or its passwords.** Android only installs an update signed with the same key as the installed app, so pick one key and keep it: switching keys means uninstalling, which erases the app's data on that TV.

## First run

1. The first screen offers a Nuvio account sign-in. A build without `NUVIO_SUPABASE_URL` / `NUVIO_SUPABASE_ANON_KEY` shows "QR unavailable" there; that is expected. Choose **Continue without account** (everything except Nuvio account sync works), then pick a layout.
2. **Live TV**: Settings → Live TV → *Add M3U Playlist* or *Add Xtream Codes Login*, with your own provider's details. Optionally *Add EPG Source*.
3. **Movies and series**: Settings → Addons, add your own Stremio-compatible addon URLs (for example `<your-stremio-addon-url>/manifest.json`).
4. **Optional accounts**: debrid, Trakt, Simkl, MDBList, all under Settings.
5. **Agent API (optional)**: set `AGENT_API_TOKEN` in `local.properties` before building, then send `Authorization: Bearer <your-token>` to `http://<tv-ip>:<AGENT_API_PORT>/v1/health`.

**Where do I get playlists?** From your own IPTV provider, or from the public, legal lists maintained by [iptv-org](https://github.com/iptv-org/iptv). This project does not provide, recommend or link to any other sources.

Remote control reference: [CONTROLS.md](CONTROLS.md).

## Privacy

Nothing is sent anywhere by this project's authors. The app talks to these services, and only for the features you use:

| Service | When | What it receives |
|---|---|---|
| Your IPTV provider, addons, debrid | when you add and use them | whatever those services normally receive |
| [iptv-org](https://iptv-org.github.io) (GitHub Pages) | opening News; channel logos | ordinary web requests |
| TMDB, YouTube | artwork, metadata, trailers | ordinary web requests (your own `TMDB_API_KEY` if set) |
| ESPN, TheSportsDB, MLB, HockeyTech, TVmaze, sporting-events.org | Sports and Calendar | ordinary web requests |
| Trakt, Simkl, MDBList, Premiumize, TorBox | only if you sign in | what those services need for sync |
| Nuvio's account server (`nuvio.tv`, run by NuvioMedia) | only if you sign in to a Nuvio account | your Nuvio sign-in and sync data, as in official Nuvio |
| Google Drive | only if you connect it (and set your own OAuth client) | your Live TV backup |
| cutt.ly | only when you enter a plugin short code | the short code |
| Sentry | **never, unless you set your own `SENTRY_DSN`** at build time | crash reports without personal data, screenshots or view hierarchy |
| Agent API | **off unless you set `AGENT_API_TOKEN`** | listens on your LAN only; every request needs the token |

Not included in this fork's default build: in-app update checks, and the upstream fork's "Setup Sync" service (set `LIVETV_CLOUD_URL` to a service you run if you want it).

## Contributing and security

Pull requests are welcome; see [CONTRIBUTING.md](CONTRIBUTING.md). To report a vulnerability privately, see [SECURITY.md](SECURITY.md).

## Credits

- **[NuvioTV](https://github.com/NuvioMedia/NuvioTV)** by the NuvioMedia team, the app this is built on.
- **[Nuvio + IPTV](https://github.com/homelessbrian/NuvioPlusIPTV)** by homelessbrian: Live TV, Sports, Calendar and much more that this fork carries.
- **[ghbarker](https://github.com/ghbarker)**: the built-in VPN.
- Channel lists and logos from **[iptv-org](https://github.com/iptv-org)** and **[tv-logos](https://github.com/tv-logo/tv-logos)**; sports data from ESPN, TheSportsDB, HockeyTech, MLB and sporting-events.org; schedules from TVmaze; artwork from TMDB. Not affiliated with any of them; names and logos belong to their owners.
- Bundled third-party libraries and their licences: [THIRD-PARTY.md](THIRD-PARTY.md).

## Legal

This app is a client-side player. It does not host, store or distribute any media and ships with no channels, playlists or content sources. Only use sources you own or are authorized to access. Community playlists such as iptv-org's are maintained by others and may change or go offline at any time.

Provided **as is, without warranty of any kind**. Licensed under the **GNU General Public License v3.0**, like NuvioTV and Nuvio + IPTV; see [LICENSE](LICENSE). The source for every build is this repository.
