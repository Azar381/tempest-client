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
- **HUD customization** — overlay and HUD editing components.
- **PvP practice** — PvP bot and command components.
- **Visual effects** — crosshair, zoom, world effects, and visual FX.
- **Statistics and modules** — play statistics and module organization.
- **Built-in resource packs** — bundled visual resources.

The list above reflects components checked by the repository's build workflow; it is not a claim that every feature is complete or tested in-game.

## Controls

| Default | Action |
|---|---|
| F10 | Open the menu (on release) |
| F10 + 1 | Open the quick panel |
| Right Ctrl | Open the menu |
| R / V / G / B | Summon wings / next style / reveal / takeoff |
| F6 / F7 / F8 | Camera orbit / sequence / low angle |
| Z | Zoom |

Wings show only while you wear an elytra. The full feature description, known limitations and a manual test checklist
are in the `README.md` inside `tempest-client-source.zip`.

## Compatibility

| Component | Target |
|---|---|
| Minecraft | 1.21.11 |
| Mod loader | Fabric |
| Java | 21 |
| Build system | Gradle Wrapper |

Use a Minecraft installation and Fabric Loader version compatible with Minecraft 1.21.11. Required Fabric dependencies should be taken from the mod metadata included in the built JAR.

## Building from source

The repository stores the project source in `tempest-client-source.zip`. The GitHub Actions workflow extracts it and builds the project.

### Requirements

- JDK 21
- Git
- Internet access for Gradle dependency resolution

### Local build

1. Clone this repository.
2. Extract `tempest-client-source.zip` into the repository root.
3. Open a terminal in the extracted project directory.
4. Run the Gradle wrapper:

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
- The source archive is the current source-of-truth for the Gradle project. Keep it synchronized with the workflow's expected archive layout.
- A successful CI build confirms compilation and the checks defined in the workflow; it does **not** replace in-game testing.

---

**TEMPEST — Beyond Ordinary.**
