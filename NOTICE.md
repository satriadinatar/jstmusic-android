# Notice

JstMusic for Android is licensed under the GNU General Public License v3.0.

Parts of its logic (InnerTube client profiles, stream selection, dithered shuffle, lyrics lookup) are derived from
[ytm-rs](https://github.com/grapedjuice/ytm-rs) 0.4.2 by grapedjuice and contributors, also under GPL-3.0, by way of the
Swift port in `ytmusic-ios`. This project rewrote them in Kotlin in December 2026.

The APK contains these libraries, all under the [Apache License 2.0](app/src/main/assets/licenses/apache-2.0.txt):

- AndroidX, Jetpack Compose, Media3, Room: The Android Open Source Project
- Kotlin, kotlinx.coroutines, kotlinx.serialization, annotations: JetBrains
- OkHttp, Okio: Square
- Coil: Coil Contributors
- Guava, Accompanist: Google
- JSpecify: The JSpecify Authors

The app shows both licence texts under "About, privacy and licenses".

When you share an APK, also give the recipient access to the source code of that exact version, for example a source
archive of the Git tag it was built from.
