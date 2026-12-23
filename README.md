# Connect 4 for Android

Two players, one phone. Take turns dropping discs; the first to line up four wins.

<img src="docs/screenshot.png" width="280" alt="Red wins with a diagonal line of four">

Kotlin, Jetpack Compose and Material 3. Android 7.0 or newer. No ads, accounts, permissions or network access.

## Rules

- The board has 7 columns and 6 rows, and each player has 21 discs.
- Players alternate, dropping one disc into any column that isn't full.
- The first to get four in a row horizontally, vertically or diagonally wins.
- Whoever started this game plays second in the next.
- If the board fills with no four in a row, it's a draw.

The first four come from the [1990 Milton Bradley instructions](https://www.hasbro.com/common/instruct/ConnectFour.PDF). They don't mention a full board; calling it a draw is the [usual convention](https://en.wikipedia.org/wiki/Connect_Four).

App choices: Red starts the first game, and a game you abandon doesn't count, so the same player starts again. Taps are ignored until the falling disc lands, so a double tap can't play your opponent's turn.

## Install

1. On the phone, download [`connect4.apk`](https://github.com/NathanBland/connect4-android/releases/latest/download/connect4.apk) from the latest release.
2. Open it, allowing installs from that source if asked. Or, from a computer, run `adb install connect4.apk`.

Every push also builds an APK, attached to its run under **Actions** (needs a GitHub sign-in).

The APK is signed with a throwaway debug key that differs on each build machine. If an update won't install, uninstall the old version first. Publishing to a store would need a real signing key.

## Build and test

Needs JDK 21 and the Android SDK (platform 37.2).

```sh
./gradlew assembleRelease            # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest  # needs an emulator or device; not run in CI
```

`Game.kt` holds the rules in plain Kotlin. Its tests compare 20,000 random games with a brute-force check of all 69 possible winning lines.

Connect 4 is a trademark of Hasbro. This is a personal project, not affiliated with Hasbro.
