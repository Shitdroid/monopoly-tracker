# Monopoly Tracker

An offline Android tracker for real-life Monopoly games. It keeps every player's cash, position, jail status and properties in one place, so nobody has to do the maths by hand or leave paper notes on the table.

The app speaks **English and Bengali**, plays both an **English classic board** and a **Bangla board**, and works with the physical game you already own.

> Status: the features below are in the app and the debug APK builds. The builds are not run on a device or emulator in the build machine, so please test a new APK before you rely on it for a full game. The board data is marked `"verified": true` and uses the classic rents; check it against your own board before you trust the rent numbers.

## What it does

- **Two ways to start** — create a new game, or record a game that is already in progress through a 3-step wizard that saves a draft.
- **Player tracking** — cash, board position, jail turns, Get Out of Jail Free cards and bankruptcy. Each player's name is written in the colour of their token.
- **Dice auto-move** — type the dice total, and the app works out the new square. The move prompt then offers the next step: collect rent, record tax, buy the property or edit it.
- **One-tap actions** — buy an unowned property or take rent with one tap. The app uses the dice total of the last move for the rent.
- **Next turn** — shows the next player under the current player, and a message names them after each end turn.
- **Property tracking** — owner, mortgage state, houses and hotel per space, grouped by colour set.
- **Rent helper** — shows the rent with its basis (base rent, monopoly bonus, houses, hotel, railway count, utility dice total) and asks you to confirm before money moves.
- **Money moves** — rent, tax, Go salary, jail fine, Free Parking pot and free transfers between players, with a keypad and quick amount presets.
- **Debt and loans** — lend money to a player, move unpaid rent to a debt with the collector's agreement, and collect a debt later. Partial payment is allowed.
- **Trades** — pick two players, choose properties and cash on each side, then make the trade in one step. Properties with buildings must be cleared first.
- **Auctions** — auction an unowned property, name the winner and the bid, or record "no sale".
- **Bankruptcy settlement** — sell the buildings, give cash and properties to the creditor (or back to the bank), move debts and remove the player from the game.
- **Undo** — every operation is stored as a snapshot. One tap puts the game back the way it was, including cash, properties and debts.
- **History** — a list of every money and property event in the game.
- **Board map** — a fixed, full-board view. Each cell shows its full name, cut only with an ellipsis when the space runs out. Labels sit at the same level in every cell, under the colour bar, and the board corners match the cell corners. Tap a space for a large card with the owner and the full rent table.
- **Backup and transfer** — export a game to a JSON file and import it again, on this phone or another one. The file keeps players, cash, properties, debts and the history.
- **Statistics** — turns, owned spaces, buildings and a per-player table: cash, property value, net worth, rent paid and rent received.
- **Bilingual UI** — English and Bengali, independent of the board edition. Western or Bangla digits, your choice.

## Screens

| Screen | Purpose |
| --- | --- |
| Game list | Open a saved game, start a new one, or record an existing one |
| New game | Choose board, players, tokens and starting cash |
| Existing game wizard | Enter the state of a game already on the table, with draft saving |
| Game overview | Current player, board map, players, pot, debts and final standings |
| Properties | Grouped property list — the main editing surface |
| Property editor | Owner, mortgage, houses, rent collection |
| Transfer | Move money between players or the bank |
| History | Event log for the game |
| Statistics | Net worth, rent and money totals for each player |

## Tech stack

- **Kotlin** with **Jetpack Compose** (Material 3)
- **Room** for local storage, **KSP** for the compiler
- **ViewModel + StateFlow** with a repository layer over Room
- **Navigation Compose**
- Board data as versioned **JSON** in `app/src/main/assets/boards/`
- Bundled **Noto Sans Bengali** font (SIL Open Font License)

Versions are pinned in [`gradle/libs.versions.toml`](gradle/libs.versions.toml): AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.12.00, Room 2.8.5, minSdk 26, targetSdk 37.

## Project layout

```
app/src/main/java/com/monopolytracker/
├── data/
│   ├── board/        JSON loading and config validation
│   ├── local/        Room entities, DAOs, database, snapshot codec
│   └── repository/   GameRepository — all game operations and undo
├── domain/
│   ├── model/        Board, Game, transactions and events
│   └── rules/        RentCalculator, MoneyFormat, StateValidator
└── ui/
    ├── common/       Shared Compose components
    ├── games/ setup/ overview/ properties/ transfer/ history/
    └── theme/
app/src/main/assets/boards/   bangla_monopoly_v1.json, english_monopoly_classic_v1.json
app/src/main/res/values/      strings.xml (English)
app/src/main/res/values-bn/   strings.xml (Bengali)
```

## Build and run

You need **Android Studio** (latest stable) with **JDK 17** and the Android SDK for API 37 installed.

1. Open the project folder in Android Studio and let Gradle sync.
2. Run the `app` configuration on a device or emulator with Android 8.0 (API 26) or newer.

From the command line:

```bash
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## Board data

Each board is a JSON file with 40 spaces, colour groups, prices, rents, mortgage values and rules such as starting cash, Go salary and jail fine. Property names follow the board's own language, so the Bangla board shows Bengali names even when the UI is in English.

To correct a board, edit the JSON, set `"verified": true` and bump `dataVersion`. No Kotlin change is needed.

## Roadmap

Out of scope for the MVP, planned next:

- Hard enforcement of the house and hotel supply
- Auctions that run the bids inside the app, not at the table
- A trade offer that waits for the other player's answer

## Third-party notices

`res/font/noto_sans_bengali.ttf` is Noto Sans Bengali by Google, under the SIL Open Font License. The licence text is in [`app/src/main/assets/OFL-NotoSansBengali.txt`](app/src/main/assets/OFL-NotoSansBengali.txt).
