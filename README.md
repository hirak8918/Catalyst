# Catalyst

**[Catalyst v1.2.2](https://github.com/hirak8918/Catalyst/releases/tag/v1.2.2)** · Android 8.0+ · MIT

[Visit the Catalyst website](https://hirak8918.github.io/Catalyst/) · [Download the Android APK](https://github.com/hirak8918/Catalyst/releases/latest/download/Catalyst.apk)

Catalyst is a local-first Android workspace for sudden ideas. Collect notes, photos, recordings and links on separate boards. Connect related cards and explore your work on a map.

<p>
  <img src="screenshots/connected.png" width="32%" alt="Five ideas linked on the board with a photo and an Identity group">
  <img src="screenshots/boards.png" width="32%" alt="Switching between boards">
  <img src="screenshots/profile.png" width="32%" alt="Profile name, idea map and totals">
</p>

[Browse screenshots](screenshots/) · [Sample PNG export](https://github.com/hirak8918/Catalyst/releases/download/v1.2.2/board-export.png) · [Testing report](TESTING.md) · [Releases](https://github.com/hirak8918/Catalyst/releases)

## What changed in 1.2.2

- **Share card** opens a live preview. Catalyst creates the 1080 × 1260 PNG only when you tap **Share PNG**. You can edit the display name before sharing.
- Canvas movement updates the card and thread layers independently of the rest of the workspace. Switching tabs keeps the dock in place.
- The [first idea editor](screenshots/quick.png) puts Save at the top. The [board menu](screenshots/board-menu.png) explains what each export and restore action does.
- [Search results](screenshots/search.png) group matches by board. Clearing a search returns focus to the input, and a failed search can be retried in place.

## Install and update

On Android 8.0 or later, [download Catalyst.apk](https://github.com/hirak8918/Catalyst/releases/latest/download/Catalyst.apk). Open the download, allow installation from that app if Android asks, then tap **Install**. You can turn the installation permission off again afterward.

**Coming from v1.1.1 or earlier?** Install the latest APK manually over your existing app. Your ideas move into **My board**. Keep Catalyst installed throughout the update. Uninstalling or clearing app data removes all your boards. The debug APK installs separately.

Starting with v1.1.2, the release app checks GitHub for a new stable version when opened or resumed, at most once every 24 hours. You can also use **Profile → Check for updates** at any time. The check sends no board data. Debug builds check only on request.

Tap **Update now** to download the APK. Catalyst checks the file size, SHA-256 digest, package name, version and signing certificate. When retrying a completed download, Catalyst can reuse a cached APK after checking it again. Android may run a [Google Play Protect scan](https://support.google.com/googleplay/answer/2812853?hl=en) during installation. If prompted, allow installs from Catalyst in Android settings, then confirm the update in Android.

## Support Catalyst

Open **Profile** and scroll to **Star Catalyst on GitHub**. After you connect ideas or export a board, an invitation can appear here. Choose **Open GitHub** to visit the repository, **Star later** to be reminded after three further days of use, or **No thanks** to stop reminders. Catalyst remembers your choice locally and never checks whether you starred the project.

## Get around

- **Canvas** opens your active board. On an empty board, choose **Write an idea**, **Photo** or **Voice**. Tap **Save** to pin a thought. Use **Full editor** to add an optional title and color. Tap **+** above the dock to add another idea. Text and attachments save automatically. A photo or voice note can stand alone.
- **Boards** lists recently edited boards first, with previews, idea counts and a **Current** marker. Tap **Create**, type a name and press **Done** on your keyboard or **Create** in the dialog. Tap any board to open it.
- **Profile** shows your totals and an interactive map. Pinch to zoom or tap a point to jump to a board or idea. Tap **Add name** above the map or in the sharing preview to put your name or handle on the card. Your name stays on your device until you share the image. Clear the field and save to hide your name. The image includes your totals and graph, with no board names, idea titles, note text or attachments.
- **Dark mode** in Profile overrides your phone’s theme. The setting persists across launches.

## Use the board

- **Photo** opens the system picker. Each idea can hold one photo. Catalyst stores a private JPEG copy up to 2048 pixels per side. The input limit is 64 MiB.
- **Voice note** shows a recording light, timer and live sound level. Tap **Stop & save** or **Discard**. Leaving the app or reaching 30 minutes stops and saves the recording.
- **Link previews** load automatically when you paste or open a supported HTTPS link in the editor. This contacts the linked site and may contact redirect destinations and thumbnail hosts. For YouTube videos, Catalyst uses the video ID to request the title and thumbnail. The canvas uses cached previews. Avoid pasting private links you do not want fetched.
- **Add to a board** in the full editor lets you choose a board or create one. A new, unlinked idea goes to that board. For existing cards or linked drafts, **Add a copy** keeps the original and its connections intact.
- **Group on this board** collects related cards in a named area. Groups from older versions still work. Open the board menu to zoom to one.
- **Export as PNG** saves an image of the entire board. Long notes are abbreviated and audio is marked with a label. Image size is limited to 4096 pixels per edge and 6 megapixels.
- **Back up board** saves the active board as an unencrypted ZIP with its notes, links, groups, position, photos and recordings. Back up each board separately and keep the files private. **Restore backup** replaces only the active board after confirmation. To keep its contents, create a new board before restoring. Limits are 10,000 cards, 100,000 connections, 16 MiB of text, 20 MiB per attachment and 1 GiB total media.
- Drag the background to pan. Pinch to zoom. Hold a card until it lifts, then move it. Tap the frame icon to see all ideas.
- **Related idea** creates a second card next to the first. In any card, **Add related** starts a new linked idea. **Undo** removes the most recent thread and keeps both cards.
- Tap a card to edit. Choose **Connect**, tap each target, then **Done**. Each thread saves immediately. In the editor, tap a linked idea to open it or its **×** to remove that thread.
- Tap the magnifying glass to search titles, note text, URLs and group names. Choose **All boards** to search everywhere, or open **Find an idea** in Profile. Pick a result to center and highlight that card. A blank search lists every idea, including untitled ones.

## Build and run

Open this directory in Android Studio with JDK 17 and Android SDK 37 installed. Sync Gradle and run the **app** configuration on a phone or emulator. The included Gradle wrapper also works from PowerShell.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
android run --apks=app/build/outputs/apk/debug/app-debug.apk --activity=dev.catalyst.board.MainActivity
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. On macOS or Linux use `./gradlew` for Gradle tasks. Use a disposable emulator for `:app:connectedDebugAndroidTest` because Gradle can uninstall the debug app after testing.

The single Kotlin module uses Jetpack Compose, ViewModels and Room. Each board has its own viewport, cards and connections. The versioned schema lives in [app/schemas](app/schemas).

## Release builds

For in-app discovery, increment both Android version fields, publish a stable GitHub release tagged `vMAJOR.MINOR.PATCH` and mark it latest. Upload `Catalyst.apk` and `Catalyst-debug.apk` with their original signing keys. The updater reads the asset digests from GitHub.

Run `.\gradlew.bat :app:assembleRelease`. On the original Windows signing account, run `.\tools\sign-release.ps1` with Android Build Tools 37.0.0 installed. It signs and verifies `dist/Catalyst.apk`. The private key and Windows-protected password are kept outside this repository under `%USERPROFILE%\.android\catalyst-release`. Preserve the key and a recoverable password backup securely. The encrypted password file depends on the Windows account and machine. Use `-CreateKey` only for a new, independent distribution. A different key cannot update existing installs.

## License

Catalyst source code is released under the [MIT License](LICENSE). The Android app uses [Space Grotesk](app/src/main/assets/licenses/SpaceGrotesk-OFL.txt) throughout. The website also uses [Doto](docs/assets/Doto-OFL.txt). Both fonts are distributed under the SIL Open Font License.

The supplied SpongeBob artwork in [the GitHub invitation](app/src/main/res/drawable-nodpi/star_invitation.png) and its appearance in screenshots are excluded from the MIT license. Rights remain with the respective owners.
