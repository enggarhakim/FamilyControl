# Family Guard

Open, consent-based family supervision for Android. One APK contains both roles: **Orang Tua** (parent) and **Anak** (child). The role is chosen on first launch and access is only granted by enrollment.

**Current state: demo.** The downloadable app shows labelled sample data. It requests no Android permissions, reads no usage data and sends nothing to the internet. Google sign-in, pairing and the server (Phase 2) are written and tested in an emulator, but not deployed. See [docs/STATUS.md](docs/STATUS.md).

![Demo screens](docs/screenshots/overview.png)

| | |
|---|---|
| Application ID | `id.nggr.familycontrol` |
| Android | 8.0 (API 26) and newer, target API 36 |
| Stack | Kotlin, Jetpack Compose, Material 3, coroutines, DataStore |

## Get the APK

Every push to `main` builds it. Open **Actions > CI > latest run > Artifacts** (sign in to GitHub first) and download `family-guard-debug-apk`. The ZIP contains `app-demo-debug.apk`.

## Try it on two phones

1. Copy the same `app-demo-debug.apk` to both phones and install it. Android asks you to allow installs from that source.
2. Phone 1: choose **Saya Orang Tua**, accept the disclosure, then **Masuk dengan akun demo**.
3. Phone 2: choose **Saya Anak**, accept the disclosure, then enter the demo code `482913`. Use `111111` to see an expired code.
4. **Ubah keadaan** in the yellow banner switches between complete, loading, empty, denied, offline and failed states.
5. To change role, use **Lepas tautan dan ganti peran**. A child phone needs the approval code, `246810` in the demo.

The two phones are not connected to each other in the demo. That needs the server from [docs/BACKEND_SETUP.md](docs/BACKEND_SETUP.md).

## Build locally

Needs JDK 17 or newer (CI uses 21) and the Android SDK. Android Studio installs both. On Windows use `gradlew.bat`.

```bash
./gradlew :app:assembleDemoDebug        # app/build/outputs/apk/demo/debug/app-demo-debug.apk
./gradlew :core:domain:test             # pure rules
./gradlew :app:testDemoDebugUnitTest    # UI flows and manifest check, no phone needed
./gradlew :app:testProdDebugUnitTest    # server client and permission list
./gradlew :app:lintDemoDebug
cd backend && npm ci && npm test        # server and Firestore rules, needs Node 24 and Java 25
```

`demo` and `prod` are environments, not roles. `prod` refuses to enroll until it is configured.

## Documentation

[Plan](docs/IMPLEMENTATION_PLAN.md) · [Status](docs/STATUS.md) · [Decisions](docs/DECISIONS.md) · [Architecture](docs/ARCHITECTURE.md) · [Privacy](docs/PRIVACY.md) · [Security](docs/SECURITY.md) · [Testing](docs/TESTING.md) · [Backend setup](docs/BACKEND_SETUP.md) · [Release](docs/RELEASE.md) · [References](docs/REFERENCES.md)

## License

[Apache License 2.0](LICENSE). You may use, change and redistribute this project, including commercially, if you keep the license and the attribution in [NOTICE](NOTICE), which names Enggar Hakim ([@enggarhakim](https://github.com/enggarhakim)) and this repository as the source.
