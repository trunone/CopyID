# CopyID

[MIT licensed](LICENSE)

An independent, general-purpose Android app for making **safe copies of identity documents from
any country**: cross out sensitive data, add a watermark with recipient, purpose and date, and
then share, print or store the copy encrypted behind an access code.

> CopyID is an independent app and is not affiliated with any government body, the Rijksoverheid,
> RvIG or any official service. It is a from-scratch implementation for personal / educational
> use.

| Home | Cross out (auto-detect) | Watermark | Result |
|---|---|---|---|
| ![Home](docs/screenshots/home.png) | ![Redact](docs/screenshots/redacted.png) | ![Watermark](docs/screenshots/watermark.png) | ![Result](docs/screenshots/result.png) |

| Detected data (international specimen) | Vault list | Vault detail | Dutch UI |
|---|---|---|---|
| ![Detected](docs/screenshots/detected-data.png) | ![Vault](docs/screenshots/vault-list.png) | ![Vault detail](docs/screenshots/vault-detail.png) | ![NL](docs/screenshots/redact-nl.png) |

## What it does

- **Capture** — system camera photo or gallery pick; EXIF-corrected and downscaled to 2048 px.
- **Cross out data** — drag black boxes over anything, tap a box to remove it, undo, clear all,
  rotate (existing boxes rotate with the image).
- **Auto-detect sensitive data** — on-device ML Kit text recognition plus heuristics, with a
  review sheet where every suggestion can be toggled before applying. See
  [Auto-detection](#auto-detection).
- **Watermark** — recipient, purpose and today's date; live preview; a diagonal tiled watermark
  and a solid summary band are baked into the image.
- **Finish** — Share (JPEG), Print (A4 PDF through Android print, which also offers
  "Save as PDF"), and Save securely.
- **Vault** — 6-digit access code; copies are stored with AES-256-GCM, with thumbnails, detail
  view, share/print/delete, a 5-attempt / 30-second lockout, auto-lock when the app goes to the
  background, and "forgot code" that wipes the vault.
- **Privacy** — zero permissions (no INTERNET, CAMERA or storage), no analytics, all processing
  on-device; release builds set `FLAG_SECURE` so documents cannot be screenshotted or recorded.
- **Languages** — app UI in English and Dutch (follows the system or per-app language).

## Auto-detection

Text recognition runs fully on-device (bundled ML Kit Latin-script model), so it works on
identity documents from any country that prints field labels in Latin script. The detector
folds case and accents, then combines **label detection in eight languages** with **generic
number patterns**:

| Category | Labeled fields | Generic patterns (no label needed) |
|---|---|---|
| National ID / personal number | Dutch, English, German, French, Spanish, Italian, Portuguese, Polish labels — e.g. `Burgerservicenummer`/`BSN`, `Social Security Number`/`SSN`, `Personal ID Number`, `Sozialversicherungsnummer`, `Numéro de sécurité sociale`, `DNI`/`NIE`/`NIF`/`CURP`, `Cédula`, `Codice Fiscale`, `CPF`, `PESEL` | US SSN format `123-45-6789`; Dutch BSN 11-test for 8–9 digit numbers (as one heuristic among others) |
| Document number | `Documentnummer`, `Document Number/No.`, `Passport No.`, `Driving Licence Number`, `Identity Card Number`, `Reisepassnummer`, `Personalausweisnummer`, `Führerscheinnummer`, `Numéro du passeport`, `Número de documento`, `Numero del passaporto`, `Número do documento`, `Numer dokumentu`, … | Two letters + 6–8 digits (passport-like, e.g. `AB1234567`) |
| Date of birth | `Geboortedatum`, `Geboren`, `Date of Birth`, `DOB`, `Geburtsdatum`, `Date de naissance`, `Fecha de nacimiento`, `Data di nascita`, `Data de nascimento`, `Data urodzenia` | – (dates detected only with a label, so expiry dates stay visible) |
| Place of birth | `Geboorteplaats`, `Place of Birth`, `Birthplace`, `Geburtsort`, `Lieu de naissance`, `Lugar de nacimiento`, `Luogo di nascita`, `Local de nascimento`, `Miejsce urodzenia` | – |
| Nationality | `Nationaliteit`, `Nationality`, `Staatsangehörigkeit`, `Nationalität`, `Nationalité`, `Nacionalidad`, `Cittadinanza`/`Nazionalità`, `Nacionalidade`, `Obywatelstwo` | – |
| MRZ | `Machine Readable Zone` header not needed | Lines containing `<` fillers (or a single unbroken 30–44 char MRZ token) |

Values may be on the same line as the label, on the line below, or in an adjacent column. Date
values are accepted in numeric (`14.05.1985`, `05/06/1991`, `1985-05-14`), month-name
(`01 MRT 1990`, `14 MAY 1985`, `1er janvier 1990`) and other common European formats. Anything
that is not auto-detected can always be crossed out manually. The app does not depend on a
country-specific document template.

## Feature overview

| Feature | CopyID |
|---|---|
| Photograph the identity document | System camera or gallery photo; EXIF rotation and downscaling handled automatically |
| Cross out data not relevant for the recipient | Manual drag-to-redact boxes, tap to remove, undo, clear, rotate |
| Automatic crossing out | On-device OCR + multi-language heuristics + generic patterns; review sheet with checkboxes |
| Watermark with recipient, purpose and date | Recipient and purpose fields, today's date, live preview, diagonal tiles + summary band baked into the copy |
| Share the copy | Android share sheet (JPEG) |
| Print | Android print framework (A4 PDF, "Save as PDF" supported) |
| Save securely with an access code | Encrypted vault (AES-256-GCM) behind a 6-digit code, with list, detail, share, print and delete |
| Only store when the device is protected | Vault always protected by its own code; a tip is shown when the device has no lock screen (not a hard block, so the app works everywhere) |
| Offline / privacy | No permissions at all; no network code; release builds block screenshots |
| Conditions of use / privacy info | Built-in "About this app" screen |
| Languages | App UI: English + Dutch |

## Screens & flow

1. **Home** – take a photo, pick one from the gallery, or open "My saved copies"; explains the
   four steps and the privacy model.
2. **Step 1 · Cross out data** – image editor: drag to draw a box, tap a box to delete it;
   auto-detect runs after loading the image and can be reviewed, re-run or skipped; Undo, Clear
   all, Rotate.
3. **Step 2 · Watermark** – recipient, purpose, date and a live preview of the exact watermark.
4. **Step 3 · Copy is ready** – final flattened image, summary, warning and actions: Share,
   Print, Save securely.
5. **My copies (vault)** – unlock with the access code, list with thumbnails, detail view with
   share/print/delete. Forgot code → wipe everything. The vault locks when you leave it and when
   the app goes to the background.

## Security & privacy design

- **No permissions** are declared (no internet, camera, storage, …). The camera is reached via
  `ACTION_IMAGE_CAPTURE` + `FileProvider`; the gallery uses the Android Photo Picker.
- **On-device OCR**: bundled `com.google.mlkit:text-recognition:16.0.1` (16 KB page-size aligned
  for Android 15+ devices).
- **Vault crypto** (`data/VaultCrypto.kt`): each copy is encrypted with a random 256-bit vault
  key using AES-256-GCM (fresh IV per file, 128-bit tag); the vault key is wrapped with a key
  derived from the access code via PBKDF2-HMAC-SHA256 (120 000 iterations, random salt); the
  code itself is never stored; 5 wrong attempts → 30 s lockout; forgot-code wipes key and files.
- **Release builds** set `FLAG_SECURE` (no screenshots/screen recordings); debug builds leave it
  off so UI tests can capture screenshots.
- `allowBackup="false"`, no cleartext traffic, no analytics. Temporary camera and share files are
  cleaned up. Only the final flattened copy leaves the app via share/print.

## Project layout

```
app/src/main/java/com/truno/copyid/
├── CopyIdApplication.kt        cache cleanup on start
├── MainActivity.kt             edge-to-edge, FLAG_SECURE (release), vault auto-lock observer
├── CopyIdApp.kt                navigation, camera/gallery launchers, snackbar, overlays
├── AppViewModel.kt             UI state and flows (Compose state)
├── data/
│   ├── SensitiveDataDetector.kt  pure-Kotlin heuristics: 8-language labels, patterns, checksum, rects
│   ├── DocumentAnalyzer.kt       ML Kit wrapper (on-device text recognition)
│   ├── ImageRenderer.kt          redaction boxes + diagonal/band watermark rendering
│   ├── ImageUtils.kt             EXIF-aware loading/downscaling, share export, PDF print adapter
│   ├── VaultCrypto.kt            PBKDF2, AES-GCM wrapping, file sealing, payload pack/unpack
│   └── VaultStore.kt             vault files, PIN setup/unlock/lockout, metadata, thumbnails
└── ui/
    ├── Theme.kt, Components.kt   Material 3 theme, scaffold, buttons, PIN field/dialog, overlays
    ├── HomeScreen.kt
    ├── RedactScreen.kt           interactive canvas + suggestions bottom sheet
    ├── WatermarkScreen.kt        form + live preview
    ├── ResultScreen.kt           final preview, share/print/save
    ├── VaultScreens.kt           gate (create/unlock/forgot), list, detail
    └── AboutScreen.kt

app/src/test/java/com/truno/copyid/   32 JVM unit tests (detector heuristics + vault crypto)
docs/screenshots/                     screenshots from the test device
```

## Build, test, install

Requirements: JDK 17+ (built with JBR 21), Android SDK platform 36 + build-tools 36.

```powershell
$env:JAVA_HOME = "C:\Users\truno\.jdks\jbr-21.0.11"
$env:ANDROID_HOME = "C:\Users\truno\AppData\Local\Android\Sdk"
cd C:\Users\truno\repos\copyid

.\gradlew.bat testDebugUnitTest        # 32 unit tests
.\gradlew.bat assembleDebug            # app/build/outputs/apk/debug/app-debug.apk (~106 MB)
.\gradlew.bat assembleRelease          # app/build/outputs/apk/release/app-release.apk (~47 MB, R8)

adb install -r app\build\outputs\apk\release\app-release.apk
adb shell am start -n com.truno.copyid/.MainActivity
```

- Version 1.2.0 (versionCode 3), `minSdk 28`, `targetSdk 36`, `compileSdk 36`, Kotlin 2.0.21,
  AGP 8.13.2, Compose BOM 2025.08.00.
- The release build is signed with the debug keystore so it installs directly for local testing.
  **Replace `signingConfig` in `app/build.gradle.kts` with your own release keystore before
  distributing.** App ID: `com.truno.copyid`.

## Verification performed

- **Unit tests**: 32/32 pass.
  - Detector (26): Dutch BSN labels/checksum/date exclusion, same-line / next-line / adjacent
    column values, document numbers, DOB/POB/nationality, MRZ, duplicates, rectangle rotation;
    English passport-style labels, German, French, Spanish, Italian (incl. codice fiscale),
    Portuguese and Polish labels; accent and case folding; US SSN format with and without label;
    grouped numeric personal numbers; date-of-birth not double-flagged as a personal number.
  - Vault crypto (6): PBKDF2 wrap/unwrap (wrong PIN fails), random IV per wrap, AES-GCM sealing
    and tamper detection, payload packing, key wiping.
- **On-device (Android 17, Pixel 4 XL, 1440×3040)**:
  - *Dutch specimen ID*: OCR detected all 7 items (BSN, document number, date of birth, place of
    birth, nationality, 2 MRZ lines) → boxes placed on the values only; manual drag,
    tap-to-remove, undo/clear, rotate and discard dialog verified.
  - *International English specimen* (`Passport No. C01X00T47`, `Personal ID number 123-45-6789`,
    `Date of birth 14 MAY 1985`, `Place of birth Berlin`, `Nationality German`, two MRZ lines,
    plus `Date of expiry 31 DEC 2031`): on-device OCR detected exactly those 7 items (expiry,
    name fields not flagged) and placed boxes correctly — verified in the **debug build** and
    again in the minified **release build** via UI hierarchy dumps.
  - Full flow in debug: gallery pick → auto-redact → watermark (`Belastingdienst` /
    `Sollicitatie` / date) → result → share sheet with exported JPEG → Android print preview
    (1-page A4 PDF) → Save securely (PIN creation, validation, encrypted `*.kpid` file) →
    force-stop/relaunch → vault shows "1 saved" → unlock → detail → share/print/delete.
  - Vault security: wrong PIN remaining-attempt countdown, 30 s lockout rejecting even the
    correct code, auto-lock on backgrounding, forgot-code wipe, lock button.
  - System camera capture → confirm → image loaded into editor and OCR ran.
  - Per-app locale switched to Dutch (`adb shell cmd locale set-app-locales com.truno.copyid
    --locales nl`) – screens and detection categories display in Dutch.
  - Release build: OCR + redaction flow, vault save/unlock/list/detail verified after R8;
    `FLAG_SECURE` active (screenshots of the release app are black).

## Known differences / limitations

- Auto-detection is generic OCR + heuristics, not an exhaustive document-template database. It
  covers common field labels in the eight languages above plus generic number/MRZ patterns;
  labels outside that set can still be crossed out manually (the manual tools work on any image).
- The bundled ML Kit model recognizes **Latin script**. Identity documents in non-Latin scripts
  (e.g. Cyrillic, Arabic, Greek, CJK) can still be copied, watermarked, saved and shared, but
  automatic field detection will not work on them.
- Photos are downscaled to max 2048 px. Copies are shared as JPEG; PDF comes from the system
  print dialog ("Save as PDF").
- The system camera app is used (no custom in-app camera overlay / edge detection).
- Recipient and purpose are limited to 60 and 80 characters; the date is set to today.
- One 6-digit access code; changing the code is done by wiping the vault and saving again.
- Debug builds do not set `FLAG_SECURE`; release builds do.

## License

Released under the [MIT License](LICENSE) © 2026 Jason Wu.
