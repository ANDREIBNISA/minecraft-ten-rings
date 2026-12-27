# MinecraftTenRingsPlugin

A Paper plugin that adds one weapon, the Ten Rings (inspired by *Shang-Chi and the Legend of the Ten Rings*), worn on both arms. It's a fan project for the owner's private server with friends. The owner isn't a programmer: explain changes in plain game terms.

## Where it stands

- **1.1.0** has every move from the prototype, plus the `/tenrings` command.
- **Nobody has played 1.1.0 in the real game yet.** The rules were checked in a pretend world (`./gradlew sim`) and the jar loads on a real 26.3 server in setup mode, nothing more. The owner tests it on their server; ask what they found before building further.
- Still to be judged in-game:
  - Do the dash, wall push and wall hops feel right with real lag?
  - Do both styles' effects look good, and does the arm look right during Defend (it stays raised as for a throw)?
  - Does sprint + right click cause a Barrage when a throw was meant?
  - Does Burst leave players alone who are protected by a land claim? `Combat` itself never runs in the pretend world.
- An idea the owner hasn't answered: an advantage for five rings (faster swings or shorter cooldowns). Now they're only weaker.

## How to work on it

1. **Every change goes in the prototype first**, `prototype/ten-rings-demo.html`. The plugin follows only once the owner likes it there. This is their rule. It's one file, open it in a browser (it loads Three.js from a CDN, so it needs internet).
2. Prototype units: 16 pixels are 1 block, 2 damage is 1 heart, speeds are per second (the plugin's are per tick, 20 a second).
3. Raise the version in `build.gradle.kts`: main.notable.fix. Fixes raise the last number, new features the middle one, and the main one is the owner's decision.
4. The owner puts the jar on the server themselves.

## Build and check

- Needs JDK 25. Built for Paper **26.3 only**, on purpose, with paperweight-userdev. The first build downloads and prepares the server, which takes a few minutes.
- `./gradlew build` (Windows: `gradlew.bat`) writes `build/libs/MinecraftTenRingsPlugin-<version>.jar`. Delete the older jar there first. A deprecation warning about `EntityDamageByEntityEvent` in `Combat` is expected.
- `./gradlew sim` runs the real classes in a pretend world (`src/sim`) and prints `ok` or `FAIL` for each rule: damage, bounces, cooldowns, Defend, clash, dash and wall hop distances, commands, updating an old `config.yml`, and two players pressing random buttons. Run it after changing `Flight`, `Moves`, `Dash` or `Rings`. `src/sim` has its own `Combat` that only writes down hits, so give it the same methods when `Combat` changes.
- To see that the jar loads without playing: start a Paper 26.3 server with `--initSettings --nogui` and the jar in `plugins`. It stops before the EULA and before `onEnable`.
- `node textures/make-textures.js` writes the whole texture pack in `src/main/resources/pack`; never edit the pack by hand. `node textures/make-preview.js <out.html>` draws the models as the game would.

## The rules of the weapon

The same in the prototype and the plugin. All numbers are in `config.yml`.

| Do this | Move |
|---|---|
| Left click | Swing: 3 hearts, 3 blocks |
| Right click | Throw a ring: 3 hearts, 10 blocks, up to 3 out |
| Hold right click 1 s | Charged throw: five rings, 5 hearts, 12 blocks |
| Shift + left click | Burst: only knocks back, 3 s cooldown |
| Hold Shift + right click | Defend, for as long as it's held |
| Sprint + right click | Barrage: every ring, 5 hearts in total, 20 s cooldown |
| Space in the air | Dash, wall push or wall hop |
| F | Five rings or ten |

- **It's one item**, never two, and nothing happens until the player clicks or presses something.
- **Bouncing**: every thrown ring bounces off what it hits as its own body, tumbles, falls, and comes home. Off an enemy the direction is random, never back through them. A bounced ring that hits **another** enemy deals less: 1 heart (single throw), 0.5 (each ring of a charged throw), 0.25 (each Barrage ring). A miss drops and lies flat on the floor. Holding right click for the next throw calls the rings back early.
- **No gaps on the arm**: rings that come back early fill the empty spots.
- **Clash**: two ring users who swing at each other, or whose throws meet, make a loud clang and **neither is hurt**. No minigame. A swing also knocks away a rival's thrown ring, but not arrows.
- **Defend** blocks melee and projectiles from the front, about 78 degrees to each side. Energy 100: a Ten Rings hit costs 25, anything else 10. Letting go or breaking starts a 4 s cooldown, then it's full again.
- **Dash**: the way you walk, diagonally up (about 8 blocks far, 3 high), or straight up when standing. Once per jump, 1 s cooldown.
- **Wall push**: the first Space off the ground with a wall behind or beside you. A flat straight line, 25% stronger than the dash, once per landing. It isn't one of the hops.
- **Wall hop**: every other Space at a wall: **up** and off it, about 2 blocks each, 5 before landing, no cooldown. Walking into the wall keeps you at it, so one wall can be climbed. A press up to 0.2 s early counts, and you slide slowly while hops are left. The first version was a flat sideways jump, and the owner said that isn't wall hopping.
- **Five rings**: a bare off hand arm, Barrage with 2.5 hearts, Defend with 50 energy and only about 41 degrees to each side, a weaker dash.
- **Styles are only looks**: *Shang-Chi* has gold rings with smooth, flowing energy. *Wenwu* has blue rings with lightning, and a charged throw that spins like a buzz saw. Rings have the color of whoever wears them, both arms the same.

`/tenrings count <5 | 10>`, `/tenrings color <name | default | #RRGGBB>` and `/tenrings style <Shang-Chi | Wenwu>` are for everyone and saved on the player; without a value they say how it is now. `/tenrings give [player]` and `/tenrings reload` need `minecrafttenringsplugin.give` (ops).

Only in the prototype, for trying things out: R (a rival), H (wall hop course), T (style), V (view), G (colors).

## How the code works

- `RingItem`: a Heart of the Sea marked with the PDC key `item`. Custom model data picks the look: a string (`ten_rings`, `other_arm`, `ring`), a float (rings on the arm now) and two colors (both the player's one). It's a consumable that takes a day to eat, with the `TRIDENT` animation: that alone raises the arm for other players.
- `Arms`: one player's state. Rings have no number, only an arm (0 other, 1 main) and how many are away, so there's never a gap.
- `Rings`: turns clicks and keys into moves, and runs the tick loop, swings and the clash. Left clicks come from `PlayerAnimationEvent`, hit or miss, and Minecraft's own hit is cancelled. `choose` decides what a right click means on the first tick it's held. `PlayerStopUsingItemEvent` throws; switching items doesn't. A swing at another ring user hurts 4 ticks later, unless they swing back in that time: that's the clash.
- `Flight`: rings away from the arm. A `Volley` flies out, then each `Ring` is loose: it bounces, lies there and comes home.
- `Moves`: Burst, Defend with its boss bar, Barrage, and the look of pushing off.
- `Dash`: Space in the air, from `PlayerInputEvent`. "No falling for a moment" is a transient gravity modifier (`weigh`), which must always be taken off again. Off in creative, where Space twice is flying.
- `Worn`: count, style and color of a player.
- `OtherArm`: while the item is held, an empty off hand shows the other arm's rings. That item is locked, and swept away every tick.
- `Combat`: who can be hit, and damage that ignores the hit cooldown. Knockback comes only after a hit that went through, so claimed land protects. Burst has no damage, so `shove` asks other plugins with a damage event of 0 first.
- `Fx`: ring displays (item displays, never saved), trails in both styles, sounds.
- `Settings` + `config.yml`: every number, in hearts, blocks, seconds and percent. A new number goes into both. An older file on the server gets the missing ones added and keeps its own.
- `PackServer`, `TexturePack`, `KeepPacks`: send the texture pack to players from the server itself, next to the packs of other plugins. If players don't get it, set `public-address` in `config.yml`.
- `OldJarGuard`: warns when an older jar is still in the plugins folder.
- `hand_animation_on_swap: false` in the pack keeps the hand from dipping when the ring count changes. The `wind_*` models are the raised arm in your own view.
