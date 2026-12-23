# JstMusic for Android

A lightweight native YouTube Music client: Kotlin, Jetpack Compose and Media3. It follows the behaviour of the iOS app
(`ytmusic-ios`) and is meant for sharing with a small group of friends.

Android 8.0 (API 26) or newer.

## Status

| Phase | Content | State |
|---|---|---|
| 0 | Module skeleton, contracts, CI, background playback spike | In progress |
| 1 | Search, stream resolving, background playback, mini player, Now Playing, basic queue | |
| 2 | Repeat, reorder, shuffle, Smart Shuffle, radio, prefetch, retry | |
| 3 | Synced lyrics | |
| 4 | Sign-in, Home, Charts, Library, history, playlists, likes | |
| 5 | Offline downloads, loudness normalisation, sleep timer | |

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
- No backup or device transfer of app data.
- Stream URLs, cookies and authorization headers are never logged.
- No secrets, account data or signing keys in this repository. Report problems privately to the repository owner.

## License

[GPL-3.0](LICENSE). See [NOTICE.md](NOTICE.md) for attribution. Anyone who receives an APK is entitled to the matching
source code.

Not affiliated with YouTube or Google.
