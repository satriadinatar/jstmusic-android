# Status

Where the work stands, so anyone can pick it up. Update it with every milestone.

**Goal (v0.1.0):** a signed APK for friends, built by GitHub Actions and attached to a GitHub Release. Search, playback
in the background, notification and headset controls, queue, shuffle, radio, lyrics, and opening public playlists.
No Google sign-in and no account library.

## Done

- [x] Toolchain, module skeleton, contracts in `:core:model`, fakes
- [x] CI: unit tests, lint, debug APK
- [x] Stream resolver, checked against live YouTube Music from a desktop

## To do

- [x] Playback spike on the API 36 emulator: a real song keeps playing and buffering with the screen off, the app in the
      background, and in forced deep Doze
- [ ] `:core:innertube` catalog, `:core:lyrics`
- [ ] `:core:queue`, radio, shuffle, retry in `:playback`
- [ ] Search, collection, Now Playing, queue and lyrics screens
- [ ] App wiring and navigation
- [ ] Release signing and release workflow
- [ ] End-to-end test of the CI-built APK on the emulator
- [ ] Independent review
- [ ] History scan, then make the repository public and publish the release

## Decisions

- Tested on Android 16 (API 36) only. `minSdk` stays 26, but older versions are untested.
- Commits use a GitHub noreply address, because the repository will be public.
- Sign-in, Home, Charts, library and downloads are out of scope for v0.1.0.
