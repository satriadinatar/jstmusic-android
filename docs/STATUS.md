# Status

Where the work stands, so anyone can pick it up. Update it with every milestone.

**Goal (v0.1.0):** a signed APK for friends, built by GitHub Actions and attached to a GitHub Release. Search, playback
in the background, notification and headset controls, queue, shuffle, radio, lyrics, and opening public playlists.
No Google sign-in and no account library.

## Done

- [x] Toolchain, module skeleton, contracts in `:core:model`, fakes
- [x] CI: unit tests, lint, debug APK
- [x] Stream resolver, catalog and lyrics, checked against live YouTube Music
- [x] Queue engine, radio, shuffle, retry; 10 instrumented playback tests pass on the API 36 emulator
- [x] Search, collection, Now Playing, queue and lyrics screens, wired together
- [x] Release signing and release workflow (a `v*` tag builds a draft release)
- [x] Minified, signed release build works on the emulator: search, play, radio, lyrics, shuffle, media keys, next song
      with the screen off
- [x] Recovery about 1 s after the network returns or changes (was about 65 s, because dead connections were reused)
- [x] End-to-end test of a local release build: a 493-song playlist, queue editing, rotation, process kill, swipe-away,
      150% font, dark theme, Indonesian, another app playing while the network returns
- [x] Independent review; its six main findings are fixed

## To do

- [ ] Tag `v0.1.0`, then repeat the end-to-end test with the CI-built APK
- [ ] History scan, then make the repository public and publish the release

## Decisions

- Tested on Android 16 (API 36) only. `minSdk` stays 26, but older versions are untested.
- Commits use a GitHub noreply address, because the repository will be public.
- Sign-in, Home, Charts, library and downloads are out of scope for v0.1.0.
