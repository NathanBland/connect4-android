# Pass and Play

Two-player games for one Android phone: take a turn, pass it over. Or, if you'd rather, use two phones, nearby or over the internet.

<img src="docs/home.png" width="240" alt="The list of games"> <img src="docs/reversi.png" width="240" alt="A game of Reversi"> <img src="docs/rules.png" width="240" alt="The How to play sheet">

Kotlin, Jetpack Compose and Material 3. Android 7.0 or newer. No ads or accounts. Sharing one phone needs no permissions and never goes online.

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
| Nine Men's Morris | Line up three to take a man, until the other player has two or can't move | [Wikipedia](https://en.wikipedia.org/wiki/Nine_men%27s_morris) |
| Hex | Join your two sides of a 9 by 9 board, with the swap rule | [Wikipedia](https://en.wikipedia.org/wiki/Hex_(board_game)) |
| Wall Race | Get your pawn across first, while walls slow the other player | [Gigamic](https://en.gigamic.com/game/quoridor) (two players) |
| Four Alike | Line up four pieces with a trait in common, using pieces your opponent picks for you | [Gigamic, 2016](https://export.gigamic.com/wp-content/uploads/2021/01/INS-RULE_QUARTO-CLASSIC_11-2016.pdf) |

Every game has a **How to play** button with its rules. Whoever started a game goes second in the next one. Matches and win counts are saved on the phone, so you can leave a game and come back to it.

Where the published rules are silent or need a referee, the app decides:

- Four in a Row: a full board is a draw.
- Pop Out: the same position three times is a draw.
- Reversi: equal counts are a draw.
- Checkers: the third time a position comes up, or 40 moves each with no capture and no man moved, is a draw without either player claiming it.
- Chess: threefold repetition and the 50-move rule draw the game without a claim. Positions where checkmate is impossible are only recognized by the pieces left, not by locked pawns.
- Ultimate Tic-Tac-Toe: a drawn small board counts for neither player.
- Nine Men's Morris: two mills made at once remove only one man, flying is allowed, and the third time a position comes up, or 50 moves each with no mill after all men are placed, is a draw.
- Hex: the board is 9 by 9 rather than the usual 11 by 11, to keep cells big enough to tap on a phone. Swapping takes over the opening stone and its color.
- Wall Race: the third time the pawns stand the same way with the same player to move, and no wall placed in between, is a draw. The side step past a pawn also applies when the board's edge is behind it, not only a wall.
- Four Alike: a completed line wins by itself, with nothing to call out, and the 2 by 2 squares variation isn't used. Height is shown as size.
- All games: a game you abandon doesn't count, and taps are ignored for a moment after each move so a double tap can't play your opponent's turn.

## Two phones (optional)

**Play on two phones** is below the games. Pick a game on either phone and it opens on both. Each player can only move on their own turn, and Chess, Checkers, Mancala and Wall Race turn the board to face each player.

Undoing a move or abandoning a game asks the other player first. If the connection drops, the phones reconnect by themselves. These games are saved separately from the ones on a shared phone, and come back the next time the same two phones connect, whichever way they do it. Both phones need compatible versions of the app.

### In the same room, over Bluetooth

On one phone, tap **Wait for the other phone**. On the other, tap **Find the other phone** and pick the first one. No pairing or internet is needed.

Android asks for the Nearby devices permission the first time (Location on Android 11 and older, to find phones). The connection isn't encrypted; it only carries phone names, a random ID and game moves.

### Over the internet

On one phone, tap **Get a code** and send the code to the other player, who enters it and taps **Join**. The code only works while it is on screen.

- The phones connect directly to each other with [WebRTC](https://webrtc.org), which encrypts the connection.
- The free public [PeerJS](https://peerjs.com) server introduces them. It sees the code and both internet addresses, but not the games. If it is down, new connections aren't possible.
- Public STUN servers from Google and Cloudflare tell each phone its own internet address. The other player's phone learns it too.
- There is no relay server, so some networks can't connect, most often when both phones are on mobile data. Wi-Fi on one or both usually helps.
- Only ARM phones have this option, which is nearly all of them.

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

Two-phone play needs nothing more: both kinds of connection send the same `Int` moves. If the board has a near and a far side, wrap it in `Facing`.

Each game's tests play thousands of random games and compare every position with a separate brute-force check of the rules. Chess, Checkers and Reversi are also checked against published counts of the positions reachable after a given number of moves.

This is a personal project, not affiliated with Hasbro or any other game publisher.

Includes [WebRTC](https://webrtc.org) (BSD license, built by [webrtc-sdk](https://github.com/webrtc-sdk/android)) and [OkHttp](https://square.github.io/okhttp/) (Apache 2.0).
