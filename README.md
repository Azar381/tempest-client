# TEMPEST CLIENT

**A client-side Fabric mod for Minecraft 1.21.11.**

TEMPEST CLIENT is a modular Minecraft client project focused on visual customization, cinematic camera tools, HUD utilities, and PvP practice features.

> **Status: Development / Testing**
>
> This repository has not yet been independently verified through in-game testing. Features and compatibility should be treated as work in progress until confirmed in a release.

## Project overview

The project currently includes code areas for:

- **Wings and animation** — wing configuration, animation, and a dedicated screen.
- **Cinematic camera** — camera paths and cinematic camera controls.
- **HUD customization** — twenty widgets, an editor with saved layouts, and a Keystrokes widget.
- **Themes and menu visuals** — presets, theme maker, menu materials and effects, block outline, particle aura.
- **Updates** — signed update checks and verified downloads from GitHub Releases ([details](project/UPDATES.md)).
- **PvP practice** — practice bot, six training exercises and training statistics.
- **Visual effects** — crosshair, zoom, world effects, and visual FX.
- **Recording** — silent Motion JPEG AVI, written by the mod.
- **Statistics and modules** — play statistics and module organization.
- **Built-in resource packs** — bundled visual resources.

The list above reflects components checked by the repository's build workflow; it is not a claim that every feature is complete or tested in-game.

## Controls

| Default | Action |
|---|---|
| F10 | Open the menu (on release) |
| F10 + 1 | Open the studio menu |
| Right Ctrl | Open the menu |
| R / V / G / B | Summon wings / next style / reveal / takeoff |
| F6 / F7 / F8 | Camera orbit / sequence / low angle |
| Z | Zoom |
| F9 | Recording start / stop |

Wings show only while you wear an elytra. The full feature description, known limitations and a manual test checklist
are in [`project/README.md`](project/README.md).

## PvP practice bot

The practice bot is for **private practice**. It is a player-model mannequin spawned by the server: your own
integrated server in singleplayer, or a dedicated server that also has this mod installed (operators only). It uses
real player gear, health, knockback and totems, and it needs no cheats. It does not bypass any anti-cheat and cannot be
summoned on a server that does not have the mod.

Open it from the menu: **Combat**. Exercises and statistics are on the **Training** page.

**Tiers.** LT5, HT5, LT4, HT4, LT3, HT3, LT2, HT2, LT1, HT1, weakest first. A harder tier reacts sooner, aims faster,
lands more hits, uses more technique and spaces better. Tiers do **not** get bonus damage or health: the fight stays
fair, only the skill changes. The ladder names come from the community tier list (mctiers.gg); the per-tier numbers
are our own tuning, because no public source gives them.

**Modes.** Sword, Axe + Shield, Mace, Spear + Mace, Crystal, Elytra + Mace, Minecart, NethPot. The mode sets the kit
the bot wears and holds, and how it fights:

- Sword: sword, shield, golden apples, strafes and critical hits.
- Axe + Shield: axe plus shield, breaks your raised shield, steps out between hits.
- Mace: leaps and smashes on the way down.
- Spear + Mace: charges from range with the spear, then leaps with the mace. Rushed point blank, it swings the mace.
- Crystal: places obsidian and a crystal, then detonates it. It reuses the obsidian while you stay next to it.
- Elytra + Mace: really glides on firework rockets, folds its wings above you and smashes with the mace.
- Minecart: fights with the sword and lays a rail and TNT cart beside you, which it detonates after a short fuse.
  The blast hurts only you and breaks no blocks.
- NethPot: fights with the sword and breaks a healing potion at its own feet when hurt (8 to 20 potions by tier).

**Techniques.** Per-tier chances for critical hits, strafing, shield use (with a reaction delay), W-tap knockback,
jump reset and golden apples. Harder tiers also break out of combos, wait out your shield and chain mace hits.

**Gear.** Mode kit, Iron, Diamond, Netherite, No armor, a saved kit, or Copy my gear (your armour, off hand and held
weapon are copied once, at summon).

**Round.** The bot counts down 3 seconds, then fights. Its name tag shows tier, mode and health, and the action bar
shows round, health, hits and damage. **Reset round** starts the same fight again and keeps the round number.
**Nobody dies** stops either side from being finished: a fatal hit heals the bot to full, and a fatal hit on you leaves
you on 1 HP (half a heart). Armour is applied first and a held totem still pops. Each save counts one round and the
countdown starts again. **Auto reset on death** starts the next round by itself; with it off, the bot leaves after you
die until you press Reset round.

**Tuning.** Reach, reaction and speed use the tier's own numbers until you move the sliders. "Use tier values" puts
them back. Attack, shield, strafe, crits, W-tap, jump reset and golden apples each have a switch.

**Your kit.** Pick a kit under "Player kit" and press Give kit. The server runs vanilla `/clear` and `/item replace`
commands for you, and only if cheats or operator rights are on. It **replaces your whole inventory** (armour, off hand and everything
carried), so switching kits never leaves items of the old kit behind. Every kit has enchanted armour, weapons and
tools, a deliberate hotbar (weapon in slot 1, off hand holds the totem or shield) and full stacks of consumables.
The full contents and enchantments of the eight kits, and their sources, are in `project/README.md`. The bot gets the
armour, main hand and off hand of the same kit (a mannequin has no inventory, so the rest stays in your kit). Its
armour is enchanted (Protection IV), so it takes less damage than before.

Technique references: the Minecraft Wiki "Tutorials/Player versus Player" page. Spear numbers come from a third-party
guide; the spear is not a ranked tier mode.

## Custom totems

The menu page Textures starts with a **Custom totems** gallery: seven anime Totem of Undying designs (Ciel 1, Haimiya,
Alya, Kurumi 1, Female Rimuru, Kurumi 2, Ciel 2) plus a Vanilla card. Click a card to use that design; the big
preview shows the one you point at, or the one in use. The choice is saved and kept after a restart. It changes how
every Totem of Undying is drawn on your client (hand, inventory, dropped, worn, the pop on screen). The item is not
changed, so totem behaviour is the vanilla one and it works on servers that do not know the mod. The artwork is the
original pack's, unchanged, inside the JAR; no resource pack has to be enabled.

## Compatibility

| Component | Target |
|---|---|
| Minecraft | 1.21.11 |
| Mod loader | Fabric |
| Java | 21 |
| Build system | Gradle Wrapper |

Use a Minecraft installation and Fabric Loader version compatible with Minecraft 1.21.11. Required Fabric dependencies should be taken from the mod metadata included in the built JAR.

## Building from source

The reviewed source tree is in `project/`, and the GitHub Actions workflow builds that folder. `tempest-client-source.zip`
is kept as a fallback for forks that only have the archive.

### Requirements

- JDK 21
- Git
- Internet access for Gradle dependency resolution

### Local build

1. Clone this repository.
2. Open a terminal in `project/`.
3. Run the Gradle wrapper:

**Linux / macOS**
```bash
chmod +x ./gradlew
./gradlew --no-daemon clean build
```

**Windows**
```bat
gradlew.bat --no-daemon clean build
```

The resulting mod JAR should be in `build/libs/`. Choose the regular mod JAR, not a sources or development JAR.

## Automated builds

GitHub Actions runs the repository build workflow on pushes to `main` and matching `test/**` branches, and can also be started manually.

To download a successful build:

1. Open the repository's **Actions** tab.
2. Select a successful build run.
3. Find the **Artifacts** section.
4. Download `tempest-client-jar`.

Artifacts are temporary CI outputs, not stable releases. Use a tagged GitHub Release for versioned distribution once a build has been tested.

## Testing status

The project is still awaiting hands-on testing. Before treating a build as stable, verify:

- The mod loads with the intended Minecraft and Fabric versions.
- The game reaches the title screen without errors.
- Each implemented feature works in a test world.
- Keybinds, configuration, HUD screens, and camera controls behave as expected.
- No unexpected conflicts occur with other installed mods.

Please include the Minecraft version, Fabric Loader version, steps to reproduce, and relevant logs when reporting a problem.

## Screenshots

Screenshots and short demonstrations will be added after the first round of in-game testing.

## Bug reports and feature requests

Please use the repository's issue templates. Include clear reproduction steps and logs for bugs. Feature requests should explain the intended behavior and use case.

## Project notes

- The Fabric metadata currently uses the internal mod ID `tempestwings`. This is retained intentionally by the current build validation.
- `project/` is the source of truth. `tempest-client-source.zip` is a copy of it (plus the workflow and smoke test), used only as a fallback.
- A successful CI build confirms compilation and the checks defined in the workflow; it does **not** replace in-game testing.

---

**TEMPEST — Beyond Ordinary.**
