# Frontier: Elite II - Compose Multiplatform Remake

This project brings *Frontier: Elite II* (David Braben, GameTek, 1993) to modern platforms. The rules are written anew in
Kotlin from a complete description of the DOS version, and checked against what the original does, number by number.

You can start from each of the three places, leave the port, fly by hand or by autopilot, land and dock,
look at all the maps and jump to other stars; crash, and you see the stone the makers drew. You can trade, buy fittings,
repairs and other ships, read the bulletin board, talk by radio, pay the police, and save: games go to the DOS version and
back. Pirates attack, you shoot back with guns and missiles, and the police come after who breaks the law. You can carry
passengers and parcels, hire a crew, work for the forces of both great powers and dig with machines. It sounds as it did on an AdLib card or on the
speaker of a PC, with all its music, and is played with keys, a mouse or fingers. The picture is the original's, point for point, or a sharp one for the window you have. Behind the game is a library with its 225 pictures, its texts in its
own font, every star system of its galaxy with all bodies, and your saved games.

## Getting the game data

The game itself is not in this repository. You need the files of your own copy of the DOS version of 1993
(`frontier.exe`, `el2g.grf` and the `el2*.ovl` files), as they are on disk or in a zip.

- **Desktop and development builds:** put them into `game-data/`, in capitals or not, single or as one zip.
  Git ignores that folder.
- **The built web page and the Android app:** press "Choose the files or a zip". They stay on your device: nothing is uploaded.
  Two builds carry your `game-data/` with them instead: the Android debug build, and a page you put online yourself with
  `npx wrangler deploy` (see [Quick Start](#quick-start)).

Other releases (Amiga, CD32, translations) are refused, not guessed at.

## Quick Start

```bash
# Desktop
./gradlew :desktopApp:run
./gradlew :desktopApp:run --args="--data-dir /another/folder --save-dir /a/folder/for/saves"

# In the browser, at http://localhost:8080/
./gradlew :webApp:wasmJsBrowserDevelopmentRun

# The web page for others, without any file of the game: webApp/build/dist/wasmJs/productionExecutable
./gradlew :webApp:wasmJsBrowserDistribution

# Android, see below. The debug build carries your game-data/ in it: never give it to others
./gradlew :androidApp:assembleDebug
```

`npx wrangler deploy` puts the page on Cloudflare **with your `game-data/` beside it**, behind a password (`wrangler.toml`, `webApp/site/`). That is for yourself:
without the secret `SITE_PASSWORD` nobody gets in, and it must stay so, for the game is not ours to give away.

On the page *Systems*, type a star's name (`Sol`, `Barnards Star`), a place (`0,0` is Sol's) or a place with a star's
number (`0,0,3`).

### Keys

What the buttons of the panel do can be clicked as well.

| Where | Key | |
|---|---|---|
| Opening | `1` `2` `3`, or a click on the box | Ross 154, Mars, Lave |
| | `4` `5`, or a click on the box | the game saved last, the list of all |
| | any other key or a click elsewhere | the choice of a start; once more: start 1 |
| Everywhere | `Tab`, or *Library* | the library, and back; the game stands still meanwhile. *New game* is there too |
| | `V`, or *Picture* | the original's picture or the sharp one |
| In the game | `F1` | the view; again: behind, from a turret, from outside |
| | `F2` | the map of the stars; again: the orbits |
| | `F3` | about you, the crew, the hold, the ship; again: the next page |
| | `F4` | in a port the desk: start, shipyard, bulletin board, stock market; elsewhere the radio: leave to dock, prices, other ships |
| | `1` to `4`, or a click | a row of the desk; of the radio by the keys alone, or with a finger. `5` shows its next four |
| Desk | up and down, left | the rows of a long list, back to the page before |
| | a click on the second word of a row | *Sell* instead of *Buy*, *Remove* instead of *Fit*, *View* instead of *Buy* |
| A policeman at the desk | a letter | the answer from the manual; under the picture are all letters, and the right one is marked |
| Pages about you | a click on a good | throws a tonne of it out, in free flight |
| | `F` | a tonne of fuel from the hold into the tank |
| Saved games | `Enter` or *OK* | saves; a click on the name lets you write another one |
| | `F5` or `5` | the middle of the panel: scanner or weapons |
| | `Esc` | stops the time; again: the preferences, and in them `F7` loads, `F8` saves, `F9` deletes, `F10` ends the game |
| | `Shift` with `F1` to `F5`, or `[` slower and `]` faster | the five paces of time |
| Flight | `F7` | engines: on by hand, off, autopilot when there is a target |
| | `F8` | the jump to the star chosen on the map |
| | `F9`, `F10` | the wheels, the names of what is in sight |
| | `A` `Z` and `,` `.` | the nose down and up, and to the left and right |
| | right button held | turns the ship with the mouse |
| | `Enter`, right `Shift` | faster, slower |
| | a click into the view | the target |
| | `Space` held, or both mouse buttons | the gun of this view; from outside the one ahead |
| | a click on a missile in the weapons, then `M` | launches it at the target; the weapons are the other face of `F5` |
| | `E` | E.C.M.: stops homing missiles and mines, the naval one smart missiles too |
| | `B` | the energy bomb, once: hits every ship within some 1,000 km |
| | `D` | takes a photograph, when a camera is fitted; on the ground: sets a mining machine down, empties the one beside you, takes the empty one in |
| | `X` | the escape capsule: you leave the ship, with nothing but your money |
| | arrows, `-` and `+` | from outside: around the ship, nearer and farther |
| Maps | arrows, `-` and `+` | move or turn them, nearer and farther |
| | `F6` to `F10` | as the buttons show |
| Pointer | `Alt` with the arrows, `Insert`, `Home` | without a mouse: moves it, its left and its right button |

`Alt` with `F8` forces a jump, as in the original: at your own risk. A browser and macOS keep some keys for themselves, so
`5`, `[` and `]` are second keys that the original does not have; on a Mac the function keys may want `fn`.

Only the ship of start 1 has an autopilot; at the other two `F7` turns the engines on and off.

The keys `1` to `4` always mean the first word of a row. In the original they may mean the second, by where the pointer went last.

*How to play* at the opening, or the first page of the library, is the short way in; it says this:

**Your first flight.**

1. At the opening press `1`. You stand in a port on Merlin. `F1` goes round the views: ahead, behind, from the turret, from outside.
2. `F4` is the desk of the port. `1` asks for leave to start, and the view comes back.
3. `F7` starts the engines, and the ship rises by itself. When *Alt.* says 300 m, press `F9` to take the wheels in.
4. Hold `Z` for a second, until you see nothing but sky.
5. Hold `Enter` for three seconds. *Set* is the speed that you ask for: some 50,000 km/h.
6. `]` makes the time faster. When *Actual* is above 25,000 km/h, you are high enough: `[` makes it slower again.
7. `F1` shows what is behind you, and in the middle, far below, is the port. Click it: a green frame closes around it.
8. Press `F7` until the panel says *Autopilot*. It flies back and lands without you. `]` makes the way shorter: again, whenever the time has
   become slow.
9. Save in the port: `Esc` twice, `F8`, and a click on *OK*. `F1` leads back to the view.

End the game with `F10` in the preferences, and at the opening `4` goes on where you were; when the program was closed in between, `5` shows the list.
Lower than step 6 the autopilot flies into the ground, as the original's does. When the ship goes round and round a port, slow down with `[`.

**Your first jump.**

1. `F4`, then `4`: the stock market. Click *Buy* beside *Animal Meat*: a tonne for some 95 credits, nearly all that you have.
2. `F1` until the panel says *Front View*. Then start and climb as before, until *Actual* is above 25,000 km/h.
3. `F2` is the map of the stars. Hold right and up until the panel names *Barnards Star*, 5.42 light years away.
4. `F1`, then `F8`: the jump. It takes five days, and the tonne of hydrogen that was in your hold.
5. `F2` twice: what goes round the new star. Hold the mouse on the yellow lens at 7 until the planet *Cooke* stands clear of the star, and
   click it. Then click the lens twice, quickly: *Cooke* from near, with a port on it.
6. `F10`, and a click on the port: *Griffiths Base* or *Miller Depot*. If none is to be seen, the arrows turn the planet.
7. `F1`, and `F7` until the panel says *Autopilot*. Then `]` until the time is as fast as it goes: again, whenever it has become slow.
8. In the port `F4` and `4` again, and *Sell* beside *Animal Meat*: some 170 credits.
9. Before you buy anything else, buy a tonne of *Hydrogen Fuel* for the next jump: the arrow below the list brings up one more row each
   time. Then save.

**A first fight.** The three starts are not alike. About Mars there are no pirates. About Ross 154 there may be a few, about Lave
many: start there with 3 and four homing missiles, or stay away. `F4`, launch, and make the time pass with `]`; an attack ends the fast time.
Click him, turn until he is in the middle of the view, and hold `Space`. A gun gets hot, and then it waits. For a missile: `F5`, a click
on it, `M`. None of the three ships has an E.C.M., a bomb or a capsule: buy one first, or the end of the ship is the end of the game.
With a capsule on board you are in it when the ship is lost; the next port gives you a small ship with nothing in it.

**The police.** Your first shot or missile near a station or a ship of the police is an offence, whoever began, and so are piracy, a launch without
clearance, rubbish thrown out and illegal goods. Each is a fine, some bring the police out of the station, as many as it has, and
paying does not call them off: jump or leave them behind. Pay at the desk or by radio before you ask to launch or stay over midnight, or it is
prison. Where nobody sees it nothing is noted.

**A living.** The bulletin board (`F4`, `3`) is where one starts. Click an advertisement and you see who wrote it; the rows are what you can say,
the first one agrees, and *Hang up* ends it. All that you agreed to is on the pages of `F3`: who flies with you, the crew, contracts, machines.

- *Parcels and passengers.* A passenger needs a cabin, a group as many as there are of them: fit them at the shipyard first. Go to the star
  they named, land in any port there, and in a moment each says thank you and pays. High pay means that somebody may follow you. Who asks
  for more or for money before the flight needs a good name.
- *Room for passengers.* A cabin takes 5 tonnes and costs 1,350 to 1,800 credits, and nobody starts with one. The ship of start 1 has 3 tonnes
  free: begin with parcels. That of start 2 has no hyperdrive and reaches no other star. For passengers at once choose start 3: `F4`, `2`, `3`, buy the
  *Viper Defence Craft* (they pay you 30,800), fit two cabins under `F4`, `2`, `1`, and buy 4 tonnes of hydrogen on the stock market, since a
  ship just bought has one tonne in it. It has no guns: those cost extra.
- *Being late* costs your good name, once when the day has passed and again when the passenger leaves; with a bad name fewer people talk to
  you. Each one who arrives makes it better.
- *The crew.* A larger ship does not start without one. Some ask for work on the board; wages are due once a week, and what you can not pay you owe.
  On their page a click lets one go, in a port.
- *Somebody is to die.* You are told the port, the ship, its registration and the day. Be there when it starts, `F10` shows the names, and come back
  to where you agreed. He who is shot too early brings nothing.
- *The forces* of the Federation and of the Empire have headquarters on the board of their systems. They begin with parcels; with the points for
  those come killings, then bases to photograph (they lend the camera; `D` close by, and the closer the better), and at last bases to
  bomb (they hang the bomb under your ship: the target, `F5`, a click on it, `M`). Go back to where you agreed: there are the money, the points, now
  and then a rank or a medal, all seen on the page about you. Who helps one side is not liked by the other.
- *Mining.* An MB4 from the shipyard weighs 30 tonnes. Land away from ports, `D` sets it down, and it says what is in the ground. It digs a tonne a week
  and holds ten. Come back, land beside it (a click on its row makes it the target), `D` empties it into the hold, and once more takes it in.

### Playing by touch

On a phone, a tablet or a touch screen. The game is played lying down. The first touch brings buttons beside the picture; a key or the mouse
sends them away. All that the panel, the desk and the pages offer is chosen with a finger.

| Where | What a finger does | |
|---|---|---|
| Opening | a tap on a line | that start; anywhere else: the choice of a start |
| View | a drag | turns the ship, wherever it begins |
| | a tap | the target: what is nearest to it |
| Maps | a drag | turns the stars and the orbits; the map of the galaxy lies flat |
| | the arrows beside it | move the map: of the stars the one in the middle is chosen |
| | a tap | in the orbits and in a system: the body there. On the map of the galaxy: back to the stars |
| Panel, desk, pages | a tap on a button, or on the words beside it | presses it when the finger is lifted. While it is down a glass above it shows what it will be: slide to another, or off all of them for none |
| | resting on it, 0.6 seconds | presses it at once and goes on, so *Buy* buys tonne after tonne. Not the bomb and not the capsule |
| Radio | a tap on a row | chooses it |
| Buttons | `Esc` | stops the time; again: the preferences, with loading and saving at the right below |
| | `«` `»` | slower and faster time |
| | `View` | the next view, or back from a page |
| | `Faster` `Slower`, `Fire` | while they are held; another finger may steer |
| | arrows, `−` `+` | from outside and on the maps |
| Names, answers | letters below the picture | instead of a keyboard; so are *Yes*, *No* and the letters for the policeman |

Android's *Back* is `Esc`; in the library it goes back to the game, and while a name is written it ends it.

The first flight with fingers:

1. At the opening tap anywhere for the choice, then the first of the three starts. You stand in a port on Merlin. `View` goes round the
   views: ahead, behind, from the turret, from outside.
2. The telephone at the left below is the desk of the port. Tap *Launch Request*, and the view comes back.
3. The icon above 7 starts the engines, and the ship rises by itself. When *Alt.* says 300 m, tap the icon above 9: the wheels go in.
4. Put a finger on the view and drag it slowly down, a third of the picture, until you see nothing but sky.
5. Hold `Faster` for three seconds. *Set* is the speed that you ask for: some 50,000 km/h.
6. `»` makes the time faster. When *Actual* is above 25,000 km/h, you are high enough: `«` makes it slower again.
7. `View` shows what is behind you, and in the middle, far below, is the port. Tap it: a green frame closes around it.
8. Tap the icon above 7 until the panel says *Autopilot*. It flies back and lands without you. `»` makes the way shorter: again, whenever
   the time has become slow.
9. Save in the port: `Esc` twice, the icon above 8, and *OK*. `View` leads back to the view.

The first jump:

1. The telephone, then *Stockmarket*. Tap *Buy* beside *Animal Meat*: a tonne for some 95 credits, nearly all that you have.
2. `View` until the panel says *Front View*. Then start and climb as before, until *Actual* is above 25,000 km/h.
3. The second icon at the left below is the map of the stars. Hold `▶` and `▲` until the panel names *Barnards Star*, 5.42 light years away.
4. `View`, then the icon above 8: the jump. It takes five days, and the tonne of hydrogen that was in your hold.
5. The second icon twice: what goes round the new star. Hold `+` until the planet *Cooke* stands clear of the star, and tap it. Then tap the
   yellow lens at 7 twice, quickly: *Cooke* from near, with a port on it.
6. The icon above 10, and a tap on the port: *Griffiths Base* or *Miller Depot*. If none is to be seen, a drag turns the planet.
7. `View`, and the icon above 7 until the panel says *Autopilot*. Then `»` until the time is as fast as it goes: again, whenever it has
   become slow.
8. In the port the telephone and *Stockmarket* again, and *Sell* beside *Animal Meat*: some 170 credits.
9. Before you buy anything else, buy a tonne of *Hydrogen Fuel* for the next jump: the arrow below the list brings up one more row each
   time. Then save.

### On an Android phone

Android 7 or later.

```bash
./gradlew :androidApp:assembleDebug
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

That build has your `game-data/` in it: it is for your own phone only. One for others is `:androidApp:assembleRelease`; it has to be signed, holds
nothing of the game and asks for the files: put them on the phone as one zip.

**When you leave the app** the time stands still, and the game is kept: when Android has ended the app meanwhile, the next start goes on where you
were, with the time stopped (`»` goes on). In a jump, a start or a landing it is where you were just before. That is no saved game: save
what you care for. A game that is over is not kept.

### The picture

*Picture* above the game, or `V`, goes round *Original* and *Sharp*, and the app remembers it. Both show the same game at the same moment; no rule knows which one
you look at.

- **Original:** 320 by 200 points, as the DOS game paints them.
- **Sharp:** all that is made of models is drawn once more as fine as your window: ships, ports, cities, planets with their coasts, night and air, rings, the
  maps of the stars and the orbits, the ship on the pages about it, the opening. The coasts bend where the original's bend, with new bends of the same kind between.
- **What stays in points,** with either: the panel, all letters, the pictures of people and goods, the pages, the frames and lines that are laid over a view. The small
  pictures on ships and houses, and those of the milky way, have no more in them than they had; they only lie straight now, in true perspective.
- **Colours are the original's:** 256 at once, no smoothing at the edges, no new light.
- What is wrong in the original's models and in its order from far to near is wrong here too.
- On Android the sharp picture needs Android 10. Before that there is no button.

### Sound

The app runs the game's own sound programs and plays them on an AdLib card or a PC speaker written in Kotlin. The button `Sound:` above the
game goes round *AdLib*, *Speaker* and *Off*, and the app remembers it. The speaker has effects only, as in the original: no music, no engine.
The Roland of the original is not offered: it was a device of its own, with sounds that are not in the game.

What is heard is chosen in the preferences (`Esc` twice): effects, the beeps of the keys, music at all, after a jump, for docking and in fights,
which of the tunes, and *always*, which plays one after the other.

- **A browser is silent until the first click or key** in the page: that is its rule, not ours.
- The library, a hidden page and an app in the background are silent, and the game stands still.
- A computer without a sound device plays the game all the same, silent.

### Saved games

They are files of the original's own format, `NAME._01` and so on, 3 to 21 KB in our tests.

- **Desktop:** in the folder `saves/` of the folder you start from, or where `--save-dir` says. Copy files in and out as you like.
- **Browser and Android:** inside the browser or the app. *Library*, *Saved games* takes them out as files and brings others in.
  In a private window, or when the browser clears its data, they are gone: take out what you care for.

**From the DOS game:** its saves lie in its folder `COMMANDR`. Put them into `saves/`, or bring them in on *Saved games*; then `5` at the
opening. **To the DOS game:** the other way; its names have at most eight letters, figures and `_`.

A save that is damaged or was changed so that the original would crash is refused, and the game that runs goes on. When
something cannot be kept, a full disk for example, the page says so, and the save can be loaded until the program ends.

A game can be saved in the middle of a fight, and while those who arrived are still being paid for.

### Modules

- `sharedLogic` — files, numbers, texts, galaxy, drawing, rules. No Compose. Its packages build on each other in one direction:
  `data`, `numbers`, `audio`, `texts`, `galaxy`, `draw`, `rules`, `screens`, `game`. In `draw`: `paint` fills shapes, `model` turns a 3D
  model into shapes, `sharp` makes triangles for a fine window out of what those shapes were made from, `view` puts the things of a scene before the camera. In `rules`: `flight` moves things, `ships` lets others
  think, `trade` keeps the markets, `own` is the player's ship, `travel` jumps and fills a system, `careers` keeps what was agreed: clients, contracts, crew, machines and ranks, `desk` talks at the desk, by radio and
  about you, `files` keeps the preferences and saved games. `game` puts them into passes.
  `audio` has the two sound programs, the chip of the AdLib card and the speaker, and makes samples of what they write; the rules only ask for a sound by its number
- `sharedUI` — the Compose screens
- `desktopApp`, `webApp`, `androidApp` — start-up, and finding and keeping the player's files
- `measure` — how long pictures and their sound take on the desktop, in a browser and on a phone; part of no other module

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
- a ray does not see a thing whose model has no sizes in its head (`Ray.kt`);
- a system without a station in space gets no ships beside one, where the original looks for a station for ever (`Traffic.kt`);
- a nuclear missile that hits the base of a contract when there is no room for its cloud is only gone, where the original goes on with a
  thing that does not exist (`Missiles.kt`);
- a passer-by that is destroyed is just gone, where the original leaves four bytes on the stack and goes astray (`Endings.kt`);
- the map of the orbits has an ordinary least distance about a place where nothing ever was, where the original takes the size
  of a model that does not exist (`OrbitMap.kt`);
- a ship too heavy for the sum of its fuel can not jump, where the original divides by nought (`Reach.kt`);
- a victim that is to fly a ship that is none does not come (`Missions.kt`);
- a part without a name is left out of the page about the ship, as is a contract about a ship that is none, where the original prints
  what lies in its memory (`StatusPages.kt`); of a repair without a name only the price is seen (`DeskPages.kt`);
- a row of the desk that is not there is not chosen (`Desk.kt`);
- a text that does not exist is left out (`Writer.kt`), and a letter without a picture is a blank (`Font.kt`);
- a ship for sale that is none is not offered (`Yard.kt`), and a station that is not in the system's list has nothing (`Words.kt`);
- who changes the ship leaves the mining machines on board behind, also when one of them is not in the list (`Machines.kt`);
- a saved game that would lead the original astray is refused (`Health.kt`), and one is read whole before the running game ends (`Filing.kt`).

One is mended, since it hides what the makers drew: the stone with the commander's name that comes at the end of a game was
never seen by anybody (`Gravestone.kt`).

## Credits

- **[Spice86](https://github.com/OpenRakis/Spice86)** — a PC emulator built for reverse engineering, which ran the DOS
  game while it was taken apart and recorded what this one is checked against.
- **[Nuked OPL3](https://github.com/nukeykt/Nuked-OPL3)** — the emulator of the sound chip that ours is measured with. Ours is written
  anew and simpler; nothing of Nuked OPL3 is in this repository.

And, of course, **David Braben** and everyone who made the game.

## Legal

This is a fan project for educational purposes. The game's own data is not in this repository, not even in the tests —
you need your own copy of the game to run it; see [Getting the game data](#getting-the-game-data).

*Frontier: Elite II* belongs to its owners; this project is not affiliated with or endorsed by any of them.

## License

MIT, covering the code in this repository. See [LICENSE](LICENSE).
