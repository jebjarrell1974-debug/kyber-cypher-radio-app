# Kyber Cypher Radio for Android

One station, live. Plays in the background and in the car, shows what's on, and draws the music.

- Kotlin, Jetpack Compose, AndroidX Media3
- `visual/` and `assets/looks/` hold the visualizer. Every look is an original shader.
- `audio/` holds the ten band equalizer and the tap that feeds the visuals from the sound that is already playing
- GitHub builds and tests every push. The release file leaves here unsigned: the signing key is never stored in this repo or on GitHub.

Fonts are Chakra Petch and Barlow, both under the SIL Open Font License (see `licenses/`).
