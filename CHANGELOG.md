# Changelog

Notable project changes are documented here.

The project has not yet published a verified stable release.

## 1.8.0-beta (unreleased)

Built and tested by CI. Not yet tried by a person on a touch screen or a phone.

### Added
- Updates tab: signed update checks against GitHub Releases, Stable and Beta channels, verified downloads, install
  after exit on desktop with backup and rollback. Off until a release signing key is set (project/UPDATES.md).
- Theme presets, a theme maker, typed hex codes and colour swatches.
- A second complete menu on F10 + 1 (replaces the one-screen quick panel).
- Eleven menu materials and five material effects, a custom block outline and a particle aura.
- HUD editor: resize, multi-select, snap and grid, align and distribute, layers, lock and hide, undo and redo,
  copy and paste style, per-widget style, saved and built-in layouts.
- Twenty HUD widgets and a Keystrokes widget with its own themes.

### Fixed
- A drag whose release was lost no longer moves things on the next swipe.
- HUD boxes no longer hide under the editor toolbar.

## 1.7.0-beta (unreleased)

Built and tested by CI. Not yet tried by a person on a touch screen or a phone.

### Fixed
- Touch: swiping the menu could flip the setting the finger started on. Settings now act on release, and a swipe
  scrolls, with momentum.
- While a key was waiting to be bound, any tap bound the left mouse button to it. A left click now cancels; other
  mouse buttons still bind.

### Added
- Eight more Liquid Glass colours (sixteen) and four glass finishes: Frosted, Clear, Neon and Flow.
- Touch ways to do what needed a right-click or a wheel: reset a key with the round arrow, favourite a wing style
  with its star, show or hide and resize HUD boxes with buttons.
- Animations: the menu pops open, rows slide in, the page marker glides, taps ripple, switches stretch, lists unfold.

### Changed
- Settings on a page are grouped on glass sheets; the Settings page starts with the themes.
- Liquid Glass is the default theme for new and reset configs. A theme already saved is kept.
- HUD boxes and the exercise overlay are glass under Liquid Glass.
- The "Liquid glass" window style is now called "Sheen".

## 1.6.0-beta (unreleased)

Built and tested by CI. Not yet tested in game by a person. No frame rates were measured.

### Fixed
- Save my inventory and Give kit: the result was only shown behind the open menu; now the menu and chat say it.
  Saving works for the host in a shared world. A save replaces the file safely, and an unreadable item or file is
  reported instead of silently dropped.
- Copy my gear is captured once per summon (not again at every bot respawn), keeps an empty off hand empty, no longer
  invents a weapon, and the bot fights in the style the copied items call for.
- The cinematic camera no longer passes into blocks.
- A recording never overwrites an older one, leaves no empty file, closes its file after a failure and says why it
  stopped.

### Added
- Liquid Glass theme with eight colour variants and preview.
- Training page: six exercises and persisted statistics with charts.
- Performance profiles (Ultra Lite, Balanced, Visual Quality, Custom), particle density and limit, effect quality.
- Practice bot: real Elytra flight, smoother strafing and aiming, hit timing, sword follow-up after a shield break,
  better healing, crystal and minecart decisions, hazard avoidance.
- Attack/use key counter separate from the mouse click counter; a Diagnostics list of game hooks.

### Changed
- CPS and Mouse buttons boxes count physical mouse clicks only.
- Low-lag mode no longer halves particles by itself; the particle density setting does (old configs start at 50 %).
- Reduced animation moved to Visuals > Performance.

## 1.5.0-beta (unreleased)

Built and smoke-tested by CI. Not yet tested in game by a person.

### Changed
- The menu has five pages (Combat, Visuals, Textures, Player, Settings) instead of fifteen, and opens on Combat. Combat
  is the Bot training page. Visuals holds the hit, kill and blade-trail effects, wing effects, movement effects and the
  world settings; Style Library is called Textures and holds the wings as the Elytra texture module; Camera, HUD and
  Record moved into Player. The Home page, the rail group labels and the Open Resource Packs button are gone.
- New window styles: Liquid glass (see-through panels, a light that follows the cursor over cards and rail rows),
  Neon and Material.
- Recording is written by the game itself as a Motion JPEG AVI in `tempestclient/recordings`. FFmpeg, sound, markers,
  the timeline and clip export are removed. The F4 marker key is removed.
- The Alya and Haimiya totems had each other's names: 483045 (model data 1002) is Haimiya, 483046 (1003) is Alya.
- The practice bot speeds up and turns over a few ticks instead of changing speed in one tick.

### Added
- Three saved kits: Combat > Your kit > Save my inventory. Pick one under Player kit to get it back, or under Bot gear and the bot fights with it, in the style the items call for.
- The bot turns to look at you all the time, also during the countdown and while standing still.
- Every tier uses its kit: pearls, shield breaking (less often at low tiers), bow shots from range, wind-charge leaps, rocket leaps with elytra. On the ground the Mace kit fights with its sword.
- The practice bot raises its shield between its own swings and when comboed, and at tiers HT3 to HT1 steps back after a hit (S-tap) and throws ender pearls to close a long gap. Ideas from how Theobald's PvP practice map plays; no code or assets taken.
- The practice bot's arm swings when it hits or places (vanilla never animates a mannequin's swing).
- At tiers HT3 to HT1, the bot breaks your raised shield with its kit's axe, including just before a mace smash.
- Low-lag mode (Visuals > Performance): no motion blur, bloom, sun rays, enhanced rain or ground mist, and half the wing particles.
- The practice bot's hits use the enchantments on what it holds (Sharpness, Density, Fire Aspect, Knockback) and it jumps with its kit's own Density mace. It sprints with the sprint pose.
- Eight PvP kits (Sword, Axe + Shield, Mace, Spear + Mace, Crystal, Elytra + Mace, Minecart, NethPot) with
  level-legal enchantments, full hotbars and inventories. The Crystal kit has respawn anchors and glowstone.
  Elytra + Mace, Minecart and NethPot are new practice modes.
- Custom totems: seven anime Totem of Undying designs in a Style Library page gallery, saved after a restart, drawn
  in the hand, inventory and totem pop without a resource pack. A server that uses model data 1001-1007 shows them too.
- Training module that runs on the server (same JAR), with personalities, adaptive difficulty and a Training page.
- Video recording to `tempestclient/recordings`.
- Bloom, sun rays, fullbright, rain splashes, ground mist, blade trail, enchantment glint packs, held item size.
- Favourite wing styles with hover preview, dropdowns, tooltips, draggable scrollbar, space bar in the keystrokes box.

### Changed
- Give kit replaces your whole inventory with the chosen kit (`/clear` then `/item replace`), so no items of the
  previous kit stay. The practice bot wears the enchanted armour and holds the enchanted weapon of its kit, so it takes
  less damage than before.
- Motion blur is a camera-rotation blur with no history frames.
- Menu scrolling is smooth and stays inside the content panel.

### Fixed
- TEMPEST particles are no longer hidden by particle filter mods that cancel `addParticle` (not run with them yet).
- Practice bot: golden apples are eaten to the end; the Sword bot carries its shield; sprint hits push you away instead
  of pulling you in; sprint hits and critical timing work while the bot stands on the ground; jump reset has an effect;
  100% speed is vanilla player speed; no hits through large height differences; "Copy my gear" keeps your weapon;
  turning Moves off lowers the shield; it no longer freezes 40 to 64 blocks away.
- Practice bot rounds: "Auto reset" off now stops after your death; a "Nobody dies" save counts one round instead of
  one per hit; an adaptive tier change applies to the next round; blocked hits are not counted; absorption is counted.
- Spear bot swings the mace when rushed; mace leaps reach further; the crystal bot moves its obsidian when you move;
  Minecart and NethPot bots use TNT carts and healing potions.

## 1.4.0-beta (unreleased)

Not yet tested in game.

### Added
- Practice bot tiers: LT5 to HT1, weakest first. A tier changes how the bot plays (reaction, aim turn speed, accuracy,
  technique chances, spacing), not its damage or health.
- New bot brain, separate from Minecraft classes and covered by the offline self-check: limited turn speed, movement
  prediction, shield with a reaction delay, W-tap knockback, jump reset, mace smash, spear charge, repeated crystals on
  the same obsidian, golden apples and combo escapes.
- Bot rounds: a 3 second countdown, a health name tag, action bar stats, Reset round, auto reset on death and a
  "Nobody dies" mode. Deaths and axe hits on a raised shield are handled by the server events.
- Bot technique switches: attack, shield, strafe, crits, W-tap, jump reset, golden apples. Reach, reaction and speed
  sliders start at the tier's own values and can be put back with "Use tier values".
- Gear options for the bot: mode kit, iron, diamond, netherite, no armor, copy my gear.
- New menu look: black and charcoal surfaces with one crimson accent on a 4 px grid, a rail with two groups, section
  headers, module cards, larger setting rows, smoother hover and page fades. The quick panel and HUD editor use the
  same style.
- Style Library is grouped by category, and the armor category has a button that opens the Resource Packs screen.
- Wings flap once when the style changes, and when summoned with the reveal off.
- Smoke test now walks every tier in every mode and checks the countdown, name tag, gear, reset round and Nobody dies.

### Changed
- The practice bot page is split into opponent, techniques, tuning, round and your-kit sections.
- Settings moved from `botLevel` to `botTier`; an old `botLevel` is migrated (0, 3, 6, 9) on first load.
- README now documents the practice bot instead of the old zombie bot.

### Fixed
- Wings stay on the back while gliding (feather root gap and wing beat).
- Bot damage no longer ignores the world difficulty, and the shield is disabled by an axe as it is for a player.
- Crystal bot: the fuse is no longer lost when the bot is eating or leaping, and crystal damage counts in the round stats.
- Nobody dies no longer stops void damage or /kill, and the bot's totems are restored when you respawn.
- Reset round says so when there is no bot, and Remove bots (or leaving the world) forgets the setup so Reset round
  cannot bring it back.
- The practice bot is removed as soon as a second player is on the world.
- Nobody dies decides "fatal" after armour, so heavy hits such as crystals are no longer cancelled whole, and totems
  still pop.
- The round counter no longer advances twice when you and the bot die together, and the countdown now ends in "Fight!".
- On a small screen the menu and the quick panel no longer run past the edges, and long menu notes wrap.
- Respawning or travelling far from the bot no longer counts as beating it; the bot comes to you instead.

### Removed
- Built-in armor textures (licence does not allow redistribution). The texture system stays, and the README lists an
  optional MIT armour pack.

## 1.3.0-beta (unreleased)

Not yet tested in game.

### Changed
- Motion blur now blends frames with a shader. The previous version only drew white lines on the screen.
- Practice bot is a player-model mannequin driven on your singleplayer server, no longer a zombie. It needs no cheats
  and works on Peaceful. Bot gear, bot health and player kit can be chosen.
- Flap amplitude reduced for reveal, takeoff and mid-air flaps.

### Fixed
- Dark patches on flapping wings (two lit faces z-fighting).
- Duplicate outline around the wings (the glow copy was 10% larger than the wing).
- Play-time file written on the game thread once a minute.

## 1.2.0-beta (unreleased)

Not yet compiled against Minecraft or tested in game.

### Added
- F10 opens the menu and F10 + 1 opens a new quick panel. Right Ctrl still opens the menu.
- Quick panel with every module switch, module descriptions and common actions.
- Wing takeoff plays automatically when gliding starts (can be switched off).
- Practice modes: Sword, Axe, Mace, Spear + Mace, Crystal, with a kit command and a standing-target option.
- HUD editor: hover names, right-click show/hide, scroll to resize, Done button.
- Camera sequence presets and a cross-fade when switching shots.
- `tools/SelfCheck.java` inside the source archive for the Minecraft-free logic.

### Changed
- Wings appear only while an elytra (or other glider item) is worn. The "Needs an elytra" switch was removed.
- Default theme and accent are black and crimson. Saved settings that used the first theme or accent show the new
  colours; the old purple accent is now "Aurora" at the end of the list.

### Fixed
- Wings mixing with water when floating above the surface (the wing surfaces did not write depth).
- Wings not following the body pose; particles continuing after the wings were dismissed.
- Zoom staying toggled after switching to hold mode; zoom also changing the hand's field of view.
- Custom crosshair showing outside first person and removing the attack-cooldown indicator.
- Kill effect firing for targets that left without dying, or carrying over between worlds.
- Today's play time not rolling over at midnight.
- HUD boxes ending up off screen after the window shrinks.
- Settings not saved when a screen was replaced instead of closed; config writes are now atomic.
- Camera not restoring cleanly after a world change or a perspective change.
- Practice bot being summoned on Peaceful, where it vanished at once.

## Repository setup

- Initial public repository organization.
- Added project overview and build documentation.
- Added contribution and issue-reporting guidance.
- Automated build workflow is configured in GitHub Actions.

> This changelog describes repository-level documentation and automation. It does not claim that the mod has passed in-game testing.
