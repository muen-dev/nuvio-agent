<div align="center">

# Nuvio Agent

**Nuvio for Android TV, with a TiviMate-style Live TV guide, a Sports hub, a Calendar, a News page, and a small HTTP API so scripts and assistants on your network can drive it.**

[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
[![Based on NuvioTV](https://img.shields.io/badge/based%20on-NuvioMedia%2FNuvioTV-8A2BE2)](https://github.com/NuvioMedia/NuvioTV)
[![Fork of Nuvio + IPTV](https://img.shields.io/badge/fork%20of-NuvioPlusIPTV-555)](https://github.com/homelessbrian/NuvioPlusIPTV)

</div>

> **Bring your own sources.** This app ships with **no channels, playlists, streaming sources or accounts**. A fresh install has only two public Stremio addons: Cinemeta (titles, posters and descriptions) and OpenSubtitles (subtitles). Neither one plays anything. You add your own IPTV subscription or M3U/Xtream login and your own Stremio-compatible addons inside the app. Nothing in this repository gives you access to any content.

Nuvio Agent is an unofficial fork of [Nuvio + IPTV](https://github.com/homelessbrian/NuvioPlusIPTV), which is itself a fork of [NuvioTV](https://github.com/NuvioMedia/NuvioTV). It is **not affiliated with or endorsed by NuvioMedia, the Nuvio + IPTV project or TiviMate**. Please report problems with this fork here, not upstream.

## Install the preview with Downloader

**Downloader by AFTVnews code: `4111077`** — enter it in Downloader to open the [Nuvio Agent 1.2.0-beta.7 (agent.2) preview release](https://github.com/muen-dev/nuvio-agent/releases/tag/v1.2.0-beta.7-agent.2), then choose the APK for your device. The `armeabi-v7a` APK is for most TV sticks and boxes (including the onn. 4K Pro); `arm64-v8a` is for 64-bit devices such as the NVIDIA Shield. Short URL: `aftv.news/4111077`.

This preview includes the restored full-screen player card/controls, the compact playlist-folder group tree, roomier guide cells, and the new one-line (8 rows, default) / two-line (7 rows) Guide Layout toggle.

## Screenshots

<!-- Taken on the Android TV emulator from a fresh build: no account, no playlist, default public catalog. -->
| Home | News |
|---|---|
| ![Home](docs/screenshots/home.png) | ![News](docs/screenshots/news.png) |
| **Sports** | **Settings** |
| ![Sports](docs/screenshots/sports.png) | ![Settings](docs/screenshots/settings.png) |

## What is in it

The Nuvio player for movies and series from addons you install, with profiles, plus what Nuvio + IPTV added:

- **Live TV**: M3U and Xtream Codes playlists, XMLTV guides, a TiviMate-style guide with a playlist and group panel, catch-up, recordings, favourites, a parental PIN.
- **Sports**: scores and schedules, and which of *your own* channels show each game.
- **Calendar**: new episodes of your shows and games in one list, plus movie releases if you add a TMDB key.

And what this fork adds:

- **News**: free public news channels from the community-maintained [iptv-org](https://github.com/iptv-org/iptv) lists, fetched at runtime. They are not bundled, and they can go offline at any time.
- **Agent API**: an optional HTTP API on your LAN (search, catalogs, streams, play, Live TV playlists, state) so a script or a voice assistant can drive the TV. It's off until you turn it on, and every TV makes its own key. See [docs/agent-api.md](docs/agent-api.md).
- **Smaller, quieter defaults**: no update checks and no crash reporting (see [Privacy](#privacy)).

## What works in which build

Some services only work if their app key is added when the app is built. You can't add those keys later in the app; TMDB and MDBList are the exceptions. "Prebuilt APK" means a download from this repository's [Releases](https://github.com/muen-dev/nuvio-agent/releases) page.

| Feature | Prebuilt APK | Your own build |
|---|---|---|
| Live TV, News | Yes | Yes |
| Sports, for leagues ESPN covers | Yes, but usually not over a VPN (see below) | Same |
| Trailers, when your addons provide them | Yes | Yes |
| Movies and series from addons you install | Yes | Yes |
| MDBList ratings | Yes, with your MDBList API key | Yes, with your MDBList API key |
| Nuvio account sign-in and synced profiles | Yes | Needs `NUVIO_SUPABASE_URL` and `NUVIO_SUPABASE_ANON_KEY` |
| TMDB cast and director pages, artwork, details, and movie release dates in Calendar | Yes, with your TMDB API key | Yes, with your TMDB API key (in the app or as `TMDB_API_KEY`) |
| Trakt (watch history and lists) | No | Needs `TRAKT_CLIENT_ID` and `TRAKT_CLIENT_SECRET` |
| Simkl (watch tracking, similar to Trakt) | No | Needs `SIMKL_CLIENT_ID` |
| MDBList sign-in (watch history sync) | No | Needs `MDBLIST_CLIENT_ID` |
| Linking a Torbox account directly (experimental) | Yes | Yes |
| Linking a Premiumize account directly (experimental) | No | Needs `PREMIUMIZE_CLIENT_ID` |
| Google Drive backup | No | Needs `GOOGLE_DRIVE_CLIENT_ID` and `GOOGLE_DRIVE_CLIENT_SECRET` |
| Agent API | Yes, once you turn it on | Yes, once you turn it on |
| Dolby Vision Profile 7 conversion | No | On if you start from `local.example.properties` |
| Automatic updates | No | No |

The table covers what's built into the app. Addons are separate: if you install an addon that provides TMDB details or lists, for example, it works in any build.

**Sports and VPNs:** ESPN, the main source for Sports, refuses requests from many VPN addresses. If teams and scores don't load, turn your VPN off, or let this app bypass it. Some leagues ESPN doesn't cover are missing too, because Nuvio + IPTV now keeps those files for its own builds.

Without a Nuvio account, profiles still work but stay on that TV. Debrid services are usually set up in your addon, not in this app. The two direct links in the table are optional, and nothing is connected until you sign in.

## Devices

| Tested on | Android | APK |
|---|---|---|
| onn. 4K Pro (Google TV) | 14 (API 34) | `armeabi-v7a` |
| onn. 4K Plus (Google TV) | 14 (API 34) | `armeabi-v7a` |
| Android TV emulator | 16 (API 36) | `arm64-v8a` |

Requires Android 7.0 (API 24) or newer. Other Android TV, Google TV and Fire TV devices should work but are untested.

**This is a TV app and needs a remote.** It isn't designed for phones, tablets or touch. For Android phones, see [Nuvio + IPTV Mobile](https://github.com/homelessbrian/NuvioPlusIPTV-Mobile) or the official [Nuvio Mobile](https://github.com/NuvioMedia/NuvioMobile).

Not sure which APK? Run `adb shell getprop ro.product.cpu.abi` against the device, or use the `universal` APK.

## Installing

When a prebuilt APK is available, it's on the [Releases](https://github.com/muen-dev/nuvio-agent/releases) page. Otherwise, [build your own](#building).

```bash
adb connect <tv-ip>:5555
```

```bash
adb install -r <downloaded-file>.apk
```

The app doesn't check for updates, so watch the Releases page for new versions and install them over the old one. A prebuilt APK and one you built yourself are signed with different keys. Switching between them means uninstalling first, which erases the app's data on that TV.

## Building

You need:

- JDK 17
- Android SDK 36, NDK `29.0.14206865`, CMake `3.22.1` (install from Android Studio's SDK Manager)
- A checkout path **without spaces**, because native code may not build from one that has them. `scripts/build-local.sh` copies the tree to `~/nuvio-build` automatically if needed.

```bash
git clone https://github.com/muen-dev/nuvio-agent.git
```

```bash
cd nuvio-agent && cp local.example.properties local.properties
```

Edit `local.properties`: set `sdk.dir` to your Android SDK. Everything else is optional. Add any keys you want from [What works in which build](#what-works-in-which-build). Then:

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

1. **Sign in or skip.** Sign in with your Nuvio account to bring over your profiles, or choose **Continue without account**. If you built the app without the Nuvio account settings, this screen shows "QR unavailable"; that's expected, so continue without an account. Then pick a layout.
2. **Live TV**: in Settings → Live TV, add your provider's M3U playlist or Xtream Codes login, and a TV guide (EPG) source if you have one. **Add From Your Phone** lets you paste them on your phone instead of typing with the remote.
3. **Movies and series**: in Settings → Addons, add your own Stremio-compatible addon URLs (for example `<your-stremio-addon-url>/manifest.json`).
4. **TMDB** (optional): in Settings → Integrations → TMDB, add a free [TMDB API key](https://www.themoviedb.org/settings/api) for cast and director pages, artwork and details.
5. **Other accounts**: connect the ones your build supports in Settings. See [What works in which build](#what-works-in-which-build).
6. **Agent API** (optional): turn it on in Settings → Integrations → Agent API, then scan the code with your phone to copy the address and key. See [docs/agent-api.md](docs/agent-api.md).

**Where do I get playlists?** From your own IPTV provider, or from the public, legal lists maintained by [iptv-org](https://github.com/iptv-org/iptv). This project does not provide, recommend or link to any other sources.

Remote control reference: [CONTROLS.md](CONTROLS.md).

## Privacy

Nothing is sent anywhere by this project's authors. The app talks to these services, and only for the features you use:

| Service | When | What it receives |
|---|---|---|
| Your IPTV provider, addons, debrid | when you add and use them | whatever those services normally receive |
| [iptv-org](https://iptv-org.github.io) (GitHub Pages) | opening News; channel logos | ordinary web requests |
| Cinemeta, OpenSubtitles (the two default addons) | browsing titles; looking up subtitles | ordinary web requests, including the title you're viewing |
| TMDB, YouTube | artwork, metadata, trailers (most of it only with a TMDB key) | ordinary web requests |
| ESPN, TheSportsDB, MLB, HockeyTech, TVmaze, sporting-events.org | Sports and Calendar | ordinary web requests |
| Torbox, MDBList, Trakt, Simkl, Premiumize | only if you connect them, in builds that support them | what those services need for sync |
| Nuvio's account server (`nuvio.tv`, run by NuvioMedia) | only if you sign in to a Nuvio account | your Nuvio sign-in and sync data, as in official Nuvio |
| Google Drive | only if you connect it (and set your own OAuth client) | your Live TV backup |
| cutt.ly | only when you enter a plugin short code | the short code |
| Sentry | **never, unless you set your own `SENTRY_DSN`** at build time | crash reports without personal data, screenshots or view hierarchy |
| Agent API | **off until you turn it on** | listens on your LAN only; every request needs that TV's key |

Not included: Nuvio + IPTV's built-in VPN (use your own VPN app if you want one), in-app update checks, and Nuvio + IPTV's "Setup Sync" service, so your Live TV setup doesn't sync with that app. If you run your own sync service, set `LIVETV_CLOUD_URL` when you build.

## Contributing and security

Pull requests are welcome; see [CONTRIBUTING.md](CONTRIBUTING.md). To report a vulnerability privately, see [SECURITY.md](SECURITY.md).

## Credits

- **[NuvioTV](https://github.com/NuvioMedia/NuvioTV)** by the NuvioMedia team, the app this is built on.
- **[Nuvio + IPTV](https://github.com/homelessbrian/NuvioPlusIPTV)** by homelessbrian: Live TV, Sports, Calendar and much more that this fork carries.
- Channel lists and logos from **[iptv-org](https://github.com/iptv-org)** and **[tv-logos](https://github.com/tv-logo/tv-logos)**; sports data from ESPN, TheSportsDB, HockeyTech, MLB and sporting-events.org; schedules from TVmaze; artwork from TMDB. Not affiliated with any of them; names and logos belong to their owners.
- Bundled third-party libraries and their licences: [THIRD-PARTY.md](THIRD-PARTY.md).

## Legal

This app is a client-side player. It does not host, store or distribute any media and ships with no channels, playlists or streaming sources. Only use sources you own or are authorized to access. Community playlists such as iptv-org's are maintained by others and may change or go offline at any time.

Provided **as is, without warranty of any kind**. Licensed under the **GNU General Public License v3.0**, like NuvioTV and Nuvio + IPTV; see [LICENSE](LICENSE). The source for every build is this repository.
