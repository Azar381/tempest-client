# TEMPEST CLIENT (Fabric, Minecraft 1.21.11)

A client mod with an optional server half: the same JAR on a Fabric server provides the training opponent there.
**Fabric API is the only mod dependency.** Java 21. Recording also needs [FFmpeg](https://ffmpeg.org) on your computer.

TEMPEST CLIENT bundles an animated **Wing System**, a cinematic **camera**, **HUD boxes**, particle effects (hit, kill,
jump circle, drift), **zoom**, a custom **crosshair**, client-side **weather/time** overrides, a texture **Style Library**
(26 built-in packs), **training** against a practice bot and **video recording**, all behind one menu.

> Status: **beta, not tested in game.** Follow [Manual test checklist](#manual-test-checklist) before relying on a
> feature, and see [Known limitations](#known-limitations).

## Keys

| Default | Action | Rebind |
|---|---|---|
| F10 (tap) | Open the menu (it opens when you release the key) | Menu > Keybinds, or Options > Controls |
| F10 + 1 | Open the quick panel. Hotbar slot 1 is not selected | follows the F10 binding; the 1 is fixed |
| Right Ctrl | Open the menu (second key) | same |
| R | Summon / dismiss wings (with the reveal) | same |
| V | Next wing style | same |
| G | Replay the reveal | same |
| B | Wing takeoff animation (wings must be out) | same |
| F6 | Camera: toggle orbit | same |
| F7 | Camera: play the cinematic sequence | same |
| F8 | Camera: toggle low-angle shot | same |
| Z | Zoom (hold or toggle, set on the Player page) | same |
| F9 | Recording: start / stop | same |
| F4 | Recording: add a marker | same |

Keys you already rebound keep their binding (Minecraft stores it in `options.txt`). F10 and Right Ctrl also close the
menu and the quick panel.

## Quick panel
A second, one-screen interface: every module as a switch (hover for its description) and buttons for the full menu,
HUD editor, summon bot, remove bots and stop camera.

## Menu pages
Home - Wings - Effects - Camera - Combat - Training - Record - Movement - Visuals - Player - World - HUD - Style Library - Keybinds -
Interface. Type in the search box to find any setting.
- **Home**: your name, current world, players online (from the tab list), time the client has been open (this session,
  today, total), launch count, saved profile slots, modules on, then every module as a switch grouped by category.
  There is no friends list: the game has no friends API, so none is shown. Usage times live in
  `config/tempestclient-stats.properties` and are not touched by "Reset all settings".
- **Interface**: theme, accent, opacity, corner radius, window style (Modern, Glass, Flat), menu size (Compact, Normal,
  Large), background (Game, Sunset, Starry Night, Aurora, Galaxy Nebula, Blue Sky) with a darkening slider, three profiles.
  The backgrounds are drawn by code, not images. Game keeps the world visible.

## Wing System
- **Wings only show while you wear an elytra** (or another item with the glider component). Summoning them without
  one tells you to put one on. If you wear one, the inventory's player preview shows them too.
- Takeoff also plays by itself when you start gliding (Effects page > Takeoff when gliding).
- **Water**: wing surfaces now write depth, so water behind them is no longer painted over them, and water in front
  of them (you are submerged) still covers them. The soft glow and reveal aura are light-only and can still be tinted
  by water; set Glow to 0 to remove the halo. Semi-transparent parts of membrane wings hide water behind them.
- 14 styles: Void, Storm, Nature, Frost, Flame, Angel, Phoenix, Crystal, Galaxy (feathered), Devil, Dragon, Ender Dragon,
  Wither (membrane), Fairy (insect). Wing size 0.5x-3x, flap speed 0.25x-3x.
- Animations: reveal burst, idle breathing, folding when sneaking, running sweep, flapping in the air, gliding beat,
  and the **takeoff** (spread, hard flaps, settle, 1.3 s) on its own key.
- The vanilla elytra layer is skipped only while the wings are shown on the local player. Item icons (inventory
  slots, hotbar, chests) and dropped items are never touched.

## Effects (client-side particles)
- **Hit effect**: particles on the target when you swing at a mob or player. It fires on the swing, not on confirmed damage.
- **Kill effect**: particles when that target dies within 2 s of your last swing.
- **Jump circle**: a ring of dust that spreads out when you leave the ground upward.
- **Drift**: dust floating around you.
- Styles: Dust (takes the chosen color), Crit, Magic hit, Flame, Soul fire, End rod. These are vanilla particles only, not
  3D shapes, and only you see them.

## Player
- **Zoom**: key Z, hold or toggle, strength 1.5x-10x, optional smoothing. It narrows the field of view only; mouse
  sensitivity is not lowered while zoomed.
- **Custom crosshair**: cross, dot, circle or cross + dot; color, size, gap, thickness, outline. It replaces the vanilla
  crosshair in first person and draws its own small attack-cooldown bar. In other perspectives and in spectator mode
  the vanilla behaviour is kept.

## World (what you see, never sent to a server)
- **Hide rain and snow**: the client reports no rain or thunder.
- **Time of day**: Normal, Always day, Always night, Sunset. Set back to Normal and the server's next time update
  restores the real time.

## Camera
Only the render camera is moved; your yaw, pitch and mouse input are never changed. The perspective you had is
restored when a shot ends.
- **Orbit**: distance 2-12, height -4 to 8, speed -120 to 120 deg/s (negative reverses), easing, fade in/out.
- **Low angle**: eases the camera under the player, looking up.
- **Sequence presets**: Cinematic, Slow circle, Low sweep, Top-down reveal (Camera page).
- Switching from one shot to another glides over 0.8 s. Pressing F5 during a shot ends it and keeps your choice.
- **Cinematic sequence**: keyframes `time,angle,distance,height;...` stored in `config/tempestclient.properties`
  (`camSequence`). Default: slow orbit, orbit while rising, drop beneath the player, hold the low shot, fade back.
  Invalid text falls back to the default. Max 64 keys, distance 1-16, height -6 to 12.
- Ends on: pressing the key again, opening the pause menu, death, leaving the world, or the end of the sequence.
  All of them fade back to the normal camera (about 0.4 s for an interrupt).

## HUD
Eight boxes: FPS, Coordinates, Speed, Ping, CPS (left | right), Game time, WASD keys, Mouse buttons. HUD page >
Edit layout (or the quick panel): drag to move, right-click to show or hide, scroll to resize all (50-200 %), hover
for the element name. Positions are saved and kept on screen if the window gets smaller. Ping is 0 in singleplayer
because there is no network latency to report.

## Style Library
26 built-in resource packs, one chosen per category (melee, food, crystal, anchor, totem, fire, enchantment glint),
also listed in Options > Resource Packs. Right-click a wing style card to favourite it (favourites are listed first);
hover one to preview it on your player.

## Visual effects
Each is off by default, has its own switch and does no work while off.
- **Motion blur** follows camera rotation only. It keeps no previous frames, so it cannot ghost or flip. Walking or
  moving things do not blur.
- **Bloom**, **sun rays** (overworld, clear weather, sky above you) and **fullbright**. Fullbright never changes your
  saved brightness setting.
- **Enhanced rain** splashes, **ground mist** and **blade trail** are particles.
- TEMPEST's own particles are created directly, so Sodium Extra's per-particle switches (and the vanilla Particles
  setting) do not hide them. This was built from Sodium Extra's source and **not** run together with it.

## Training (Training page)
The opponent is a server entity. In singleplayer the built-in server runs it. On a dedicated server, put the same JAR
and Fabric API in the server's `mods/` folder; the page shows **Server module: Ready** when it can be used, and
**Not on this server** otherwise. A client alone cannot create an opponent on a server without it.

- Permissions: in singleplayer or LAN only the host, and only while alone. On a dedicated server only operators, one
  session at a time. Other players cannot damage the bot,
  and its crystal explosions hurt only the person training.
- **Personality**: Custom tier, Beginner (HT5), Intermediate (LT3), Advanced (HT2) or Adaptive. Adaptive moves up or
  down one tier after each round, two when the winner kept more than 60 % health, and remembers where you are.
- The page shows this session's rounds and your all-time wins and losses.

## Recording (Record page)
Records the screen to MP4 (H.264, **no sound**) through FFmpeg. Install it so `ffmpeg` is on your PATH, or copy the
`ffmpeg` program into the Minecraft folder. Files go to `tempest-recordings/` in that folder.

- F9 starts and stops, F4 adds a marker. Frame rate 20, 30 or 60; size: window, 720p or 480p. Resizing the window ends
  the recording.
- The timeline shows markers; left and right click set the clip start and end, and **Export clip** writes a trimmed copy.
- **Play** opens the file in your system's video player. There is no player inside the game.
- The REC badge is part of the picture; switch it off for clean footage. Nothing runs while you are not recording.

### Armor (not bundled)
No armor textures ship with the mod. Armor looks come from packs made by their creators, which you install yourself.
Checked on 2026-12-08, not tested with this mod:

| Pack | Licence | Minecraft | Link |
|---|---|---|---|
| Chuzume's Unobstructive Armors (smaller armor, skin stays visible) | MIT | 1.21.9 to 1.21.11 | <https://modrinth.com/resourcepack/chuzumes-unobstructive-armors> |

Install: download the zip from the link, open Style Library > Armor > Resource packs, press "Open Pack Folder", drop
the zip in, move it to the selected list and press Done. The pack stays under its creator's licence. Before any pack
is ever bundled here, its licence must allow redistribution and its notice must be shipped with it.

## PvP practice
Tiers LT5 to HT1 and five modes. Modes, techniques and round rules are in the
[root README](../README.md#pvp-practice-bot); how to run it is under Training above.

## Configuration
- Main file: `config/tempestclient.properties`. A pre-rename `tempestwings.properties` (and its three profile files) is
  copied automatically on first start; the old file is left in place.
- Profiles: `config/tempestclient-profile-1.properties` to `-3` (Interface page).
- Missing entries fall back to defaults, so old configs keep working.
- The internal mod id and Java package are still `tempestwings` on purpose: renaming them would break resource-pack
  ids and saved keybindings. Only the public name changed.

## Build
Java 21 and internet (first build downloads Minecraft and Fabric).

    ./gradlew build        # build/libs/tempest-client-1.5.0-beta.jar
    ./gradlew runClient

Fabric Loom 1.14.10 with Gradle 9.2.0 (pinned in `gradle/wrapper`). GitHub Actions (`.github/workflows/build.yml`)
builds `project/`, checks the packs and essential classes, uploads the jar as `tempest-client-jar`, runs the client
smoke test in `smoke/` and boots a dedicated server with the mod.

`tools/SelfCheck.java` checks the Minecraft-free logic (camera presets, bot commands, F10 chord, takeoff trigger, wing
meshes) with plain `javac`; the commands are at the top of the file.

## Known limitations
- Version 1.5.0-beta is built and smoke-tested by CI only. It has not been tested in game by a person.
- Not run together with Sodium, Sodium Extra, Iris or shader packs.
- The dedicated server is only checked to start. Training with a remote client has not been run.
- The camera can clip through terrain (no collision handling), especially in the low-angle shot.
- The elytra mixin keeps `defaultRequire: 0`, so if its target ever fails to match, the wings still draw but the
  vanilla elytra would not be hidden, silently.
- CPS counts presses of the attack/use keys, not raw mouse clicks.
- Zoom, weather hiding and the time override are mixins on `GameRenderer.getFov`, `World.getRainGradient` and
  `World.getThunderGradient` with `defaultRequire: 0`; if a target ever fails to match they do nothing, silently.
- The time override uses `ClientWorld.setTime`; whether it fully controls the sky on 1.21.11 (which reworked world
  clocks) is untested.
- The Home page's "players online" is the size of the tab list; some servers hide or fake it.

## Not implemented yet
Sky and cloud colour, a custom wing library with your own files and thumbnails, custom background images, a video
player or multi-track editor inside the game, sound in recordings, ground-item and swing-animation settings, a language
setting, and sound options beyond the wing sounds toggle.

## Manual test checklist
1. Build starts the game with no mixin or registration errors in `latest.log`.
2. F10 opens the menu; F10 + 1 opens the quick panel and keeps your hotbar slot; Right Ctrl opens the menu; each
   closes again; pressing 1 afterwards selects slot 1.
3. R with no elytra shows no wings; with an elytra they appear on the back, follow sneaking and gliding, and disappear
   when the elytra is removed. Check all 14 styles in daylight and darkness (none unexpectedly dark).
4. Water: float just above the surface and look from above, level and low angles; then go underwater and check that
   water and blocks still cover the wings. Also check next to stained glass and particles.
5. Camera: orbit, sequence presets, low angle, switching between them, F5, pause menu, death, changing dimension.
6. HUD editor: move, hide, resize; restart the game; change dimension.
7. Bot: each mode at a low, middle and high tier, on Peaceful. Countdown and "Fight!", technique switches, gear
   options, give kit (cheats on), Reset round, Remove bots, Nobody dies with and without a totem, dying mid-fight,
   respawning far from the fight, and a second player joining a LAN world.
8. Zoom (hold and toggle), crosshair styles and cooldown bar, hit/kill/jump/drift effects, hide weather, time of day.
9. Change settings and profiles, restart, confirm they persist. Check Options > Resource Packs lists all 26.
10. Record with F9, add a marker, stop, play the file, export a clip. Quit while recording: the file must still play.
11. Training on a dedicated server: operator and non-operator, a second player nearby, leaving mid-fight.
12. With Sodium and Sodium Extra installed: effects and TEMPEST particles still show.
