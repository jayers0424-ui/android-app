# Crownloop (working title)

An original Android game that mixes a deck builder with a loop board of Holdings you buy, upgrade and fight over.
The design doc lives in the project's Claude Doc "Deck Builder Board Game: Design Doc".

## Modules

| Module | What it is |
| --- | --- |
| `rules-engine` | Pure Kotlin game rules: board, cards, turns, challenges, Renown, and a simple AI opponent. No Android code, so it is fast to test and can later run on a server for online play. |
| `simulator` | Command-line tool that plays AI-vs-AI games and prints balance numbers. |
| `app` (next milestone) | Android app in Jetpack Compose that shows the game and sends player actions to the engine. |

## Commands

```
./gradlew test                                # run the rules tests
./gradlew :simulator:run --args="1000 2"      # 1000 AI games with 2 players
```

Requires JDK 17 or newer.

## Status

Milestone 1 (rules engine) is done. Card names, numbers and rules are placeholders for playtesting;
tune them in `Rules` (rules-engine/.../Board.kt) and `CardLibrary` (Cards.kt).
