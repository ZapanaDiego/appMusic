# EpicMusic Player (Android)

Reproductor de música **100% local**, **sin anuncios**, **sin permiso de Internet** y **sin permiso de micrófono (`RECORD_AUDIO`)**, inspirado en [ZapanaDiego/ReproductorMusica](https://github.com/ZapanaDiego/ReproductorMusica) y construido en **Kotlin + Jetpack Compose + AndroidX Media3**.

Optimizado para funcionar con máxima fluidez y mínimo consumo en dispositivos Android con poca RAM (probado en un **Xiaomi `M2010J19SL`**, Android 11 / API 30, 3.6 GB RAM).

---

## Demostración en vivo

<p align="center">
  <img src="docs/screenshots/00_demo_epicmusic.gif" alt="Demostración en vivo de EpicMusic Player v2.2" width="270" />
</p>

## Capturas reales en dispositivo

| Biblioteca `EpicMusic` (v2.2 release) | Cola aleatoria ponderada (`10x / 4x / 2x / 1x`) | Diálogo de borrado permanente |
| :---: | :---: | :---: |
| ![Biblioteca EpicMusic](docs/screenshots/01_biblioteca_epicmusic.png) | ![Cola Ponderada](docs/screenshots/02_cola_ponderada.png) | ![Diálogo Eliminar](docs/screenshots/07_dialogo_eliminar.png) |

| Visualizador simétrico CAVA v3 | Luz **`● BAJOS`** activa | Luz **`● MELODÍA`** activa | Visualizador `Radar` |
| :---: | :---: | :---: | :---: |
| ![Simétrico CAVA v3](docs/screenshots/03_visualizador_espejo.png) | ![Luz Bajos](docs/screenshots/04_visualizador_drop_beatpulse.png) | ![Luz Melodía](docs/screenshots/05_visualizador_neon.png) | ![Modo Radar](docs/screenshots/06_visualizador_radar.png) |

| Notificación persistente | Pantalla de bloqueo |
| :---: | :---: |
| ![Notificación persistente](docs/screenshots/08_notificacion_persistente.png) | ![Pantalla de bloqueo](docs/screenshots/09_pantalla_bloqueo.png) |

---

## Características principales

- **Solo música local:** carga por defecto `/storage/emulated/0/Music/EpicMusic` mediante consultas SQL directas a `MediaStore` (sin leer archivos de todo el teléfono a memoria). Permite cambiar de carpeta, buscar y filtrar por estrellas (`Todas`, `2★+`, `3★`).
- **Sistema de puntuación y cola aleatoria ponderada (`RND ★`):**
  - `3★★★` → **`10x`** (primer nivel dominante)
  - `2★★` → **`4x`** (segundo nivel)
  - `1★` → **`2x`** (tercer nivel)
  - `0★` → **`1x`** (sin calificar)
  - Las calificaciones y preferencias se persisten en **Room SQLite**.
- **Visualizador orgánico simétrico tipo CAVA 1.0.0 (`FftAudioProcessor` + `SpectrumProcessor`):**
  - **FFT Cooley-Tukey de 2048 muestras** (`~21.5 Hz/bin`) cubriendo **`25 Hz – 18.000 Hz`** directamente desde el flujo PCM de `ExoPlayer` (sin `RECORD_AUDIO`, sin retardo artificial).
  - **Física orgánica:** `autosens` dinámico, **suavizado Monstercat** entre barras vecinas y **gravedad parabólica**.
  - **Simetría duplicada desde el centro:** `20` bandas únicas reflejadas en **`40` barras** (`Agudos ← Melodía ← Bajos | Bajos → Melodía → Agudos`).
  - **Luces duales independientes:** **`● BAJOS`** (`25–250 Hz`, golpe seco + shockwave central) y **`● MELODÍA`** (`250–4.000 Hz` + aire `4–18 kHz`, brillo fluido).
  - 3 modos intercambiables con un toque: **`Espejo`**, **`Neón`** y **`Radar`**.
  - **0% CPU en segundo plano:** el análisis FFT se apaga automáticamente al salir de la pestaña **Reproductor**, minimizar o apagar la pantalla.
- **Segundo plano, notificación persistente y pantalla de bloqueo:**
  - `PlaybackService` (`MediaSessionService` + `ExoPlayer` con `WAKE_MODE_LOCAL`) continúa reproduciendo sin cortes con la pantalla apagada.
  - Notificación multimedia persistente (`setOngoing(true)`) con carátula embebida o arte neón dinámico (`DynamicArtworkGenerator`) y controles en pantalla de bloqueo / audífonos / reloj Bluetooth.
- **Eliminación permanente segura:** botón de papelera en biblioteca y reproductor con diálogo de confirmación y solicitud nativa `MediaStore.createDeleteRequest` (Android 11+), limpiando también Room y la cola.

---

## Rendimiento medido (`Xiaomi M2010J19SL`, Android 11)

| Métrica | `v2.1 debug` | `v3.0 release` (R8 + AOT + SQL) | Mejora |
| :--- | :---: | :---: | :---: |
| **Arranque en frío (`am start -W`)** | `3730 ms` (`3.73 s`) | **`684 ms` (`0.68 s`)** | **5.5x más rápido (−81.7%)** |
| **Tamaño del APK** | `19 MB` | **`2.1 MB`** | **−89%** |
| **RAM total (`TOTAL PSS`)** | `151 MB` | **`91.9 MB`** | **−39%** |
| **RAM privada (`Private Dirty`)** | `124.7 MB` | **`50.5 MB`** | **−59.5%** |

---

## Arquitectura del proyecto

```text
app/src/main/java/com/diego/epicmusic/
├── EpicMusicApp.kt                  # Inicialización lazy del repositorio
├── MainActivity.kt                  # Navegación, permisos y ciclo de vida del FFT
├── data/
│   ├── local/                       # Room SQLite (Entities, DAO, Database)
│   ├── scanner/MediaStoreScanner.kt # Consultas SQL directas en MediaStore
│   └── repository/MusicRepository.kt
├── domain/
│   ├── model/Track.kt
│   ├── queue/WeightedQueueEngine.kt # Cola ponderada 10x / 4x / 2x / 1x
│   └── audio/SpectrumProcessor.kt   # FFT 1024 + Spectral Flux (beatPulse / flashPulse)
├── service/
│   ├── SpectrumHub.kt               # StateFlow de barras, picos y pulsos
│   ├── FftAudioProcessor.kt         # AudioProcessor de ExoPlayer + cola de latencia
│   ├── DynamicArtworkGenerator.kt   # Carátulas neón dinámicas para la notificación
│   └── PlaybackService.kt           # MediaSessionService + loop 60Hz gated
└── ui/
    ├── theme/Theme.kt               # Paleta neón (#0A0A0F, #00D4FF, #7B2FFF, #FF2D78, #FFB700)
    ├── components/                  # MiniPlayerBar, DeleteTrackDialog
    ├── library/LibraryScreen.kt     # Lista EpicMusic + filtros + estrellas + borrado
    ├── player/                      # PlayerViewModel, NowPlayingScreen, CavaVisualizerCanvas
    └── queue/QueueScreen.kt         # Cola ponderada con badges 10x/4x/2x/1x
```

---

## Compilación y pruebas

Requisitos: **JDK 17**, **Android SDK (API 34)** y **Gradle 8.7** (o Android Studio).

```bash
# Ejecutar tests unitarios (WeightedQueueEngine y SpectrumProcessor)
gradle testDebugUnitTest

# Compilar APK release optimizado con R8 y shrinkResources
gradle assembleRelease

# Instalar por ADB en el celular
adb install -r app/build/outputs/apk/release/app-release.apk
```
