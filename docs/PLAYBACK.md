# How playback works

1. The UI calls `PlayerController`. `MediaPlayerController` forwards that to `PlaybackService` over a Media3 session.
2. Each queued song is a `MediaItem` whose address is `jstmusic://track/<videoId>?format=HLS`, not a stream URL. Signed
   URLs expire, so they are fetched only when ExoPlayer starts loading the song.
3. `ResolvingStreams` swaps the address for the real URL on ExoPlayer's loader thread and caches the result for 20
   minutes. ExoPlayer loads the next song before the current one ends, so this also acts as the prefetch.
4. If a song fails as HLS, `PlaybackService` requests a fresh URL and retries it once as progressive AAC.

The service holds a CPU and Wi-Fi lock while playing, pauses when headphones are unplugged, and handles audio focus.
