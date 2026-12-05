# Changelog

Notable project changes are documented here.

The project has not yet published a verified stable release.

## 1.3.0-beta (unreleased)

Checked by an automated run in a real client on a CI virtual display; not yet tested by hand.

### Changed
- Motion blur now blends frames with a shader. The previous version only drew white lines on the screen.
- Practice bot is a player-model mannequin driven on your singleplayer server, no longer a zombie. It needs no cheats
  and works on Peaceful. Bot gear, bot health and player kit can be chosen.
- Flap amplitude reduced for reveal, takeoff and mid-air flaps.

### Fixed
- Dark patches on flapping wings (two lit faces z-fighting).
- Duplicate outline around the wings (the glow copy was 10% larger than the wing).
- Play-time file written on the game thread once a minute.
- Menu button labels unreadable on dark accents; two clipped notes on the Combat page; "NPC" label on the bot.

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
