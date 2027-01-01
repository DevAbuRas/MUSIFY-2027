# MUSIFY bundled music library

MUSIFY reads its built-in offline library from:

- `app/src/main/assets/catalog.json`
- Audio files referenced by the JSON under `app/src/main/assets/music/`

## Add another song

1. Copy an audio file (MP3, M4A, WAV, or another Media3-supported format) into `app/src/main/assets/music/`.
2. Add one object to the `tracks` array in `catalog.json`:

```json
{
  "id": "my-song-001",
  "title": "Song title",
  "artist": "Artist",
  "album": "Album",
  "file": "music/my-song.mp3",
  "durationMs": 185000,
  "language": "ar"
}
```

3. Push the change to the `main` branch. GitHub Actions builds a new APK with the audio file embedded. It is then available offline without requesting storage permission.

The app combines these bundled tracks with audio found on the device. Bundled track IDs are generated from their JSON order, so keep the order stable when changing a library that already has saved favorites or playlists.

## Demo track

The build workflow runs `tools/generate_demo_music.py` to create a short original, procedural Yemeni-inspired instrumental sample at `app/src/main/assets/music/yemeni_oud_demo.wav`. It is a new synthesized demo, not a recording or copy of an existing song.

## Arabic font and app icon

The workflow downloads Noto Kufi Arabic from Google Fonts under the SIL Open Font License, bundles it in the app, and applies it as the Compose typography. The launcher icon is an adaptive vector icon in `app/src/main/res`.
