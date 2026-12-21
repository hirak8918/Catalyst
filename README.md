# Catalyst

Capture an idea. Connect the dots.

[Visit the Catalyst website](https://hirak8918.github.io/Catalyst/) · [Download the Android APK](https://github.com/hirak8918/Catalyst/releases/latest/download/Catalyst.apk)

An offline Android investigation board for your ideas. Pin notes on textured paper, rearrange them, and follow the red threads between them. Catalyst opens directly to your own board. The examples below were created on a test emulator.

<p>
  <img src="screenshots/connected.png" width="32%" alt="Five connected ideas on the board">
  <img src="screenshots/editor.png" width="32%" alt="Editing a paper and its threads">
  <img src="screenshots/search.png" width="32%" alt="Live title search">
</p>

[Browse all nine screenshots](screenshots/) · [Testing report](TESTING.md) · [Releases](https://github.com/hirak8918/Catalyst/releases)

## Install

On Android 8.0 or later, [download Catalyst.apk](https://github.com/hirak8918/Catalyst/releases/latest/download/Catalyst.apk). Open the download, allow installation from that app if Android asks, then tap **Install**. You can turn the installation permission off again afterward.

The debug APK is a separate installation with a separate board. Keep using the release APK for your own notes. To upgrade, install a new release over the existing app. Uninstalling or clearing app data removes the board. There is no account, cloud sync, tracking, or in-app backup.

## Use the board

- **Add Idea** opens a new paper. Enter a title, details, or both. Pick a color and tap **Done**. Text and color changes save automatically.
- Drag the background to pan. Pinch to zoom. Hold a paper until it lifts, then move it. Tap the frame icon to see all ideas.
- Tap a paper to edit. Choose **Connect**, tap each target, then **Done**. Each thread saves immediately. In the editor, tap a linked idea to open it or its **×** to remove that thread.
- Tap the magnifying glass to search any part of a title. Pick a result to center and highlight that paper. A blank search lists every idea, including untitled ones.

## Build and run

Open this directory in Android Studio with JDK 17 and Android SDK 37 installed. Sync Gradle and run the **app** configuration on a phone or emulator. The included Gradle wrapper also works from PowerShell.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
android run --apks=app/build/outputs/apk/debug/app-debug.apk --activity=dev.catalyst.board.MainActivity
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. On macOS or Linux use `./gradlew` for Gradle tasks. Use a disposable emulator for `:app:connectedDebugAndroidTest` because Gradle can uninstall the debug app after testing.

The single Kotlin module uses Jetpack Compose, a ViewModel and Room. Board coordinates are independent of screen density. Room stores the camera and papers, and each thread is a unique ordered pair of paper IDs with cascading deletion. The versioned schema lives in [app/schemas](app/schemas).

## Release builds

Run `.\gradlew.bat :app:assembleRelease`. On the original Windows signing account, run `.\tools\sign-release.ps1` with Android Build Tools 37.0.0 installed. It signs and verifies `dist/Catalyst.apk`. The private key and Windows-protected password are kept outside this repository under `%USERPROFILE%\.android\catalyst-release`. Preserve the key and a recoverable password backup securely. The encrypted password file depends on the Windows account and machine. Use `-CreateKey` only for a new, independent distribution. A different key cannot update existing installs.

## License

Catalyst is released under the [MIT License](LICENSE). The bundled [Anton](app/src/main/assets/licenses/Anton-OFL.txt) and [Courier Prime](app/src/main/assets/licenses/CourierPrime-OFL.txt) fonts retain their SIL Open Font Licenses.
