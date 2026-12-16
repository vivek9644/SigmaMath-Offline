# SigmaMath Offline

**An offline-first Android mathematics solver with a floating Smart Math Lens.**

SigmaMath helps learners solve and understand mathematics without depending on a cloud math-solving service. Its calculation engine, bundled text-recognition models, and study history are designed to run locally on the Android device.

> **Project status:** Active development. The repository includes automated build, lint, and regression checks. A successful CI build does not replace physical-device testing, especially for camera OCR, accessibility screenshots, overlays, and minified release builds.

## Highlights

- **Offline math engine:** Solve supported arithmetic and mathematical expressions, fractions, percentages, equations, polynomials, matrices, systems of equations, trigonometry, logarithms, combinatorics, and supported word problems.
- **Step-by-step explanations:** Review solution steps instead of receiving only a final answer.
- **Camera and image OCR:** Scan printed questions using the bundled Google ML Kit text-recognition models, including Latin and Devanagari recognition.
- **Floating Smart Math Lens:** Bring up a user-controlled floating assistant while viewing study material in other apps. The lens includes magnifier and contextual text-reading workflows.
- **Sensitive-screen protection:** The lens is designed to hide over recognized banking/payment and other sensitive apps. Visible password fields are excluded from supported accessibility and screenshot-reading paths.
- **2D graphing:** Explore supported mathematical functions with interactive 2D graphs.
- **Local study tools:** Keep solution history, favorites, formulas, and revision material in the on-device database.
- **Export and sharing:** Export supported solutions and share them through Android's secure file-sharing mechanism.
- **Hindi and English support:** The app includes Hindi and English interface resources. OCR recognition support includes Devanagari and Latin scripts.

Feature availability can depend on the expression, Android version, device capabilities, and the relevant permission or service being enabled.

## Privacy and offline operation

The Android app is designed for local processing:

- Mathematical solving and bundled OCR run on the device.
- The Android manifest removes transitive `INTERNET` and `ACCESS_NETWORK_STATE` permissions and selected ML Kit DataTransport components from the merged app manifest.
- Solution history and preferences are stored locally using Room/SQLite and Android app storage.
- Camera, microphone, overlay, notification, and Accessibility capabilities are used only for their respective user-facing features and require Android permissions or user activation where applicable.
- The optional voice-input path uses Android's speech-recognition service. Offline recognition depends on the speech service and offline language pack available on the device; the system provider may handle recognition if offline support is unavailable.

The repository also contains the [Privacy Policy](https://sigmamath-offline.vercel.app/privacy-policy), [Terms](https://sigmamath-offline.vercel.app/terms), and [Accessibility Disclosure](https://sigmamath-offline.vercel.app/accessibility-disclosure).

**Important:** The privacy statements above describe the Android application configuration in this repository. Always verify the final merged manifest, third-party SDK behavior, and Play Console declarations for the exact build you distribute.

## Screens and permissions

| Capability | What it is used for |
|---|---|
| Camera | Capture a mathematics question for on-device OCR |
| Photo Picker | Select an image containing a question |
| Microphone | Optional voice dictation of a mathematics expression |
| Display over other apps | Show the floating Smart Math Lens |
| Accessibility Service | User-triggered, read-only on-screen text assistance and supported screenshot OCR |
| Notifications / foreground service | Show the active lens service and its controls |

The Accessibility Service is optional. Core in-app solver features are intended to work without enabling it. Read the [Accessibility Disclosure](https://sigmamath-offline.vercel.app/accessibility-disclosure) before enabling the service.

## Technology stack

| Area | Technology |
|---|---|
| Platform | Native Android |
| Language | Kotlin |
| UI | Jetpack Compose and Material 3 |
| Build | Gradle Wrapper, Android Gradle Plugin |
| Local database | Room / SQLite |
| Camera | CameraX |
| OCR | Google ML Kit Text Recognition (bundled Latin and Devanagari models) |
| Background work | Kotlin Coroutines and Android lifecycle-aware components |
| Tests | JUnit and Robolectric |
| Code shrinking | R8 |

## Requirements

The current project configuration uses:

- Android Studio with a compatible Android Gradle Plugin
- JDK 21
- Android SDK Platform 36
- Android SDK Build Tools installed through Android Studio
- Gradle Wrapper included in this repository (currently Gradle 9.9.4)

The app's configured minimum Android SDK is **26 (Android 8.0)** and target SDK is **36**.

## Build from source

1. Clone the repository:

   ```bash
   git clone https://github.com/vivek9644/SigmaMath-Offline.git
   cd SigmaMath-Offline
   ```

2. Open the project in Android Studio and allow Gradle sync to finish.

3. Build a debug APK:

   ```bash
   ./gradlew :app:assembleDebug
   ```

   On Windows, use:

   ```powershell
   .\\gradlew.bat :app:assembleDebug
   ```

4. Find the debug APK at:

   ```
   app/build/outputs/apk/debug/app-debug.apk
   ```

The first build may need an internet connection to download Gradle and dependencies. The installed app's core math engine and bundled OCR models are designed for on-device use.

## Run verification checks

Run these commands from the repository root:

```bash
# Run JVM and Robolectric tests, including Room migration tests
./gradlew :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug

# Build the debug APK
./gradlew :app:assembleDebug

# Build the minified release APK
./gradlew :app:assembleRelease

# Build the Android App Bundle
./gradlew :app:bundleRelease
```

Release signing requires the appropriate signing configuration and credentials. Do not commit keystores, passwords, API keys, or other secrets to this repository.

## Repository layout

```text
.
├── app/
│   ├── schemas/             # Exported Room database schemas
│   └── src/
│       ├── main/
│       │   ├── java/        # Android app source code
│       │   ├── res/         # UI, strings, themes, and service config
│       │   └── AndroidManifest.xml
│       └── test/            # JVM and Robolectric tests
├── backend/                 # Static privacy, terms, and disclosure website
├── docs/                    # Deployment and Play Store guidance
├── .github/workflows/       # CI and release workflows
├── gradle/                  # Version catalog and Gradle Wrapper
└── metadata.json            # Build-workspace metadata
```

## Continuous integration

The repository includes GitHub Actions workflows:

- `.github/workflows/ci.yml` runs policy checks, unit/Robolectric/Room migration tests, Android Lint, a debug build, and merged-manifest checks for pull requests targeting the configured branches and pushes to configured development/fix branches.
- `.github/workflows/release.yml` builds and verifies release artifacts for its configured release triggers.

Check the [Actions tab](https://github.com/vivek9644/SigmaMath-Offline/actions) for the latest run result. Workflow triggers are defined in the YAML files and may change over time.

## Manual device testing

Automated tests cannot fully validate Android overlays, camera hardware, accessibility behavior, or all OEM-specific lifecycle behavior. Before distributing a release, test at least:

- Camera scanning and image selection with printed equations.
- Latin and Devanagari OCR on representative questions.
- Floating lens launch, drag, magnifier, hide/restore, and stop controls.
- Accessibility text reading and screenshot OCR on supported Android versions.
- Banking/payment app shielding and visible password-field protection.
- Quick Settings tile and notification controls.
- Database upgrade behavior with existing user data.
- Minified release behavior on a physical device, including while offline.

Do not treat the app as production-ready solely because a local or GitHub Actions build passes.

## Contributing

Bug reports and focused pull requests are welcome.

1. Create a feature or fix branch from the latest `main`.
2. Keep changes focused and preserve existing app behavior.
3. Add or update tests for behavior changes.
4. Run the relevant test, lint, and build tasks before opening a pull request.
5. Include device details and reproducible steps for Android-specific issues.

Please do not include private user data, credentials, keystores, or unredacted logs in issues.

## License

No license file is currently included in this repository. Unless a license is added, standard copyright restrictions apply; do not assume that the source code is available for unrestricted reuse.

---

**Repository:** [vivek9644/SigmaMath-Offline](https://github.com/vivek9644/SigmaMath-Offline)
