# ManiaRo

Shell Android nativ pentru un hub multimedia în stil dark premium, construit cu Jetpack Compose.

## Ecranul prototip

- Interfață cinematografică cu categorii Filme / Seriale / Anime, căutare, recomandări, continuă vizionarea și listă de vizionare locală.
- Sursă pentru filme din domeniul public: Internet Archive.
- Integrare cu o bibliotecă Jellyfin găzduită de utilizator (deschide serverul introdus în browser).
- Muzică prin YouTube Music oficial sau alegerea unui fișier audio local.

## Limitele integrărilor

ManiaRo nu găzduiește, extrage sau descarcă media. Nu integrează yt-dlp pentru extragerea fluxurilor YouTube și nu include extensii Cloudstream terțe; catalogul și serviciile externe trebuie să respecte drepturile de autor și termenii fiecărui serviciu.

## Build

Deschide proiectul în Android Studio cu JDK 17 și lasă Gradle să descarce pluginurile și dependențele. Min SDK 26, compile/target SDK 35.
