# PULSE

**One app for everything you watch, hear and read.**

PULSE is a unified Android multimedia hub with a premium dark interface, built as a
smart hybrid: a native Android core (Media3, yt-dlp engine, foreground services,
MediaStore integration) driving a WebView-rendered UI that feels completely native.

```
┌──────────────────────────────────────────────────────────────┐
│                        PULSE  hybrid core                     │
├──────────────────────────────────────────────────────────────┤
│  WebView UI (assets/pulse)          Native Android (Kotlin)   │
│  ┌────────────────────────┐        ┌───────────────────────┐ │
│  │ index.html + pulse.css │◄──────►│  PulseNativeBridge    │ │
│  │ env.js · ui.js · app.js│  JS    │  (JS ↔ native API)    │ │
│  │ views/*.js (9 screens) │  eval  │                       │ │
│  └────────────────────────┘        │  MediaStoreLib        │ │
│                                    │  BookSources          │ │
│  pulse.local resources             │  (CBZ / PDF / EPUB)   │ │
│  ┌────────────────────────┐        │                       │ │
│  │ /art/album  /art/video │        │  Ytdlp · Downloads    │ │
│  │ /book/…     /proxy     │        │  Providers (CSX)      │ │
│  └────────────────────────┘        │                       │ │
│                                    │  PulsePlaybackService │ │
│  PlayerActivity (video)            │  (Media3 + session)   │ │
│  immersive gesture controls        │  PlayerActivity       │ │
└──────────────────────────────────────────────────────────────┘
```

## Features

### Local library — works fully offline
- **Music** — every track on the device via MediaStore: songs, albums, artists,
  shuffle, queue, background playback with notification and lock-screen controls.
- **Movies** — local video library with auto-categorisation (movies, series,
  anime, downloads) from folder names, thumbnails and resume points.
- **Reader** — CBZ / ZIP comic archives, PDF via the system renderer and EPUB
  with chapter navigation, all inside the app. Import via the system file picker.
  Reading progress and brightness dimming are persisted per book.

### yt-dlp engine — streaming + downloads
- Paste any link (YouTube, Vimeo, SoundCloud and 1000+ more sites) and PULSE
  resolves the direct stream URLs with format selection.
- Fast `ytsearch` directly from the search tab.
- Download video (merged MP4 up to 1080p) or audio (m4a) with live progress,
  notification and automatic MediaStore registration.

### CloudStream-style provider engine
- Built-in providers: **Internet Archive** (feature films, Sci-Fi, noir,
  animation, classic TV, live concerts, Gutenberg books — all legal and keyless)
  and **TMDB** (bring your own free API key).
- **CSX extensions**: add custom JSON provider definitions at runtime from
  Settings → Extensions. The format is documented below.

### Premium UI
Dark `#07080D` base, glass surfaces, aurora gradient accents
(`#3FE0FF → #8B7CFF → #FF5CC8`), Mihon-style segmented library switch,
Spotify-style now-playing with blurred ambient art, Infuse-style video player
with double-tap seek and quality switching, and a reader with paginated,
webtoon and EPUB modes.

## Build

```bash
git clone https://github.com/Mariusdrew1/ManiaRo
cd ManiaRo
# open in Android Studio (Koala+) or:
./gradlew :app:assembleDebug
```

Requirements: JDK 17, Android SDK 35. The APK is ~60–80 MB because the
yt-dlp Python runtime and ffmpeg are bundled as native libraries
(arm64-v8a and armeabi-v7a).

CI builds a debug APK on every push and publishes it under
**Actions → Build Android APK → Artifacts**.

## Architecture notes

### JS ↔ native bridge
The WebView registers `window.PulseNative` (a `PulseNativeBridge` instance).
Calls are synchronous JSON; heavy work (yt-dlp probe, downloads) runs on
background executors inside the native side and pushes progress back through
`window.__pulseEvent(name, json)`.

### Local resource serving
Images, book pages and remote thumbnails are served through a virtual host
`http://pulse.local/...` intercepted in `shouldInterceptRequest`:

| Route | Purpose |
|---|---|
| `/art/album/{albumId}` | embedded album artwork |
| `/art/video/{videoId}` | video thumbnail |
| `/book/{id}/cover` | book cover (CBZ/PDF/EPUB) |
| `/book/{id}/page/{n}?w=` | rendered page image |
| `/book/{id}/chapter/{n}` | sanitised EPUB chapter HTML |
| `/proxy?u={url}` | remote image proxy (bypasses CORS) |

### CSX extension format

```json
{
  "id": "my-catalog",
  "name": "My Catalog",
  "catalogs": [
    { "id": "recent", "title": "Recent", "url": "https://example.com/api/items?page={page}" }
  ],
  "search":  "https://example.com/api/search?q={query}",
  "detail":  "https://example.com/api/detail?id={id}",
  "map": {
    "items": "results",
    "id": "slug",
    "title": "name",
    "poster": "cover",
    "overview": "description",
    "streams": "sources",
    "stream.url": "url",
    "stream.label": "quality"
  }
}
```

`map` uses simple dotted JSON paths relative to each item. The engine
evaluates them generically, so any JSON API can become a PULSE provider.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | streaming, thumbnails, provider catalogs |
| `POST_NOTIFICATIONS` | playback + download progress notifications |
| `FOREGROUND_SERVICE(_MEDIA_PLAYBACK)` | background music playback |
| `READ_MEDIA_AUDIO/VIDEO/IMAGES` | local library on Android 13+ |
| `READ_EXTERNAL_STORAGE` (≤ Android 12) | local library on older devices |
| `MANAGE_EXTERNAL_STORAGE` | optional “all files” access for book folders |

## Credits

- [yt-dlp](https://github.com/yt-dlp/yt-dlp) — Unlicense
- [youtubedl-android](https://github.com/junkfood02/youtubedl-android) (JunkFood02) — Apache-2.0
- [Media3 / ExoPlayer](https://github.com/androidx/media3) — Apache-2.0
- [Internet Archive](https://archive.org) — public-domain APIs
- UI inspiration: Plex, Infuse, Spotify and Stremio (no trademark assets used)

## Disclaimer

PULSE is a media *player and organiser*. It bundles no copyrighted content.
Internet Archive catalogs contain public-domain material. Users are responsible
for the content they stream or download through the extensible provider system.
