# Visual system: feature matrix (1.8.0-beta)

**This is not yet the audit against the master prompt.** The specification file was not available when this was
written, so its sections and 25 acceptance tests are not checked off here. Nothing below has been tried by a person or
on a phone.

"CI check" means a named check in the client smoke test or `tools/SelfCheck.java`. "Screenshot only" means the CI run
captured it but nothing asserts on it.

| Feature | Status | Evidence |
|---|---|---|
| Six theme presets | Implemented | CI check (SelfCheck: storage round trip) |
| Theme maker (save, duplicate, rename, delete, reload) | Implemented | CI check |
| Typed hex code, colour swatches | Implemented | CI check |
| Studio menu (F10 + 1) | Implemented | CI check (section folding, swipe) |
| Menu materials | Implemented | CI check (each renders distinctly; animated one redraws) |
| Material effects (fringes, glitch, pixelate, rainbow, wave) | Implemented, menu materials only | Screenshot only |
| Custom block outline | Implemented | CI check |
| Particle aura | Implemented | CI check |
| HUD editor: move, resize, marquee, align, undo | Implemented | CI check |
| HUD editor: snap and grid, distribute | Implemented | CI check (SelfCheck: arithmetic only) |
| HUD editor: layers, lock, copy style | Implemented | No check |
| Saved and built-in layouts | Implemented | CI check (saved); built-in: screenshot only |
| Twenty HUD widgets | Implemented | Screenshot only for most |
| Keystrokes widget and themes | Implemented | Screenshot only |
| Kawase blur | Unsupported: the menu uses the game's blur | |
| Post effects on the game view | Not done: effects apply to menu materials only | |
| TPS widget | Unsupported: not available to the client | |
| Separate widget width and height | Not done: widgets scale uniformly | |
| Context menu on touch | Not done: right-click only; the Edit panel has the same actions | |
