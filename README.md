# JstMusic for Android

A lightweight native YouTube Music client: Kotlin, Jetpack Compose and Media3. It follows the behaviour of the iOS app
(`ytmusic-ios`) and is meant for sharing with a small group of friends.

Android 8.0 (API 26) or newer.

## Status

Version 0.1.0, a first release for testers: search, background playback, queue, shuffle, radio, synced lyrics and public
playlists. Download the APK from [Releases](https://github.com/satriadinatar/jstmusic-android/releases). It has only been
tested on an Android 16 emulator so far. [docs/STATUS.md](docs/STATUS.md) lists what works and what is next, and
[docs/DAFTAR-CEK-PENGUJI.md](docs/DAFTAR-CEK-PENGUJI.md) is the checklist for testers, in Indonesian.

## Modules

| Module | Responsibility |
|---|---|
| `:app` | Application, navigation, manual dependency wiring |
| `:core:model` | Data types and the interfaces between modules. No Android code |
| `:core:innertube` | YouTube Music requests and parsing |
| `:core:queue` | Queue and shuffle algorithms |
| `:core:lyrics` | Lyrics providers and LRC parsing |
| `:core:testing` | Fakes of the `:core:model` interfaces |
| `:core:ui` | Theme and shared composables |
| `:data` | Room database and local storage |
| `:playback` | Media3 service and the `PlayerController` that talks to it |
| `:feature:*` | Screens. They depend on interfaces, never on `:playback` or `:core:innertube` |

## Development

See [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) for setup and [docs/PLAYBACK.md](docs/PLAYBACK.md) for how playback works.

```bash
./gradlew test lint assembleDebug
```

## Security

- HTTPS only (TLS 1.2+); cleartext traffic is blocked by the network security config.
- Opening the lyrics sends the song's title, artist, length and video ID to unison.betterlyrics.org and, if needed, the
  title, artist and length to lrclib.net. Everything else goes to YouTube Music only.
- No backup or device transfer of app data.
- Stream URLs, cookies and authorization headers are never logged.
- No secrets, account data or signing keys in this repository. Report problems privately to the repository owner.

## License

[GPL-3.0](LICENSE). See [NOTICE.md](NOTICE.md) for attribution. Anyone who receives an APK is entitled to the matching
source code.

Not affiliated with YouTube or Google.
