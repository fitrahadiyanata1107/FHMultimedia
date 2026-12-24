# FH Multimedia

**FH Multimedia** adalah aplikasi Android all-in-one berbasis **Kotlin & Jetpack Compose** untuk membaca **komik**, **novel**, serta menikmati **anime, film/video, IPTV, dan musik**, lengkap dengan fitur **AI terjemahan & OCR komik**, **TTS ekspresif**, **mode popup/PiP**, dan **sinkronisasi akun**.

## Fitur Utama

- **Komik (Manga/Manhwa/Manhua)**
  - Penjelajahan katalog multi-sumber, pencarian, detail komik, bookmark, favorit, dan riwayat baca.
  - Pembaca komik (`ReaderScreen`) dengan dukungan **OCR panel & balon dialog**, segmentasi panel, analisis efek suara (SFX), serta **terjemahan langsung di halaman** ke Bahasa Indonesia yang lebih natural.
  - Dukungan **Text-to-Speech (TTS)** ekspresif untuk membaca dialog komik (Google Expressive TTS bawaan, Sherpa ONNX Neural TTS, dan Studio Cloud TTS).
- **Novel**
  - Katalog dan pembaca novel (`NovelLibraryScreen`) beserta bookmark dan riwayat baca.
- **Anime, Film & Video**
  - Perpustakaan video multi-sumber (`VideoLibraryScreen`) dengan dukungan failover sumber, watchlist, riwayat tontonan, dan pemutaran berbasis **Media3**.
  - Dukungan subtitle otomatis dari audio internal (*Internal Audio Capture & Subtitle Engine*).
- **IPTV & Musik**
  - Layar **IPTV** (`IptvScreen`) dan **Musik** (`MusicScreen`) terintegrasi.
- **Hermes AI Studio**
  - Panel kontrol AI lokal/cloud (`LocalAiStudioDialog`) untuk fitur OCR, analisis karakter, normalisasi dialog, dan narasi LLM.
- **Mode Popup Mengambang & PiP**
  - Layanan popup mengambang (`FloatingPopupService`) untuk menonton atau mengakses konten di atas aplikasi lain.
- **Pengaturan, Keamanan & Sinkronisasi**
  - Tema gelap/terang, kunci PIN (`PinLockDialog`), pemblokir iklan (`AdBlocker`), serta sinkronisasi data akun (`AccountCloudSyncManager` & Google Sign-In via Credential Manager).

## Teknologi yang Digunakan

- **Bahasa & UI:** Kotlin, Jetpack Compose, Material Design, Navigation Compose
- **Media & Gambar:** AndroidX Media3, Coil Compose
- **AI, OCR & Audio:** ML Kit, Tesseract4Android, Sherpa-ONNX, Ollama Vision / LLM narrative integration
- **Jaringan & Data:** OkHttp/Retrofit (multi-source aggregator), DataStore Preferences, Kotlin Coroutines
- **Autentikasi:** AndroidX Credentials & Google Identity (`googleid`)
- **Testing:** JUnit, Kotlinx Coroutines Test, Turbine

## Spesifikasi Build

- **Application ID:** `com.fh.multimedia`
- **Min SDK:** `26` (Android 8.0)
- **Target SDK:** `35`
- **Compile SDK:** `37`
- **Java / Kotlin Toolchain:** `17`
- **ABI Filters:** `arm64-v8a`, `armeabi-v7a`

## Struktur Proyek

```text
app/src/main/java/com/fh/multimedia/
├── ai/              # OCR komik, segmentasi panel, SFX, terjemahan, TTS, audio subtitle, & AI engine
├── data/
│   ├── constants/   # Konstanta filter
│   ├── local/       # DataStore & preferensi lokal
│   ├── model/       # Model data komik, novel, video, & sinkronisasi
│   ├── remote/      # Sumber katalog, scraper, ad blocker, & layanan terjemahan
│   ├── repository/  # Repository komik
│   ├── source/      # Kontrak multi-sumber, interceptor, & aggregator
│   └── sync/        # Google Auth & sinkronisasi cloud akun
└── ui/
    ├── components/  # Komponen UI bersama, top bar, dialog PIN
    ├── screens/     # Home, Search, Library, Reader, ComicDetail, Novel, Video, IPTV, Music, Settings
    ├── theme/       # Tema aplikasi (gelap/terang)
    └── viewmodel/   # ViewModel untuk tiap fitur
```

## Cara Menjalankan secara Lokal

1. Clone repository ini:
   ```bash
   git clone https://github.com/fitrahadiyanata1107/FHMultimedia.git
   ```
2. Buka folder proyek menggunakan **Android Studio** (atau **Antigravity IDE**).
3. Pastikan file `local.properties` mengarah ke lokasi Android SDK di komputer Anda.
4. Untuk fitur opsional yang memerlukan API key (seperti layanan Cloud TTS / Gemini), masukkan key secara lokal melalui pengaturan aplikasi—**jangan** menuliskan API key secara hardcoded di dalam kode sumber.
5. Build dan jalankan aplikasi:
   ```bash
   ./gradlew assembleDebug
   ```
