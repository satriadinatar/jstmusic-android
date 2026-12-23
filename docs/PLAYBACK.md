# How playback works

## The parts

| Class | Role |
|---|---|
| `MediaPlayerController` | The UI's side. Turns `PlayerController` calls into commands for the service and publishes `PlayerState` |
| `PlaybackService` | Owns the player and the media session, and wires the classes below |
| `QueueEngine` | Decides what plays next: radio, shuffle, endless playback, play history |
| `PlayerPlaylist` | Edits ExoPlayer's playlist around the current song |
| `PlaybackRecovery`, `FailurePolicy` | React to songs that fail and to a lost network |
| `ResolvingStreams` | Swaps song addresses for stream URLs |
| `EndlessPlayer` | The player as controllers see it, where Next always works |

All queue logic runs in the service, so it works with the screen off and the UI closed. The reordering rules are plain
functions in `:core:queue`.

## From a tap to sound

1. The UI calls `PlayerController`. `MediaPlayerController` forwards that to `PlaybackService` over a Media3 session, in
   the order the calls were made, also when the connection is still being set up.
2. Each queued song is a `MediaItem` whose address is `jstmusic://track/<videoId>?format=HLS`, not a stream URL. Signed
   URLs expire, so they are fetched only when ExoPlayer starts loading the song.
3. `ResolvingStreams` swaps the address for the real URL on ExoPlayer's loader thread and caches the result for 20
   minutes. ExoPlayer loads the next song before the current one ends, so this also acts as the prefetch.

The service holds a CPU and Wi-Fi lock while playing, pauses when headphones are unplugged, and handles audio focus.

## The queue

ExoPlayer's playlist is the queue; there is no second copy. When the order changes, only the rows before and after the
current song are replaced, so the song being heard is never reloaded.

- **Radio.** `playWithRadio` starts the song at once and adds its radio when that arrives. A chip replaces the songs
  still to come.
- **Endless playback.** With repeat off, radio songs are added when fewer than 5 songs are left, leaving out songs
  already queued. If the queue runs out anyway, the end of the last song and the Next button wait for the radio and then
  move on.
- **Shuffle** cycles through off, shuffle and smart. Shuffle spreads artists and albums apart and moves recently played
  songs back. Smart adds a suggested song after every three. Off removes those and restores the original order; songs
  added since then follow at the end. Starting a new queue turns shuffle off.
- **History.** A song is recorded once it can be heard.

ExoPlayer's own shuffle mode is not used and not offered to other controllers.

## When something fails

| Situation | Reaction |
|---|---|
| A stream fails, for example because its URL expired (403) | Loads a fresh URL as progressive AAC, at the same position |
| It fails again at the same place, or YouTube Music refuses the song | Skips it. Stops when a fourth song in a row fails, or at once with repeat one |
| No network | Stays on the song, shows the connection error, and resumes when a network appears, unless paused |
| The server is unreachable although a network is reported | Tries again at once, then up to 5 times with growing delays |
| Radio or suggestions fail | Music goes on. The user sees a message only after asking for them |

Swiping the app away keeps the music playing. When paused or waiting for the network, the service stops.

Music goes on by itself only if the network returns within 10 minutes and no other app plays audio by then.

Media3 keeps the service in the foreground for 10 minutes after playback stops. After a longer network outage Android
may end the service, and the music does not come back by itself.

## Between the UI and the service

Standard actions are normal Media3 player commands. The rest are custom session commands (`SessionAction`): play with
radio, select a chip, cycle shuffle, reshuffle. Shuffle mode, chips and messages come back as session extras
(`EngineState`).

The service is not exported: the system, headsets and watches control it through the media session. Custom commands are accepted only from
this app's own package and user id, and media items only if they carry a `jstmusic://track/` address.
