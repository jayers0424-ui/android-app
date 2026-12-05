# Crownloop (working title)

An original Android game that mixes a deck builder with a loop board of Holdings you buy, upgrade and fight over.
The design doc lives in the project's Claude Doc "Deck Builder Board Game: Design Doc".

## Modules

| Module | What it is |
| --- | --- |
| `rules-engine` | Pure Kotlin game rules: board, cards, turns, challenges, Renown, and a simple AI opponent. No Android code, so it is fast to test and can later run on a server for online play. |
| `simulator` | Command-line tool that plays AI-vs-AI games and prints balance numbers. |
| `shared-ui` | Game screens in Compose, shared by the Android and desktop apps (compiled into both as a source folder). |
| `app` | Android app in Jetpack Compose: play against 1 to 3 computer rivals. Cartoon placeholder look. |
| `desktop` | Linux/Windows/macOS desktop app (Compose for Desktop) with the same screens. |

## Commands

```
./gradlew :rules-engine:test                  # run the rules tests
./gradlew :simulator:run --args="1000 2"      # 1000 AI games with 2 players
./gradlew :app:assembleDebug                  # build the test APK (needs the Android SDK)
./gradlew :desktop:run                        # play the desktop version
./gradlew :desktop:createDistributable        # desktop app folder with its own Java runtime
```

Requires JDK 17 or newer. Without the Android SDK, set `SKIP_ANDROID=1` to build only the engine and simulator.

Every push and pull request is built on GitHub Actions; the test APK is attached to each run as `crownloop-debug-apk` and the Linux desktop app as `crownloop-linux-x64` (unpack, then run `crownloop/bin/crownloop`).

## Status

Milestone 1 (rules engine) is done. The first playable app is in progress. Card names, numbers and rules are placeholders for playtesting;
tune them in `Rules` (rules-engine/.../Board.kt) and `CardLibrary` (Cards.kt).
