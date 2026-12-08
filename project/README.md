# TEMPEST CLIENT (Fabric, Minecraft 1.21.11)

Client-side mod. **Fabric API is the only dependency.** Java 21. No server component.

TEMPEST CLIENT bundles an animated **Wing System**, a cinematic **camera**, **HUD boxes**, particle effects (hit, kill,
jump circle, drift), **zoom**, a custom **crosshair**, client-side **weather/time** overrides, a texture **Style Library**
(27 built-in packs) and a singleplayer **practice bot**, all behind one menu.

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

Keys you already rebound keep their binding (Minecraft stores it in `options.txt`). F10 and Right Ctrl also close the
menu and the quick panel.

## Quick panel
A second, one-screen interface: every module as a switch (hover for its description) and buttons for the full menu,
HUD editor, summon bot, remove bots and stop camera.

## Menu pages
Home - Wings - Effects - Camera - Combat - Movement - Visuals - Player - World - HUD - Style Library - Keybinds -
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
23 built-in resource packs, one chosen per category (melee, food, crystal, anchor, totem, fire), also listed in
Options > Resource Packs.

### Armor (not bundled)
No armor textures ship with the mod. Armor looks come from packs made by their creators, which you install yourself.
Checked on 2026-12-08, not tested with this mod:

| Pack | Licence | Minecraft | Link |
|---|---|---|---|
| Chuzume's Unobstructive Armors (smaller armor, skin stays visible) | MIT | 1.21.9 to 1.21.11 | <https://modrinth.com/resourcepack/chuzumes-unobstructive-armors> |

Install: download the zip from the link, open Style Library > Armor > Resource packs, press "Open Pack Folder", drop
the zip in, move it to the selected list and press Done. The pack stays under its creator's licence. Before any pack
is ever bundled here, its licence must allow redistribution and its notice must be shipped with it.

## PvP practice (Combat page)
A vanilla zombie in armour summoned with the game's own `/summon`. Difficulty: Easy, Normal, Hard, Hacker. Modes:
Sword, Axe, Mace, Spear + Mace, Crystal. "Bot moves and attacks" off gives a standing target. "Give kit" adds the
items for the mode to your inventory with `/give`. Singleplayer with cheats on only; refused on servers and on
Peaceful. It is not a custom AI: a zombie cannot mace-smash, charge a spear on purpose or place crystals. Crystal
mode is a totem-holding target.

## Configuration
- Main file: `config/tempestclient.properties`. A pre-rename `tempestwings.properties` (and its three profile files) is
  copied automatically on first start; the old file is left in place.
- Profiles: `config/tempestclient-profile-1.properties` to `-3` (Interface page).
- Missing entries fall back to defaults, so old configs keep working.
- The internal mod id and Java package are still `tempestwings` on purpose: renaming them would break resource-pack
  ids and saved keybindings. Only the public name changed.

## Build
Java 21 and internet (first build downloads Minecraft and Fabric).

    ./gradlew build        # build/libs/tempest-client-1.2.0-beta.jar
    ./gradlew runClient

Fabric Loom 1.14.10 with Gradle 9.2.0 (pinned in `gradle/wrapper`). GitHub Actions (`.github/workflows/build.yml`)
builds the source ZIP, checks for 27 packs and the essential classes, and uploads the jar as `tempest-client-jar`.

`tools/SelfCheck.java` checks the Minecraft-free logic (camera presets, bot commands, F10 chord, takeoff trigger, wing
meshes) with plain `javac`; the commands are at the top of the file.

## Known limitations
- Version 1.2.0-beta changes have not been compiled against Minecraft or tested in game. The first build may reveal
  compile errors.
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
Custom wing library (file format, thumbnails), recording and clip editor, timeline editor, FFmpeg export, the visual
modules Glow, Bloom, Sky, Clouds, Sun rays, enhanced Rain, Mist and Blades, fullbright, item positioning and held-item
swing/ground-item/enchant-glint settings, custom background images and an open-folder button, favourites and a style
gallery with previews, a language setting, and sound options beyond the wing sounds toggle.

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
7. Bot: each mode and difficulty, give kit, remove bots, Peaceful refusal.
8. Zoom (hold and toggle), crosshair styles and cooldown bar, hit/kill/jump/drift effects, hide weather, time of day.
9. Change settings and profiles, restart, confirm they persist. Check Options > Resource Packs lists all 27.
