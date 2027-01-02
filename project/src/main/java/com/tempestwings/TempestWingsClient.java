package com.tempestwings;

import java.util.List;

import org.slf4j.LoggerFactory;
import org.lwjgl.glfw.GLFW;

import com.tempestwings.update.UpdateService;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;

/**
 * TEMPEST CLIENT (client-side only, needs nothing but Fabric API).
 *
 * <p>F10 (or Right Ctrl) = menu, F10 + 1 = studio menu, R = summon / dismiss the wings (they burst out of your back),
 * V = next style, G = replay the reveal. Keys can be changed in the menu (Settings page) or in vanilla Controls.
 */
public class TempestWingsClient implements ClientModInitializer {
    private static int hookWait;
    public static final String MOD_ID = "tempestwings";

    private static KeyBinding guiKey;
    private static KeyBinding menuKey;
    private static final MenuChord CHORD = new MenuChord();
    private static KeyBinding wingsKey;
    private static KeyBinding cycleKey;
    private static KeyBinding revealKey;
    private static KeyBinding takeoffKey;
    private static KeyBinding orbitKey;
    private static KeyBinding sequenceKey;
    private static KeyBinding lowAngleKey;
    private static KeyBinding zoomKey;
    private static KeyBinding recordKey;

    /** The rebindable keys, in the order the menu lists them. */
    public static List<KeyBinding> keys() {
        return List.of(wingsKey, menuKey, guiKey, cycleKey, revealKey, takeoffKey, orbitKey, sequenceKey, lowAngleKey, zoomKey,
                recordKey);
    }

    /** Either key that opens (and, while a menu is open, closes) the interface. */
    public static boolean isMenuKey(KeyInput input) {
        return menuKey.matchesKey(input) || guiKey.matchesKey(input);
    }

    private static net.minecraft.client.world.ClientWorld lastWorld;

    @Override
    public void onInitializeClient() {
        WingConfig.load();
        UpdateService.get().init();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> UpdateService.get().onStopping());
        TexturePacks.registerAll();
        PvpBot.init();
        Coach.init();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        wingsKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.wings", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, category));
        guiKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.gui", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_CONTROL, category));
        cycleKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.cycle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, category));
        revealKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.reveal", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, category));

        takeoffKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.takeoff", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, category));
        orbitKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.orbit", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F6, category));
        sequenceKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.sequence", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F7, category));
        lowAngleKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.lowangle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8, category));

        zoomKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.zoom", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z, category));

        recordKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.record", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F9, category));

        menuKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.tempestwings.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F10, category));

        PlayStats.load();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> PlayStats.save());
        ClientLifecycleEvents.CLIENT_STOPPING.register(Recorder::shutdown);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> Recorder.stop(client)));
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient()) {
                VisualFx.onAttack(entity);
            }
            return ActionResult.PASS;
        });

        // START of tick: this runs before vanilla handles the hotbar keys, so F10 + 1 does not also switch slots
        ClientTickEvents.START_CLIENT_TICK.register(TempestWingsClient::menuChord);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // Update checks run at the title screen only (once per session, then once per 24 hours).
            UpdateService.get().tick(client);
            // report once a hook that should have run by now: with defaultRequire 0 it would otherwise fail quietly
            if (client.world != null && client.currentScreen == null && ++hookWait == 200
                    && !MixinProof.silent(true).isEmpty()) {
                LoggerFactory.getLogger("tempestclient").warn("Game hooks that never ran (features inactive): {}",
                        MixinProof.silent(true));
            }
            // wing state is keyed by entity id, and ids repeat in the next world: never carry it over
            if (client.world != lastWorld) {
                lastWorld = client.world;
                WingAnimator.INSTANCE.clear();
            }
            while (guiKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new WingsScreen());
                }
            }
            while (wingsKey.wasPressed()) {
                setWings(client, !WingConfig.wingsActive);
            }
            while (revealKey.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    if (!WingConfig.wingsActive) {
                        setWings(client, true);
                    } else {
                        WingAnimator.INSTANCE.trigger(client.player.getId());
                    }
                }
            }
            while (takeoffKey.wasPressed()) {
                if (client.player != null && client.currentScreen == null && WingConfig.wingsActive) {
                    WingAnimator.INSTANCE.takeoff(client.player.getId());
                }
            }
            while (orbitKey.wasPressed()) {
                CinematicCamera.toggle(client, CinematicCamera.Mode.ORBIT);
            }
            while (sequenceKey.wasPressed()) {
                CinematicCamera.toggle(client, CinematicCamera.Mode.SEQUENCE);
            }
            while (lowAngleKey.wasPressed()) {
                CinematicCamera.toggleLowAngle(client);
            }
            while (cycleKey.wasPressed()) {
                switchStyle(client, WingConfig.style.next());
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("Wings: " + WingConfig.style.displayName), true);
                }
            }
            while (recordKey.wasPressed()) {
                Recorder.toggle(client);
            }
            Fx.newTick();
            WingParticles.tick(client);
            CinematicCamera.tick(client);
            VisualFx.tick(client);
            Zoom.tick(client, zoomKey);
            WorldFx.tick(client);
            SkyFx.tick(client);
            PlayStats.tick();
        });

        HudElementRegistry.addLast(Identifier.of(MOD_ID, "info_boxes"), (context, tickCounter) -> {
            HudOverlay.render(context);
            Coach.render(context);
            Recorder.badge(context);
        });
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (context, tickCounter) -> {
            if (CrosshairHud.active()) {
                CrosshairHud.render(context);
            } else {
                original.render(context, tickCounter);
            }
        });

        // add our wings layer to every player renderer (normal + slim arms); it only ever draws for you
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, entityRenderer, helper, context) -> {
            if (entityRenderer instanceof PlayerEntityRenderer<?> playerRenderer) {
                helper.register(new WingsFeatureRenderer(playerRenderer));
            }
        });
    }

    private static void menuChord(MinecraftClient client) {
        boolean pressed = false;
        while (menuKey.wasPressed()) {
            pressed = true;
        }
        boolean held = menuKey.isPressed();
        boolean one = false;
        // only take the 1 key while a chord is really in progress, so a stale "held" state cannot swallow slot 1
        if (client.currentScreen == null && (pressed || CHORD.armed())) {
            one = InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_KEY_1);
            while (client.options.hotbarKeys[0].wasPressed()) {
                one = true;
            }
        }
        switch (CHORD.step(pressed, held, one, client.currentScreen != null)) {
            case PRIMARY -> client.setScreen(new WingsScreen());
            case ALTERNATE -> client.setScreen(new QuickPanelScreen());
            default -> {
            }
        }
    }

    /** Changes the wing style; wings that are out answer with a flap (the animator drops it otherwise). */
    public static void switchStyle(MinecraftClient client, WingStyle style) {
        if (style == WingConfig.style) {
            return;
        }
        WingConfig.style = style;
        WingConfig.save();
        if (client.player != null) {
            WingAnimator.INSTANCE.takeoff(client.player.getId());
        }
    }

    /** Summons or dismisses the wings (the reveal plays when they come out, or one flap with the reveal off). */
    public static void setWings(MinecraftClient client, boolean on) {
        if (client.player == null) {
            return;
        }
        WingConfig.wingsActive = on;
        boolean elytra = WingVisibility.localHasElytra();
        if (on && elytra) {
            if (WingConfig.reveal) {
                WingAnimator.INSTANCE.trigger(client.player.getId());
            } else {
                WingAnimator.INSTANCE.takeoff(client.player.getId());
            }
        }
        String message = !on ? "Wings dismissed" : elytra ? "Wings summoned" : "Wings ready: put on an elytra";
        client.player.sendMessage(Text.literal(message), true);
    }
}
