# Catalyst

Capture an idea. Connect the dots.

[Visit the Catalyst website](https://hirak8918.github.io/Catalyst/) · [Download the Android APK](https://github.com/hirak8918/Catalyst/releases/latest/download/Catalyst.apk)

Catalyst is a local-first Android workspace for sudden ideas. Capture text, photos, voice recordings and links on a zoomable board. Group ideas into clusters and draw connections between them. The screenshots below show Catalyst 1.1.1 on an Android emulator.

<p>
  <img src="screenshots/connected.png" width="32%" alt="Five ideas linked on the board with a photo and an Identity cluster">
  <img src="screenshots/editor.png" width="32%" alt="Editing an idea with photo, voice and cluster controls">
  <img src="screenshots/link-preview.png" width="32%" alt="A website preview in the editor">
</p>

[Browse all six screenshots](screenshots/) · [Sample PNG export](https://github.com/hirak8918/Catalyst/releases/download/v1.1.1/board-export.png) · [Testing report](TESTING.md) · [Releases](https://github.com/hirak8918/Catalyst/releases)

## Install

On Android 8.0 or later, [download Catalyst.apk](https://github.com/hirak8918/Catalyst/releases/latest/download/Catalyst.apk). Open the download, allow installation from that app if Android asks, then tap **Install**. You can turn the installation permission off again afterward.

The debug APK is a separate installation with a separate board. Keep using the release APK for your own notes. To upgrade, install a new release over the existing app. Uninstalling or clearing app data removes the board. There is no account, cloud sync or tracking. Use **Back up board** before uninstalling.

## Use the board

**Add idea** opens a card. Text and attachments save automatically. You can save a photo or voice note without typing.

- **Photo** opens the system picker. Each idea can hold one photo. Catalyst stores a private JPEG copy up to 2048 pixels per side. The input limit is 64 MiB.
- **Voice note** records up to 30 minutes with microphone permission. Stop and save, or discard. Leaving the app stops and saves an active recording. Tap **Play** to listen.
- Paste a web address starting with `https://` or `http://` into a title or note. The first supported link displays an offline card. **Load preview** sends the URL to the public HTTPS site for a title and description. Metadata lasts for that editing session. Redirects are skipped. **Open link** launches your browser.
- **Add to cluster** creates a named area or joins an existing one. Use the board menu to zoom to a cluster. Remove a card from its cluster in the editor.
- **Export as PNG** saves an image of the entire board. Long notes are abbreviated and audio is marked with a label. Image size is limited to 4096 pixels per edge and 6 megapixels.
- **Back up board** saves an unencrypted ZIP of notes, links, cluster names, board position, photos and recordings. Keep it private. **Restore backup** replaces your board after confirmation. Back up current work first. Limits are 10,000 cards, 100,000 connections, 16 MiB of text, 20 MiB per attachment and 1 GiB total media.
- Drag the background to pan. Pinch to zoom. Hold a card until it lifts, then move it. Tap the frame icon to see all ideas.
- Tap a card to edit. Choose **Connect**, tap each target, then **Done**. Each thread saves immediately. In the editor, tap a linked idea to open it or its **×** to remove that thread.
- Tap the magnifying glass to search any part of a title. Pick a result to center and highlight that card. A blank search lists every idea, including untitled ones.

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

Catalyst is released under the [MIT License](LICENSE). The Android app uses [Space Grotesk](app/src/main/assets/licenses/SpaceGrotesk-OFL.txt) throughout. The website also uses [Doto](docs/assets/Doto-OFL.txt). Both fonts are distributed under the SIL Open Font License.
