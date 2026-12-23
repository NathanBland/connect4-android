# Pass and Play

Two-player games for one Android phone: take a turn, pass it over.

<img src="docs/home.png" width="240" alt="The list of games"> <img src="docs/reversi.png" width="240" alt="A game of Reversi"> <img src="docs/rules.png" width="240" alt="The How to play sheet">

Kotlin, Jetpack Compose and Material 3. Android 7.0 or newer. No ads, accounts, permissions or network access.

## Games

| Game | Goal | Rules from |
|---|---|---|
| Four in a Row | Drop discs and line up four | [Milton Bradley, 1990](https://www.hasbro.com/common/instruct/ConnectFour.PDF) |
| Pop Out | The same, but you can also pop your own discs out of the bottom | [Hasbro, 2009](https://www.hasbro.com/common/documents/dad2614d1c4311ddbd0b0800200c9a66/1EF6874419B9F36910222EB9858E8CB8.pdf) |
| Five in a Row | Gomoku: line up five stones on a 15 by 15 board; more than five also wins | [Wikipedia](https://en.wikipedia.org/wiki/Gomoku) (freestyle) |
| Reversi | Trap discs to turn them your color, and finish with the most | [World Othello Federation](https://www.worldothello.org/about/about-othello/othello-rules/official-rules/english) |
| Checkers | American rules: jumps are mandatory, and kings move one square at a time | [World Checkers/Draughts Federation](https://www.wcdf.net/rules/rules_of_checkers_english.pdf) |
| Chess | Checkmate the other king, with castling, en passant and promotion | [FIDE Laws of Chess](https://handbook.fide.com/chapter/E012023) |
| Dots and Boxes | Draw lines and claim the most boxes on a 5 by 5 grid | [Wikipedia](https://en.wikipedia.org/wiki/Dots_and_boxes) |
| Ultimate Tic-Tac-Toe | Win three small boards in a row, where each move picks your opponent's board | [Wikipedia](https://en.wikipedia.org/wiki/Ultimate_tic-tac-toe) |
| Mancala | Sow seeds and capture the most (Kalah, six pits of four seeds) | [Wikipedia](https://en.wikipedia.org/wiki/Kalah) |

Every game has a **How to play** button with its rules. Whoever started a game goes second in the next one. Matches and win counts are saved on the phone, so you can leave a game and come back to it.

Where the published rules are silent or need a referee, the app decides:

- Four in a Row: a full board is a draw.
- Pop Out: the same position three times is a draw.
- Reversi: equal counts are a draw.
- Checkers: the third time a position comes up, or 40 moves each with no capture and no man moved, is a draw without either player claiming it.
- Chess: threefold repetition and the 50-move rule draw the game without a claim. Positions where checkmate is impossible are only recognized by the pieces left, not by locked pawns.
- Ultimate Tic-Tac-Toe: a drawn small board counts for neither player.
- All games: a game you abandon doesn't count, and taps are ignored for a moment after each move so a double tap can't play your opponent's turn.

## Install

1. On the phone, download the APK from the [latest release](https://github.com/NathanBland/pass-and-play/releases/latest).
2. Open it, allowing installs from that source if asked. Or, from a computer, run `adb install` with the file.

Every push also builds an APK, attached to its run under **Actions** (needs a GitHub sign-in).

The APK is signed with a throwaway debug key that differs on each build machine. If an update won't install, uninstall the old version first. Publishing to a store would need a real signing key.

## Build and test

Needs JDK 21 and the Android SDK (platform 37.2).

```sh
./gradlew assembleRelease            # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest  # needs an emulator or device; not run in CI
```

## Adding a game

1. Write the rules as an immutable `Position` in plain Kotlin, with every move encoded as one `Int`. Saving, restoring and undo then work by replaying moves.
2. Describe it with a `GameInfo`: name, rules text, icon, sides and a board composable.
3. Add it to the list in `Games.kt`.

Each game's tests play thousands of random games and compare every position with a separate brute-force check of the rules. Chess, Checkers and Reversi are also checked against published counts of the positions reachable after a given number of moves.

This is a personal project, not affiliated with Hasbro or any other game publisher.
