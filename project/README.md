# TEMPEST CLIENT (Fabric, Minecraft 1.21.11)

A client mod with an optional server half: the same JAR on a Fabric server provides the training opponent there.
**Fabric API is the only mod dependency.** Java 21.

TEMPEST CLIENT bundles an animated **Wing System**, a cinematic **camera**, **HUD boxes**, particle effects (hit, kill,
jump circle, drift), **zoom**, a custom **crosshair**, client-side **weather/time** overrides, a **Textures** page
(26 built-in packs), **training** (practice bot, six exercises, statistics) and silent **video recording**, all behind
one menu.

> Status: **beta, built and smoke-tested by CI, not tested in game by a person.** Follow
> [Manual test checklist](#manual-test-checklist) before relying on a feature, and see
> [Known limitations](#known-limitations). What CI covers is listed in [Testing](#testing).

## Keys

| Default | Action | Rebind |
|---|---|---|
| F10 (tap) | Open the menu (it opens when you release the key) | Menu > Settings, or Options > Controls |
| F10 + 1 | Open the studio menu. Hotbar slot 1 is not selected | follows the F10 binding; the 1 is fixed |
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

Keys you already rebound keep their binding (Minecraft stores it in `options.txt`). F10 and Right Ctrl also close the
menu and the studio menu.

## Studio menu (F10 + 1)
A second, complete menu: category tabs (All, Textures, Combat, Visuals, Player, Training, More, Theme), a list of
modules with switches, the chosen module's settings, and search. Bottom buttons: Menu, Edit HUD, Add bot, Drop bot,
Stop cam.

## Menu pages
Six pages: Combat - Training - Visuals - Textures - Player - Settings. Type in the search box to find any setting.
- **Combat**: the practice bot and your kit, then hit, kill and blade effects.
- **Training**: the six exercises and your statistics.
- **Visuals**: performance profiles, motion blur, light, fire, held and dropped items, glint, totem pop; wing effects;
  jump circle and drift; and the world (weather, time, sky and clouds).
- **Textures**: custom totems, the bundled style packs, and the **Elytra texture** module (wings on or off, size, flap
  speed, wing style, custom wing files).
- **Player**: zoom, crosshair, HUD boxes, camera shots and recording.
- **Settings**: keybinds, interface, and a Diagnostics list of the game hooks that have run.

### Interface
Theme (Obsidian, Graphite, Ash, Liquid Glass), accent, opacity, corner radius, window style (Modern, Glass, Flat,
Sheen, Neon, Material), menu size, background (Game, five drawn scenes, Custom image) with a darkening slider,
and three profiles. "Reset all settings" restores the defaults and leaves statistics alone.

The **Liquid Glass theme** (the default) has sixteen colours: Crimson, Arctic, Aurora, Amethyst, Emerald, Rose,
Sunset, Pearl, Smoke, Sakura, Ocean, Lava, Forest, Midnight, Candy and Gold, each in four finishes: Frosted, Clear,
Neon and Flow (which drifts to the next colour and back). Tap a colour to wear it. It covers the menu, studio menu,
HUD editor, HUD boxes and exercise overlay. Blur can be switched off; its strength follows the game's Menu Background
Blur setting. Reduced animation stops the motion.

**Touch** (for launchers that turn a finger into the left button): swipe to scroll, tap to change, drag a slider
sideways. No action needs a right-click or a wheel.

- **Custom image**: put PNG or JPG files in `config/tempestclient-backgrounds`, pick the file ("Rescan" after adding
  files) and a fit: Fill, Fit or Stretch. It is decoded off the render thread, limited in size, and freed when you stop
  using it. A missing or invalid file falls back to the Game background.
- **Language**: the menu is in English. `name.json` files in `config/tempestclient-lang` (`"name"` and
  `"translation"`, English text to yours) add others. None are bundled.

## Performance profiles (Visuals > Performance)
| Profile | Low-lag | Particle density | Particle limit / tick | Effect quality | Reduced animation | Glass blur |
|---|---|---|---|---|---|---|
| Ultra Lite | on | 50 % | 40 | Low | on | off |
| Balanced | off | 100 % | 200 | Medium | off | on |
| Visual Quality | off | 150 % | 400 | High | off | on |

Changing any of these shows **Custom**. Quality sets the sample count of motion blur, bloom and sun rays. An effect that
is switched off does no work. **No frame rates were measured**; compare them on your own device.

## Wing System
- **Wings only show while you wear an elytra** (or another item with the glider component). Summoning them without
  one tells you to put one on. If you wear one, the inventory's player preview shows them too.
- Takeoff also plays by itself when you start gliding (Visuals page > Wing behaviour > Takeoff when gliding).
- **Water**: wing surfaces now write depth, so water behind them is no longer painted over them, and water in front
  of them (you are submerged) still covers them. The soft glow and reveal aura are light-only and can still be tinted
  by water; set Glow to 0 to remove the halo. Semi-transparent parts of membrane wings hide water behind them.
- 14 styles: Void, Storm, Nature, Frost, Flame, Angel, Phoenix, Crystal, Galaxy (feathered), Devil, Dragon, Ender Dragon,
  Wither (membrane), Fairy (insect). Wing size 0.5x-3x, flap speed 0.25x-3x.
- Animations: reveal burst, idle breathing, folding when sneaking, running sweep, flapping in the air, gliding beat,
  and the **takeoff** (spread, hard flaps, settle, 1.3 s) on its own key.
- **Sound options** (Wings page): volume, and separate switches for the charge, burst and flap sounds.
  They scale with Minecraft's own sound sliders; with sound off in Minecraft nothing plays.
- Animation state is dropped when the world changes, so a pending takeoff cannot carry into another world.

### Custom wings (the 15th slot)
Style **Custom** wears a picture of your own.
- Folder: `config/tempestclient-wings` (button "Open folder", "Rescan" after adding files). Up to 64 files are listed,
  favourites first (the "Favourite file" switch).
- Format: one **PNG** of one wing, laid flat. Left edge is the body side, right edge the tip, top is the leading edge;
  the other wing is mirrored. 32 to 2048 px on each side, at most 4 MB, file names of plain letters, digits, spaces,
  `. _ -` ending in `.png`, 64 characters at most. A file that fails the check is refused with the reason on the page.
- The preview card shows a thumbnail made from the picture (alpha-weighted, shape kept). The file is read, checked and
  decoded off the render thread and uploaded as a dynamic texture; the choice and favourites are saved
  (`customWing`, `customFavs`). Custom wings use the Fairy wing's shape and arm art. There are no custom meshes.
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
- **Sky and clouds**: tint the overworld sky and the cloud colour (hue, saturation, and for the sky a strength). Fog at
  the horizon follows the sky tint so no seam shows. It is a colour multiplier on what the game computes, so day and
  night, rain and sunsets still change the sky, and changes are applied each frame without a jump. Nothing is sent to
  a server. It is on top of the vanilla sky renderer, so a mod or shader that replaces the sky may ignore it.

## Camera
Only the render camera is moved; your yaw, pitch and mouse input are never changed. The camera stops short of solid
blocks instead of passing into them. The perspective you had is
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
Twenty widgets in five library groups:
- **Performance**: FPS, Ping
- **World**: Coordinates, Speed, Game time (real clock), World time, Dimension, Server, Compass
- **Input**: CPS, WASD keys, Mouse buttons, Attack/use keys, Keystrokes
- **Client**: Module list, Keybinds, Session, Status
- **Player**: Held item, Hunger

CPS and Mouse buttons count physical mouse clicks. Attack/use keys counts presses of those bindings however they are
bound. Ping is 0 in singleplayer.

### HUD editor
Open it from Player > HUD or with **Edit HUD** in the studio menu.
- Drag to move. Drag the corner to resize (uniform scale; no separate width and height). Saved positions are kept on
  screen when the window gets smaller.
- **Multi**, or a box dragged over empty space, selects several widgets. Align and distribute are in the Edit panel.
- The snap button cycles Snap off, Guides and Grid. **Undo** / **Redo** keep 50 steps.
- The Edit panel holds visibility, lock, size, layer order, per-widget style, copy / paste style and reset. The same
  actions are in the right-click menu. Touch has no right-click: use the Edit panel.

| Key in the editor | Action |
|---|---|
| Arrows | Nudge 1 px (Shift: 10 px) |
| Ctrl+Z | Undo |
| Ctrl+Y or Ctrl+Shift+Z | Redo |
| Ctrl+C / Ctrl+V | Copy / paste style |
| Delete or Backspace | Hide the chosen widgets |
| Escape | Close the context menu, then the panel, then the editor |

### Layouts
Built in: Default, Corners, Minimal. To save your own, type a name in the Layouts panel and press Save. Saved layouts
can be loaded, renamed and deleted (second tap confirms).

### Keystrokes widget
Themes: Follow HUD Theme, Tempest Red, Minimal Monochrome, Frosted Glass, Neon Edge, Soft Gradient, Custom. Custom
sets panel, key, letter and border colours, plus glow. All themes: choose the keys shown, key size, spacing, corners,
panel opacity, letter size and press animation.

## Themes
Settings > Themes.
- **Looks** (presets): Tempest Classic, Frosted Glass, Dark Aurora, Liquid Surface, Deep Mist, Minimal Monochrome.
- **Theme maker**: save the current look under a name, duplicate, rename, delete (second tap). Saved themes are kept
  across a restart and across "Reset all settings".
- **Colour rows**: drag the colour field and hue strip, type a hex code after tapping the code, or tap one of ten
  swatches.

## Menu materials, block outline and aura (Visuals page)
- **Materials**: Aurora, Classic Mist, Deep Mist, Fog, Glass, Granite, Liquid metal, Portoro, Starfield, Water, Fluid,
  or Off. Drawn on the backdrop, panel or both, with colour, intensity, speed, opacity, scale, distortion, grain, depth
  and highlight controls.
- **Material effects**: colour fringes, glitch, pixelate, rainbow, wave. They change the menu material only, never the
  game view.
- **Block outline**: colour, second colour, opacity, thickness, face fill, animation. Only the block you look at, never
  through walls. The game's high contrast outline setting takes priority.
- **Particle aura**: Bloom, Spark, Mist, Smoke or Streak, with colour, size, rate, speed and lifetime.

## Visuals page: items
Held and dropped items, all client side, drawing only (the stack itself is never changed).
- **Held item**: size (existing), left/right, up/down and distance offsets (-30 to 30 cm), tilt (-45 to 45 deg) and
  **swing feel** (50 to 200 %, how far the swing curve goes). Defaults leave vanilla untouched.
- **Dropped items**: size (50 to 200 %) and height above the ground (0 to 50 cm).
- **Enchantment glint** switch: off hides the glint on items you draw (hand, inventory, ground). The glint's
  appearance can still be changed through Textures packs; **recolouring the glint itself is not implemented**
  (it needs a change inside Minecraft's render pipeline).
- At defaults the hooks add nothing; the matrix changes are pushed and popped around the vanilla call.

## Textures
26 built-in resource packs, one chosen per category (melee, food, crystal, anchor, totem, fire, enchantment glint),
also listed in Options > Resource Packs. Right-click a wing style card to favourite it (favourites are listed first);
hover one to preview it on your player.

## PvP kits
Eight kits, one table in `Kits.java` that dresses the practice bot and builds the commands for your inventory. Give kit
asks the server (the mod's own channel, so no long chat line can be dropped) to run `/clear` then one `/item replace
entity` per slot, so the whole inventory is replaced and nothing of the old kit
stays. It needs cheats or operator rights. Armour slots, hotbar slots 1-9 and the main inventory are filled in a fixed
order; the off hand holds the totem (shield in the Sword and Axe + Shield kits). P4 = Protection IV, U3 = Unbreaking III,
M = Mending, FF4 = Feather Falling IV. Everything has Unbreaking III and Mending unless noted.

| Kit | Armour | Hotbar | Main inventory |
|---|---|---|---|
| Sword | Diamond, P4, boots FF4 | Sword (Sharpness V, Sweeping Edge III), axe (Sharpness V), 64 golden apples, 16 pearls, 64 steak | 16 pearls, 64 golden apples |
| Axe + Shield | Diamond, P4, boots FF4 | Axe (Sharpness V), sword, bow (Power V, Flame), crossbow (Quick Charge III, Multishot), 64 arrows, 32 golden apples, 16 pearls, 64 steak | 64 arrows, 64 golden apples |
| Mace | Netherite, P4, boots FF4 | Mace (Density V, Wind Burst I), mace (Breach IV), sword, axe, 64 wind charges, 64 golden apples, 16 pearls, totem, shield | 2x64 wind charges, 8 enchanted golden apples, 16 pearls, 2 totems, 64 XP bottles, 2 splash Strength II, 2 splash Swiftness II |
| Spear + Mace | Netherite, P4, boots FF4 | Spear (Lunge III), both maces, axe, 64 wind charges, 64 golden apples, 16 pearls, totem, shield | 2x64 wind charges, 64 steak, 16 pearls, 2 totems, 2 splash Strength II, 2 splash Swiftness II |
| Crystal | Netherite, helmet P4 + Respiration III + Aqua Affinity, leggings Blast Protection IV, boots P4 + FF4 + Depth Strider III | Sword (Sharpness V, Sweeping Edge III, Knockback I), 64 obsidian, 64 end crystals, 64 respawn anchors, 64 glowstone, pickaxe (Efficiency V), 64 golden apples, 16 pearls, totem | 64 each of obsidian, end crystals, respawn anchors, glowstone; 6 totems (8 in total); 64 golden apples; 32 pearls; axe; crossbow; 64 arrows; shield; Strength II and Swiftness II potions; 64 XP bottles |
| Elytra + Mace | Netherite helmet, elytra (chest), leggings, boots | Mace (Density V, Wind Burst I), 64 wind charges, 64 fireworks (flight 3), 64 golden apples, 16 pearls, netherite chestplate for landing, mace (Breach IV), totem, shield | 2x64 wind charges, 2x64 fireworks, 8 enchanted golden apples, 16 pearls, 2 totems, 64 XP bottles |
| Minecart | Diamond, leggings Blast Protection IV | Sword, bow (Power V, Flame), 64 rails, 2 TNT minecarts, flint and steel, 64 golden apples, 16 pearls, 64 arrows | 7 TNT minecarts, axe, 64 rails, 64 activator rails, 16 redstone blocks, 64 cobwebs, 64 logs, 64 steak, 2 totems, shield, 64 arrows |
| NethPot | Netherite, P4, boots FF4 | Sword (Sharpness V, Fire Aspect II), 16 pearls, 64 golden apples, 6 splash Instant Health II | 15 more splash Instant Health II (21 in total), 3 Strength II, 3 Swiftness II, 3 long Fire Resistance, 2 totems, 64 XP bottles |

Sources and limits. Armour, sword, axe and shield enchantments follow the Minecraft Wiki Tutorial:PvP page; the
counts of crystals, anchors and potions follow the unofficial community kit lists in the pvp-trainer project and
lumenpvp.com. **No source gives a hotbar slot order**, so the order above (weapon in slot 1, consumables after it,
totem and shield last) is ours. Where sources disagree we chose: Wind Burst I (the wiki; one list says II or III) and
Blast Protection IV leggings in the Crystal and Minecart kits. Mace enchantments follow the 1.21 rules (Density and
Breach are exclusive, so there are two maces; Wind Burst is exclusive with neither). The Spear + Mace and Elytra + Mace
kits are our own combinations. Minecart and NethPot did not exist as modes before this version.
References: https://wiki.ronlab.site/content/minecraftwiki_en_all_maxi_2025-11/ (Tutorial:PvP_(Java_Edition), Lunge,
Wind_Burst, Enchanting/Levels), https://minecraft.wiki/w/Enchantment_Mechanics,
https://feedback.minecraft.net/hc/en-us/articles/41809981427213-Minecraft-Java-Edition-1-21-11-Mounts-of-Mayhem,
https://github.com/vtrhtfxn/pvp-trainer (and pull request 22), https://lumenpvp.com/modes,
https://www.sportskeeda.com/minecraft/list-max-level-minecraft-enchantments,
https://www.sportskeeda.com/minecraft/what-incompatible-enchantments-minecraft,
https://minecraft.wiki/w/Minecart_with_tnt.

The bot is a mannequin with equipment slots only, so it gets the armour, main hand and off hand of the kit, in the
material of its Gear option. It does not use anchors or glowstone. Its armour is enchanted.

## Custom totems
Textures page > **Custom totems**: seven designs with their names and a Vanilla card. Click a card to use it; the
large preview on the left shows the card you point at (or the one in use), and the chosen card has an accent outline
and "In use". The choice is saved in the config file (`customTotem`) and kept after a restart.

| Design | Asset id | Custom model data |
|---|---|---|
| Ciel 1 | 483044 | 1001 |
| Haimiya | 483045 | 1002 |
| Alya | 483046 | 1003 |
| Kurumi 1 | 483047 | 1004 |
| Female Rimuru | 483048 | 1005 |
| Kurumi 2 | 483049 | 1006 |
| Ciel 2 | 483050 | 1007 |

How it works. The JAR has the seven PNGs (`assets/tempestwings/textures/item/totem/<id>.png`, byte-identical to the
pack), one item model each, and `assets/minecraft/items/totem_of_undying.json`, which maps model data 1001-1007 to the
seven models (the same table as the original pack, so a server that hands out totems with that model data shows the
same art, and no resource pack has to be enabled). A client-side mixin on `ItemModelManager` gives the item that is
being drawn the model data of the chosen design, on a copy used for drawing only. The real stack, the server and the
totem's effect are untouched, and a totem that already has model data from a server keeps it. The older "totem"
resource-pack styles on the Textures page still work; the custom design wins while one is chosen.

## Visual effects
Each is off by default, has its own switch and does no work while off.
- **Motion blur** follows camera rotation only. It keeps no previous frames, so it cannot ghost or flip. Walking or
  moving things do not blur.
- **Bloom**, **sun rays** (overworld, clear weather, sky above you) and **fullbright**. Fullbright never changes your
  saved brightness setting.
- **Enhanced rain** splashes, **ground mist** and **blade trail** are particles.
- TEMPEST's own particles are created directly, so Sodium Extra's per-particle switches (and the vanilla Particles
  setting) do not hide them. This follows from Sodium Extra's source; the switches themselves were not tried.

## Practice bot (Combat page)
The opponent is a server entity. In singleplayer the built-in server runs it. On a dedicated server, put the same JAR
and Fabric API in the server's `mods/` folder; the page shows **Server module: Ready** when it can be used, and
**Not on this server** otherwise. A client alone cannot create an opponent on a server without it.

- Permissions: in singleplayer or LAN only the host, and only while alone. On a dedicated server only operators, one
  session at a time. Other players cannot damage the bot, and its explosions hurt only the person training.
- **Personality**: Custom tier, Beginner (HT5), Intermediate (LT3), Advanced (HT2) or Adaptive. Adaptive moves up or
  down one tier after each round, two when the winner kept more than 60 % health.
- Higher tiers differ in decisions, timing and movement, never in damage or health: they wait out your hit immunity,
  circle away from your crosshair, make room before healing, wait with a crystal until it counts, and follow an axe
  shield break with the sword. Strafing eases in and out, and the bot avoids lava, fire, long drops and walls.
- **Elytra + Mace really flies**: it takes off, climbs on firework rockets, dives at you, folds its wings above you and
  smashes on the way down.

### Your kit: five different things
| Control | What it does | Needs |
|---|---|---|
| Bot gear > Copy my gear | The bot wears your armour, off hand and held weapon as they are at the moment you summon it. Your inventory is not touched. It keeps that copy for the session. | the bot |
| Save my inventory (Kit 1-3) | Stores everything you carry and wear, in the world computer's `config`. Changes nothing. | host, or operator on a server |
| Give kit with "Player kit" set to a saved kit | **Replaces** your inventory with that saved kit. | cheats on / operator |
| Give kit with a built-in kit | **Replaces** your inventory with one of the eight kits below. | cheats on / operator |
| Bot gear > a saved kit or a material | Dresses only the bot. A saved kit also decides its fighting style from the items. | the bot |

Every action reports success or the reason it failed, in the menu and in chat.

## Training page
**Exercises**: Aim Tracking, Movement, Combo, Shield, Critical-Hit and Reaction training, each with Easy, Medium and
Hard, instructions, Start, Stop and save, Reset session and a live overlay. All but Reaction use the practice bot and so
need what it needs; their rounds do not count as wins or losses. Change exercise or difficulty, then press Start again.
Shield training needs a shield in your off hand. Reaction time is measured per frame, so it includes your display delay.

**Statistics**: sessions, wins and losses, swings, hits, misses, accuracy, damage dealt and received, average round
length, a chart of the last 30 sessions and a breakdown by mode or difficulty. A **swing** is an attack key press; a
**hit** is damage the server confirmed. Stored in `config/tempestclient-training.csv` (newest 500 sessions).

## Recording (Player page)
Records what is on screen to a **Motion JPEG AVI** in `tempestclient/recordings`, written by the mod itself. FFmpeg is
not needed. **There is no sound**, no MP4 and no editing: capturing the game's audio would need the game's sound output
to be rerouted, which this mod does not do. Record sound with your system's recorder if you need it.

- F9 starts and stops. Frame rate 20, 30 or 60; size: window, 720p or 480p. Resizing the window ends the recording.
- Files are large; a recording stops short of 2 GB. An existing file is never overwritten.
- **Play** opens the newest file in your system's video player (VLC plays it). The REC badge is part of the picture;
  switch it off for clean footage. Nothing runs while you are not recording.

### Armor (not bundled)
No armor textures ship with the mod. Armor looks come from packs made by their creators, which you install yourself.
Checked on 2026-12-08, not tested with this mod:

| Pack | Licence | Minecraft | Link |
|---|---|---|---|
| Chuzume's Unobstructive Armors (smaller armor, skin stays visible) | MIT | 1.21.9 to 1.21.11 | <https://modrinth.com/resourcepack/chuzumes-unobstructive-armors> |

Install: download the zip from the link, open Textures > Armor > Resource packs, press "Open Pack Folder", drop
the zip in, move it to the selected list and press Done. The pack stays under its creator's licence. Before any pack
is ever bundled here, its licence must allow redistribution and its notice must be shipped with it.

## PvP practice
Tiers LT5 to HT1 and eight modes. Modes, techniques and round rules are in the
[root README](../README.md#pvp-practice-bot); how to run it is under Practice bot above.

## Configuration
- Main file: `config/tempestclient.properties`, written to a temporary file and swapped in. Unreadable values fall back
  to their defaults one by one. A pre-rename `tempestwings.properties` is copied on first start.
- Profiles: `config/tempestclient-profile-1.properties` to `-3`.
- Missing entries fall back to defaults, so old configs keep working. An old `lowLag=true` config starts at 50 %
  particle density.
- Statistics: `config/tempestclient-stats.properties` (playtime and launches) and `config/tempestclient-training.csv`
  (training history). If the history cannot be read it is left as it is.
- The internal mod id and Java package are still `tempestwings` on purpose: renaming them would break resource-pack
  ids and saved keybindings.

## Build
Java 21 and internet (first build downloads Minecraft and Fabric).

    ./gradlew build        # build/libs/tempest-client-1.8.0-beta.jar
    ./gradlew runClient

Fabric Loom 1.14.10 with Gradle 9.2.0 (pinned in `gradle/wrapper`). GitHub Actions (`.github/workflows/build.yml`)
builds `project/`, checks the packs and essential classes, uploads the jar as `tempest-client-jar`, runs the client
smoke test in `smoke/` and boots a dedicated server with the mod.

## Testing
- `tools/SelfCheck.java`: the Minecraft-free logic (camera presets, bot decisions, kits, exercise scoring, training
  history, the video writer) with plain `javac`; the commands are at the top of the file.
- `smoke/`: a real client under CI, repeated with Sodium, Sodium + Iris and Sodium + Sodium Extra: every bot tier and
  mode, elytra flight, kits and saved kits, an exercise and the statistics file, the menu pages, camera collision,
  performance profiles, recording, and a dedicated server with a client connected.
- CI is a software-rendered test machine. It says nothing about frame rates or how anything feels to play.

## Known limitations
- No Kawase blur: the menu uses the game's own blur.
- No TPS widget: the client is not told the server's tick rate.
- Version 1.8.0-beta is built and tested by CI only. **It has not been tested in game by a person**, or on a phone or
  any other physical device.
- No sound in recordings, no MP4, no video editing.
- No frame rates were measured.
- The bot does not run out of rockets, and a custom background picture is decoded before its pixel size is checked
  (files over 24 MB are refused first).
- Exercises and statistics come from simple rules (for example "moving" means faster than a slow walk). They are
  training aids, not ratings. Damage and hits are only counted against the practice bot.
- The bot's pathing is local: it steps around hazards but does not plan routes through buildings. Its flight needs open
  sky.
- Iris shader packs were not tested; only Iris without a pack.
- Armour packs and third-party mods other than those above are untested.
- Zoom, weather hiding, the time override and other client hooks use `defaultRequire: 0`; if a future game version
  breaks one it does nothing, and Settings > Diagnostics shows which hooks have run.
- Glint recolouring is not implemented. There is no friends list.

## Manual test checklist
1. The game starts with no mixin or registration errors in `latest.log`.
2. F10 opens the menu; F10 + 1 opens the studio menu and keeps your hotbar slot; Right Ctrl opens the menu.
3. Liquid Glass: preview and pick several of the sixteen colours and each finish, restart, confirm it stays. Try Obsidian, Graphite and Ash again.
4. Save my inventory, clear it, Give kit: everything is back, enchantments included. Summon with Copy my gear.
5. Bot: each mode at a low, middle and high tier. Watch Elytra + Mace take off and land, indoors and outside.
6. Touch: swipe long pages, tap switches, drag sliders, use the HUD editor buttons.
7. Each exercise: Start, play a minute, Reset, Stop. Check the numbers against what you did.
8. Statistics: fight a few rounds, restart the game, confirm they stayed; Clear statistics needs two presses.
9. Wings with and without an elytra, under and above water.
10. Camera shots in a small room and outdoors; F5, pause menu, death.
11. HUD editor: move, hide, resize; click counters with mouse and with a rebound attack key.
12. Performance profiles: compare frame rates on your device.
13. Record, stop, play the file. Resize the window while recording. Quit while recording: the file must still play.
14. Dedicated server: operator and non-operator, a second player nearby, leaving mid-fight.
15. With Sodium, Sodium Extra and Iris (with and without a shader pack).
16. HUD editor by touch: drag, corner resize, Multi, Align, Undo, save and load a layout.
17. Theme maker: save, rename, delete, restart. Type a hex code and tap swatches with the on-screen keyboard.
18. Materials and effects: readability and smoothness on your device.
