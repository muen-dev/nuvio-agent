# Third-party components

This app is GPL-3.0 (see [LICENSE](LICENSE)). It builds on the projects below. Libraries fetched from Maven repositories at build time are listed in `gradle/libs.versions.toml` and `app/build.gradle.kts`, each under its own licence.

## Upstream projects

| Project | Licence |
|---|---|
| [NuvioTV](https://github.com/NuvioMedia/NuvioTV) (NuvioMedia) | GPL-3.0 |
| [Nuvio + IPTV](https://github.com/homelessbrian/NuvioPlusIPTV) (homelessbrian) | GPL-3.0 |

## Prebuilt libraries in `app/libs/`

These binaries are carried over from upstream unchanged.

| File | What it is | Licence | Source |
|---|---|---|---|
| `lib-common-release.aar`, `lib-datasource-release.aar`, `lib-datasource-okhttp-release.aar`, `lib-exoplayer-release.aar`, `lib-exoplayer-hls-release.aar`, `lib-extractor-release.aar`, `lib-ui-release.aar` | NuvioMedia's fork of AndroidX Media3 (ExoPlayer) | Apache-2.0 | [androidx/media](https://github.com/androidx/media), NuvioMedia's fork |
| `lib-decoder-av1-release.aar`, `lib-decoder-iamf-release.aar`, `lib-decoder-mpegh-release.aar` | Media3 decoder extensions | Apache-2.0 (plus the bundled codec libraries' licences) | [androidx/media](https://github.com/androidx/media) |
| `lib-decoder-ffmpeg-release.aar` | Media3 FFmpeg audio decoder, built as described in `app/libs/README.md` | Apache-2.0 wrapper; FFmpeg is LGPL-2.1+ | [androidx/media](https://github.com/androidx/media/tree/release/libraries/decoder_ffmpeg), [FFmpeg](https://ffmpeg.org) |
| `nextlib-mediainfo-local.aar` | media info, with FFmpeg statically linked | FFmpeg LGPL-2.1+ | [anilbeesetti/nextlib](https://github.com/anilbeesetti/nextlib) |
| `nuvio-libass-release.aar` | libass subtitle renderer | ISC | [NuvioMedia/nuvio-libass](https://github.com/NuvioMedia), [libass](https://github.com/libass/libass) |
| `quickjs-kt-android-1.0.5-nuvio.aar` | QuickJS engine for plugins | MIT | [dokar3/quickjs-kt](https://github.com/dokar3/quickjs-kt) |
| `lib-nuvio-engine-android-0.1.6.aar` | NuvioMedia's playback engine | **not stated**; ask NuvioMedia | **source not located** |

If you hold the rights to one of these and the information is wrong, please open an issue.

## Data and artwork

Channel lists and logos from [iptv-org](https://github.com/iptv-org) (lists: Unlicense; logos belong to their owners) and [tv-logos](https://github.com/tv-logo/tv-logos). Sports, schedule and artwork data from ESPN, TheSportsDB, HockeyTech, MLB, sporting-events.org, TVmaze and TMDB, under their own terms. News stories and their pictures from the newsrooms' public YouTube feeds; they open in YouTube.

The stadium photo behind the Sports page (`app/src/main/res/drawable-nodpi/sports_backdrop.jpg`) is [A floodlit Stadium of Light](https://commons.wikimedia.org/wiki/File:A_floodlit_Stadium_of_Light_-_panoramio.jpg) by Mackem16_CVB, [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0), cropped and darkened; the edited picture is under the same licence.
