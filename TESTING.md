# Catalyst testing

## Version 1.2.2

- All 21 local tests and 45 Android tests passed. Lint reported 0 errors and 19 warnings, including 13 dependency and tooling notices and a new Compose parameter ordering warning.
- Installed the signed 1,983,909-byte APK over v1.2.1 on a Pixel 7 Android 17 emulator. Both releases use the same signing certificate. The five ideas, five connections, photo, group and profile name remained available. Tested the board PNG export, Android share sheet, live link preview, voice recording and discard, dark mode, and creating a second board with linked ideas.
- Recorded five openings of **Share card** on each signed release with the same five-idea board. The median interval from visible dialog dimming to the first visible card fell from **507 ms** (525, 251, 413, 518, 507) to **13 ms** (23, 13, 9, 29, 5). These are frame-based estimates of the visible delay inside the dialog. They exclude time before the dialog appears. Recording overhead, frame rate and software rendering limit precision. Physical devices will vary.
- A new test opens and cancels the preview twice and checks that no PNG appears in the cache. Export tests verify 1080 × 1260 dimensions, optional display name and identical PNG content after changing private idea titles and board names.
- A new canvas test checks that camera changes skip workspace recomposition and that switching boards preserves the camera. The emulator cannot validate physical microphone quality, haptics or Play Protect timing.
- Verified the website in Chromium at 11 viewport sizes. All 15 gallery images loaded. Tested swipe, keyboard navigation, download links, the QR code and the creator button.

## Version 1.2.1

- All 21 local tests and 43 Android tests passed. Android lint reported 0 errors and 18 warnings, including 13 notices about newer tooling or dependencies.
- Enabled code and resource shrinking for release builds. The signed APK went from 8,908,440 to 1,967,525 bytes. Both versions have the same signing certificate. Download size and elapsed installation time are different measures. Actual timing depends on the network, phone and Android security checks.
- Installed the signed APK over v1.2.0 on a Pixel 7 Android 17 emulator. The existing five cards, five links, photo and named group remained available. Verified PNG export, a live link preview, the voice recording dialog and discard.
- Tested a first idea on a new board, an autosaved idea sent to an existing board, linked copies, cleared drafts and preservation of the original connections. The database format is unchanged.
- Confirmed [Add name](screenshots/add-name.png) above the map and added a display name from the [sharing preview](screenshots/share-preview.png). Verified the [GitHub invitation](screenshots/star-prompt.png), the exact repository target, permanent dismissal and three distinct later usage days with simulated dates.
- Updater tests check cached downloads, corrupt files, retries, file size, digests, package identity, signing certificates and version checks. The emulator does not reproduce a physical phone’s Play Protect scan, microphone or haptics.
- Verified the website at 11 viewport sizes including light and dark modes. The 15-image gallery, QR code, download links and creator button passed.

## Version 1.2.0

- All 20 local tests and 38 Android tests passed. Debug and release APKs built successfully. Lint reported 0 errors and 5 warnings covering EXIF, backup configuration, resource qualifiers and a Canvas extension.
- Installed the signed update over v1.1.4 on a disposable Pixel 7 emulator running Android 17. The signing certificates matched. The display name, photo, cluster, five cards and five threads remained. Exported the board as a PNG.
- Started a second board with [quick capture](screenshots/quick.png) and added a [related idea](screenshots/related.png). Verified that Undo keeps both ideas, cancellation leaves no blank card and rapid navigation keeps the dock stable.
- [Search](screenshots/search.png) returned matches from both boards. Tapping a match opened the right board and centered the card. A regression test covers short excerpts and the Android suite covers cross-board navigation.
- Confirmed [dark mode](screenshots/dark.png) after a cold restart, checked the [inline GitHub invitation](https://github.com/hirak8918/Catalyst/blob/v1.2.0/screenshots/star-prompt.png) and compared the labeled profile with the [share preview](screenshots/share-preview.png). Board names and card titles were absent from the preview.
- Checked the live website link preview, opened the microphone prompt, watched the recording timer and discarded the recording. The emulator used software graphics and no audio input. Physical microphone quality, haptic feedback and TalkBack were outside this run.
- Tested the local website at 11 viewport sizes from 320 to 1920 pixels wide, including dark mode. Verified all 13 screenshots loaded, touch and keyboard gallery navigation, the FAQ, creator link and the encoded APK address.

## Version 1.1.4

- All 18 local and 36 Android tests passed. Both APKs built successfully. Lint reported 0 errors and 5 warnings.
- Installed signed v1.1.4 over v1.1.3 on a Pixel 7 Android 17 emulator. The signing certificates matched. The profile name, five ideas, five links, cluster and photo remained.
- The [GitHub invitation](https://github.com/hirak8918/Catalyst/blob/v1.1.4/screenshots/star-prompt.png) appeared on launch. After selecting **No thanks** and forcing a cold restart, the board opened without the invitation. The Profile link handed Android the exact repository URL. Chrome opened its first-run screen.
- Automated tests checked that the invitation waits for saved ideas, yields to blocking dialogs and opens GitHub only on an explicit tap. Opening the Profile link first also suppresses the invitation.

## Version 1.1.3

- **Automation** — 18 local and 33 Android tests passed. Both builds succeeded. Lint reported 0 errors and 8 warnings.
- **Navigation** — The new test checks that Add sits above the trailing edge of the dock and opens the editor. It switches to Profile, Boards and Canvas 64 ms apart, checks the selected tab and verifies that all three tap targets keep their bounds.
- **Upgrade** — Installed the signed 1.1.3 APK over 1.1.2 on a Pixel 7 Android 17 emulator. The same signing certificate was used. All five ideas, the photo, the Identity cluster and five links remained.
- **Frame timing** — On the same five-card board, warmed up with two cycles of Boards → Profile → Canvas, reset Android `gfxinfo`, then ran five cycles with a 650 ms pause between taps. The emulator used SwiftShader software rendering. One run per build gives a rough comparison only. Both runs missed frame deadlines. No physical phone was tested.

| Release | Frames | Median | 95th percentile | Janky frames | High input latency |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1.1.2 | 240 | 65 ms | 150 ms | 95.00% | 33 |
| 1.1.3 | 318 | 48 ms | 89 ms | 79.87% | 160 |

The new animation produced more frames and lower median frame times. Android also counted more high-input-latency frames, so this test cannot establish a touch latency improvement.

## Version 1.1.2

- **Automation** — 18 local tests and 32 Android tests passed. Debug and release builds succeeded. Lint reported 0 errors and 8 warnings. Device tests used a Pixel 7 Android 17 emulator with host audio disabled.
- **Upgrade** — Installed signed 1.1.2 over 1.1.1. The sample board retained its five notes, photo, cluster and five links. Both release APKs had the same signing certificate. Selecting a point in Profile jumped to the corresponding note in Canvas.
- **Boards** — Tested migration from both earlier database schemas. Checked first-idea creation, switching immediately after saving, independent camera positions, duplicate idea IDs on separate boards, attachment retention and isolated restore.
- **Profile** — Checked name editing and persistence across tabs. Verified a 1080 × 1260 PNG changes when the display name changes and remains byte-identical when private titles and board names change. The Android share sheet opened with an image.
- **Media** — A public YouTube short URL loaded a title and thumbnail in the editor without a separate button. The preview also appeared on the canvas. Checked the recording timer, indicator and silent baseline. Actual microphone response still needs a physical phone.
- **Updates** — A simulated newer stable release displayed the update prompt. Tests covered download integrity, rejection of mismatched signatures and versions, and ignoring draft and prerelease builds. The published v1.1.1 client predates the updater.

## Version 1.1.1

- **Upgrade** — On a Pixel 7 Android 17 emulator, restored a sample board in 1.1.0 and installed the signed 1.1.1 APK over it. Five notes, five links, the photo and the Identity cluster remained. Both releases have the same signing certificate.
- **Typography** — Checked the board, empty state, editor, menu, recording dialog, loaded link preview and exported PNG. The release APK contains one font, Space Grotesk. Host audio was disabled. No physical phone was tested.
- **Checks** — All 13 local tests and 22 Android tests passed. Lint reported 0 errors and 8 warnings. Both APK signatures verified.
- **Website** — Checked the gallery, APK and QR targets, and creator button in Chromium at 11 viewport sizes from 320 to 1920 pixels wide.

## Version 1.1.0

Tested on a Pixel 7 Android 17 emulator with 3,584 MB RAM. The 2 GB setup stopped the initial instrumentation run under system memory pressure. The full suite passed with the larger configuration. No physical phone was tested.

- **Upgrade** — Installed the 1.0.1 release, created a note named “Field studies”, then installed the signed 1.1.0 release over it. The same note appeared on the board and opened in the new editor. Both releases have the same signing certificate.
- **Automated checks** — 13 JVM tests and 22 Android tests passed. Coverage includes Room migration from schema 1, rollback on failed board replacement, cluster assignment and focus, media validation, backup round trips, export beyond the viewport, and opt-in link previews. Android lint reported 0 errors and 17 warnings.
- **Capture** — Imported the fold logo with Android’s photo picker. Recorded, saved and played a voice clip on the emulator with host audio disabled. This tested the recording workflow only. Microphone and speaker quality need a physical phone.
- **Links** — Verified that the local link card appears before fetching metadata. Tapping Load preview retrieved the title and description from the Catalyst website.
- **Files** — Exported the board as a PNG, checked its appearance and verified the ZIP contents. Restored the app-created backup with five notes, five links, one cluster, two photos and a recording using the system picker. An invalid test archive left the prior board unchanged.

## Version 1.0.1

The signed update installed over 1.0.0 on the Pixel 7 emulator. Both release APKs use the same signing certificate. The new ivory fold was checked in the [board header](https://github.com/hirak8918/Catalyst/blob/v1.0.1/screenshots/connected.png), [Android app info](https://github.com/hirak8918/Catalyst/blob/v1.0.1/screenshots/launcher-icon.png) and the app drawer. The board was also checked at 320 dp with 150% text.

All 8 unit tests and 12 Android tests passed. The Android suite took 45.72 seconds. Both APKs passed signature verification. Lint reported 0 errors and 14 warnings. No physical phone was tested.

## Version 1.0.0 baseline

Tested on a Pixel 7 Android 17 emulator (API 37, x86_64, 16 KB pages) with Android CLI, ADB, Gradle, Room and Compose UI tests. All performance and journey data was created for testing. A new install starts empty.

**Final result** — 8 local tests passed, 12 Android tests passed in 33.07 seconds, and both APK signatures verified. Debug and release builds completed. Android Lint reported 0 errors and 14 warnings, covering available dependency updates, the adaptive icon folder qualifier and legacy backup configuration. App backups are disabled.

## Original journeys (v1.0.x)

| Check | Observed result |
| --- | --- |
| First launch | Passed. The signed release opened on the [empty board](https://github.com/hirak8918/Catalyst/blob/v1.0.1/screenshots/empty.png). Add Idea focused the title and opened the keyboard. |
| Capture | Passed. Created [five papers](https://github.com/hirak8918/Catalyst/blob/v1.0.1/screenshots/populated.png), tested every color, title only, body only, emoji and a 5,200-character multiline body. Blank input disabled Done. |
| Editing | Passed. A second database connection verified autosave before Done. Rapid revisions survived closing and reopening. A 513-character title was rejected. |
| Movement | Passed. Panning over paper did not open it. Off-center two-finger zoom preserved the focal point. Long presses moved two connected papers at half zoom while ignoring a second finger. Overview and stacked results were checked. |
| Connections | Passed. Created a triangle, tried self and duplicate links, removed one thread and moved papers. Checked [connection mode](https://github.com/hirak8918/Catalyst/blob/v1.0.1/screenshots/connection-mode.png) and [eight threads](https://github.com/hirak8918/Catalyst/blob/v1.0.1/screenshots/connected.png) visually. |
| Search | Passed. Partial mixed-case title, no matches, body-only exclusion, [live matches](https://github.com/hirak8918/Catalyst/blob/v1.0.1/screenshots/search.png), navigation, [highlight](https://github.com/hirak8918/Catalyst/blob/v1.0.1/screenshots/zoomed-in.png) and reopening the result. |
| Persistence | Passed. After moving papers, zooming and panning, force-stop and cold launch retained all five paper positions by title, the text and four links on the central idea. Room separately verified all fields and links. Background process termination restored a draft with a new process ID. |
| Delete | Passed. Cancel kept the idea. Confirmation removed its threads and kept the unrelated pair. The release build also saved, reopened and deleted a temporary note. |
| Layout and input | Passed on the emulator. Rotated the open [editor](https://github.com/hirak8918/Catalyst/blob/v1.0.1/screenshots/editor.png), used Back and Home, checked the board and editor at 320 dp width with 150% text and restored the emulator defaults. Room round-tripped 200,000 Unicode characters. |
| Visual QA | Reviewed all eight screenshots. Replaced the translucent editor background to prevent underlying text showing through. Verified paper legibility and pin alignment in the [wide view](https://github.com/hirak8918/Catalyst/blob/v1.0.1/screenshots/zoomed-out.png). |

## Performance

The GPU-accelerated run used 3,584 MB of emulator RAM. The board test drove 60 camera changes per size after 10 warm-up frames. The Room test used separate connected datasets. Load time is the median of nine warm reads. Search time is the median of 101 in-memory title filters.

| Ideas | Drawn links | Updates/s | 95th percentile interval | Used JVM heap | Stored links | Load | Search |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 10 | 13 | 60.0 | 16.7 ms | 6 MiB | 17 | 1.40 ms | 0.07 ms |
| 50 | 85 | 60.0 | 16.7 ms | 7 MiB | 97 | 2.11 ms | 0.12 ms |
| 100 | 179 | 60.0 | 16.7 ms | 8 MiB | 197 | 2.29 ms | 0.22 ms |
| 500 | 954 | 50.7 | 33.3 ms | 9 MiB | 997 | 3.67 ms | 0.90 ms |

**Failures and limits.** Android's low-memory killer terminated early test processes, including the original 2 GB stress run and attempts during emulator startup. Dense overviews now draw miniature papers together on one canvas. After startup settled, the revised stress test passed with 2 GB and software rendering at 28.6, 26.7, 37.5 and 29.0 updates/s respectively. The complete suite then passed on the accelerated emulator. The 500-paper overview fell short of 60 updates/s. These are short debug-build measurements of camera update timing and heap snapshots. They cannot establish sustained GPU frame rates or long-term memory usage.

No physical phone, older Android version or live TalkBack session was tested. Automated accessibility checks exercised labels and selecting small papers. Notes are local to the installation. Keep the signing key for upgrades.

## Repeat the checks

Use an isolated emulator for instrumentation. The tests use their own data stores. The manual spot checks used `android run`, `android layout --flat`, `android input`, `android screen capture`, ADB gestures, `am kill` and `am force-stop`.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease :app:lintDebug
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument --user 0 -w dev.catalyst.board.debug.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d -s CatalystPerf:I
```
