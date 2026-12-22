# candy-washer: local control of a Candy washer-dryer, no cloud

A small native Android app (Kotlin, Jetpack Compose) that talks **directly** to a Candy washer-dryer on your home Wi-Fi: no vendor app, no account, no cloud.

The user interface and code comments are in Portuguese (pt-PT).

## Features
- **Status**: programme, phase, time left, temperature, spin; pause, resume, stop.
- **Guided wash**: answer a few questions (type, colour, soil, hurry, drying) and get a suggested programme (fixed rules, no AI).
- **All cycles**: programme list with the options each one allows.
- **End-of-cycle notification**: a single scheduled check at the estimated end time (WorkManager). No periodic background polling; status is only polled while the app is open.
- **Settings**: machine address, or "search the network" (scans the phone's /24).

## Supported models
Candy washer-dryers with **Simply-Fi** local Wi-Fi control (HTTP on port 80, `http-read.json` / `http-write.json`, XOR-encrypted). Developed against **one** washer-dryer; other models and firmware versions are untested. hOn-only (cloud) appliances are not supported.

**The write commands (start, pause, resume, stop) are not yet verified on real hardware.** Reading status works. Do your first start with the drum empty.

The programme table and limits in `Programs.kt` are hand-written approximations. Check them against your machine's panel and adjust. No data from the vendor app is included in this repository.

## Build and use
Requirements: JDK 17 and the Android SDK (platform 36). In `android/`, create `local.properties` with `sdk.dir=<path to your SDK>` (ignored by git), then:

```
cd android
./gradlew assembleDebug
```

The APK is written to `android/app/build/outputs/apk/debug/`. Install it, allow notifications, then in the settings tab ("Definições") enter the machine's IP address or use "Procurar na rede". Tip: reserve that address in your router.

For a signed release build, create your own keystore **outside the repository** (alias `maquina`), set `MAQUINA_KS_FILE` and `MAQUINA_KS_PASS`, and run `./gradlew assembleRelease`.

## The machine key
No key is stored in the code or the repository. On the first read the app recovers your machine's key from its own encrypted status response (the start of the plaintext is known) and keeps it only in the app's private storage. You can clear it in the settings.

## Code map (`android/app/src/main/java/app/maquina/candy/`)
| File | Contents |
|---|---|
| `Codec.kt` | The protocol: XOR cipher, hex encoding, key recovery |
| `Machine.kt` | HTTP requests, status parsing, commands, network scan |
| `Programs.kt` | Programme catalogue, limits, duration estimate, guided-wash rules |
| `EndCheck.kt` | End-of-cycle notification |
| `Store.kt` | Private storage: address, key, end marker |
| `MainViewModel.kt`, `MainActivity.kt` | UI state and screens |

## Safety and trademarks
Use at your own risk, and only with appliances you own. Candy, Simply-Fi and hOn are trademarks of their owners; this project is not affiliated with, endorsed by or supported by them.

## Licence
MIT, see [LICENSE](LICENSE).
