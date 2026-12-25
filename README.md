# Frontier: Elite II - Compose Multiplatform Remake

This project brings *Frontier: Elite II* (David Braben, GameTek, 1993) to modern platforms. The rules are written anew in
Kotlin from a complete description of the DOS version, and checked against what the original does, number by number.

**In the making.** There is no game to play yet. What works: the app reads your own copy of the game, plays the whole
opening in 3D, and shows the three places where a game can start, from each side. Behind that is a library with its
225 pictures, its texts in its own font, and every star system of its galaxy with all bodies.

## Getting the game data

The game itself is not in this repository. You need the files of your own copy of the DOS version of 1993
(`frontier.exe`, `el2g.grf` and the `el2*.ovl` files), as they are on disk or in a zip.

- **Desktop and development builds:** put them into `game-data/`, in capitals or not, single or as one zip.
  Git ignores that folder.
- **The built web page and the Android app:** press "Choose the files or a zip". They stay on your device.

Other releases (Amiga, CD32, translations) are refused, not guessed at.

## Quick Start

```bash
# Desktop
./gradlew :desktopApp:run
./gradlew :desktopApp:run --args="--data-dir /another/folder"

# In the browser, at http://localhost:8080/
./gradlew :webApp:wasmJsBrowserDevelopmentRun

# The web page for others, without any file of the game: webApp/build/dist/wasmJs/productionExecutable
./gradlew :webApp:wasmJsBrowserDistribution

# Android. The debug build carries your game-data/ in it: never give it to others
./gradlew :androidApp:assembleDebug
```

On the page *Systems*, type a star's name (`Sol`, `Barnards Star`), a place (`0,0` is Sol's) or a place with a star's
number (`0,0,3`).

### Keys

| Where | Key | |
|---|---|---|
| Opening | `1` `2` `3`, or a click on the box | Ross 154, Mars, Lave |
| | any other key or a click elsewhere | the choice of a start; once more: start 1 |
| Start | `F1` `F2` `F3` | ahead, behind, from outside |
| | arrows, `-` and `+` | from outside: around the ship, nearer and farther |
| | `Esc`, or *Back* | the opening |
| Everywhere | `Tab`, or *Library* | the library, and back |

`4` and `5` load a saved game in the original; they do nothing yet.

### Modules

- `sharedLogic` — files, numbers, texts, galaxy, drawing. No Compose. Its packages build on each other in one direction:
  `data`, `numbers`, `texts`, `galaxy`, `draw`, `rules`, `screens`. In `draw`: `paint` fills shapes, `model` turns a 3D
  model into shapes, `view` puts the things of a scene before the camera
- `sharedUI` — the Compose screens
- `desktopApp`, `webApp`, `androidApp` — start-up, and finding and keeping the player's files
- `measure` — how long pictures take on the desktop and in a browser; part of no other module

### Tests

```bash
./gradlew :sharedLogic:jvmTest :sharedLogic:wasmJsBrowserTest :sharedUI:jvmTest :sharedUI:wasmJsBrowserTest :desktopApp:test
```

Tests that need the original skip without it. `local.properties` says where it is:

```properties
# default: game-data
frontier.game.dir=...
# default: ../exports; tables taken out of the original
frontier.exports.dir=...
# default: ../.fe2/reference; recordings of the original
frontier.reference.dir=...
```

## The original's bugs

They stay, each marked `ORIGINAL BUG` in the code, since the game is what it is with them. Some are ended safely, because
the original hangs or crashes there:

- a star heavier than the last class of its table (Beta Lyrae) takes that last class;
- a star whose bodies would start at distance 0 (Edexphi) gets no more of them;
- a surface with every corner behind the eye is not drawn (`Surfaces.kt`);
- an outline that crosses a row of the screen more than ten times loses the crossings after that (`Outline.kt`);
- a model with a step, a point or a model in it that does not exist ends there (`Models.kt`);
- a ray does not see a thing whose model has no sizes in its head (`Ray.kt`).

One is mended, since it hides what the makers drew: the stone with the commander's name that comes at the end of a game was
never seen by anybody (`Gravestone.kt`).

## Credits

- **[Spice86](https://github.com/OpenRakis/Spice86)** — a PC emulator built for reverse engineering, which ran the DOS
  game while it was taken apart and recorded what this one is checked against.

And, of course, **David Braben** and everyone who made the game.

## Legal

This is a fan project for educational purposes. The game's own data is not in this repository, not even in the tests —
you need your own copy of the game to run it; see [Getting the game data](#getting-the-game-data).

*Frontier: Elite II* belongs to its owners; this project is not affiliated with or endorsed by any of them.

## License

MIT, covering the code in this repository. See [LICENSE](LICENSE).
