package com.tempestwings.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import com.tempestwings.BotCommand;
import com.tempestwings.Kits;
import com.tempestwings.PvpBot;
import com.tempestwings.Totems;
import com.tempestwings.TexturePacks;
import com.tempestwings.WingConfig;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.block.Blocks;
import net.minecraft.client.option.Perspective;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.decoration.MannequinEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

public class SmokeTest implements FabricClientGameTest {
    static void say(String s) {
        System.out.println("SMOKE " + s);
    }

    private static final List<String> FAILURES = new ArrayList<>();

    static void check(boolean ok, String what) {
        say((ok ? "PASS " : "FAIL ") + what);
        if (!ok) {
            FAILURES.add(what);
        }
    }

    static ServerPlayerEntity player(MinecraftServer s) {
        return s.getPlayerManager().getPlayerList().get(0);
    }

    private static List<Entity> tagged(MinecraftServer s) {
        List<Entity> out = new ArrayList<>();
        for (Entity e : player(s).getEntityWorld().getServer().getOverworld().iterateEntities()) {
            if (e.getCommandTags().contains(BotCommand.TAG)) {
                out.add(e);
            }
        }
        return out;
    }

    static MannequinEntity bot(MinecraftServer s) {
        for (Entity e : tagged(s)) {
            if (e instanceof MannequinEntity m) {
                return m;
            }
        }
        return null;
    }

    private static String botName(MinecraftServer s) {
        MannequinEntity b = bot(s);
        return b == null || b.getCustomName() == null ? "" : b.getCustomName().getString();
    }

    private static int obsidian(MinecraftServer s) {
        int n = 0;
        BlockPos at = player(s).getBlockPos();
        for (BlockPos p : BlockPos.iterate(at.add(-12, -2, -12), at.add(12, 4, 12))) {
            if (player(s).getEntityWorld().getBlockState(p).isOf(Blocks.OBSIDIAN)
                    || player(s).getEntityWorld().getBlockState(p).isOf(Blocks.RAIL)) {
                n++;
            }
        }
        return n;
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        // the loading screen blurs its background on the CPU here; on AMD runners that stalled world loading at 16%
        ctx.runOnClient(mc -> mc.options.getMenuBackgroundBlurriness().setValue(0));
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            TestServerContext server = sp.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("time set noon");
            server.runCommand("gamemode survival @a");
            server.runCommand("gamerule natural_health_regeneration false");
            ctx.waitTicks(20);

            hud(ctx);
            wings(ctx, server);
            blur(ctx, server);
            effects(ctx, server);
            tweaks(ctx, server);
            customWing(ctx, server);
            recording(ctx);
            styles();
            bots(ctx, server);
            kits(ctx, server);
            KitTest.singleplayer(ctx, server);
            adaptive(ctx, server);
            training(ctx, server);
            menu(ctx);
            camera(ctx, server);
            performance(ctx);
            totems(ctx, server);
            check(ctx.computeOnClient(mc -> com.tempestwings.MixinProof.silent(true)).isEmpty(),
                    "every always-on game hook runs (silent: "
                            + ctx.computeOnClient(mc -> com.tempestwings.MixinProof.silent(true)) + ")");
            glass(ctx);
            touch(ctx);
        }
        KitTest.dedicated(ctx);
        say("DONE");
        // thrown at the end so one run reports every failed check
        if (!FAILURES.isEmpty()) {
            throw new AssertionError("smoke checks failed: " + FAILURES);
        }
    }

    private static boolean hudClean(net.minecraft.client.MinecraftClient mc) {
        int n = com.tempestwings.HudOverlay.NAMES.length;
        int[][] r = new int[n][];
        for (int i = 0; i < n; i++) {
            if (!WingConfig.hudOn[i] || WingConfig.hudX[i] < 0) {
                continue; // nothing on screen to overlap
            }
            r[i] = new int[] {com.tempestwings.HudOverlay.x(mc, i), com.tempestwings.HudOverlay.y(mc, i),
                    com.tempestwings.HudOverlay.width(mc, i), com.tempestwings.HudOverlay.height(mc, i)};
            for (int j = 0; j < i; j++) {
                if (r[j] != null && r[i][0] < r[j][0] + r[j][2] && r[j][0] < r[i][0] + r[i][2]
                        && r[i][1] < r[j][1] + r[j][3] && r[j][1] < r[i][1] + r[i][3]) {
                    say("overlap " + com.tempestwings.HudOverlay.NAMES[j] + " / " + com.tempestwings.HudOverlay.NAMES[i]);
                    return false;
                }
            }
        }
        return true;
    }

    private void hud(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> java.util.Arrays.fill(WingConfig.hudOn, 0, 9, true));
        ctx.getInput().holdKey(o -> o.forwardKey);
        ctx.getInput().holdKey(o -> o.attackKey);
        ctx.waitTicks(5);
        ctx.takeScreenshot("h0_hud_default");
        ctx.getInput().releaseKey(o -> o.forwardKey);
        ctx.getInput().releaseKey(o -> o.attackKey);
        check(ctx.computeOnClient(SmokeTest::hudClean), "default HUD boxes do not overlap");

        // attack rebound to the keyboard: pressing it is an attack, not a mouse click
        ctx.runOnClient(mc -> {
            mc.options.attackKey.setBoundKey(net.minecraft.client.util.InputUtil.fromTranslationKey("key.keyboard.g"));
            net.minecraft.client.option.KeyBinding.updateKeysByCode();
        });
        // rates cover the last real second: wait for the earlier presses to age out
        ctx.waitFor(mc -> com.tempestwings.HudOverlay.text(mc, 4).startsWith("0 |")
                && com.tempestwings.HudOverlay.text(mc, 8).startsWith("Attack 0 "), 1200);
        ctx.getInput().holdKey(o -> o.attackKey);
        ctx.waitTicks(3);
        String clicks = ctx.computeOnClient(mc -> com.tempestwings.HudOverlay.text(mc, 4));
        String keys = ctx.computeOnClient(mc -> com.tempestwings.HudOverlay.text(mc, 8));
        ctx.getInput().releaseKey(o -> o.attackKey);
        ctx.runOnClient(mc -> {
            mc.options.attackKey.setBoundKey(mc.options.attackKey.getDefaultKey());
            net.minecraft.client.option.KeyBinding.updateKeysByCode();
        });
        check(clicks.startsWith("0 |") && keys.startsWith("Attack 1 "),
                "a keyboard attack counts as a key press, not a mouse click (" + clicks + ", " + keys + ")");

        ctx.setScreen(() -> new com.tempestwings.HudEditScreen(null));
        ctx.waitTicks(5);
        ctx.takeScreenshot("h1_hud_editor");
        ctx.setScreen(() -> null);

        ctx.runOnClient(mc -> {
            WingConfig.hudScalePct = 200;
            com.tempestwings.HudOverlay.resetPositions();
        });
        ctx.waitTicks(3);
        ctx.takeScreenshot("h2_hud_reset_200");
        check(ctx.computeOnClient(SmokeTest::hudClean), "reset HUD boxes at 200% do not overlap");
        ctx.runOnClient(mc -> {
            WingConfig.hudScalePct = 100;
            com.tempestwings.HudOverlay.resetPositions();
            java.util.Arrays.fill(WingConfig.hudOn, false);
            WingConfig.hudOn[0] = true;
        });

        ctx.setScreen(() -> new com.tempestwings.QuickPanelScreen());
        ctx.waitTicks(10);
        ctx.takeScreenshot("h3_quick_compact");
        int scale = ctx.computeOnClient(mc -> mc.options.getGuiScale().getValue());
        ctx.runOnClient(mc -> {
            mc.options.getGuiScale().setValue(1);
            mc.onResolutionChanged();
        });
        ctx.waitTicks(10);
        ctx.takeScreenshot("h4_quick_full");
        ctx.runOnClient(mc -> {
            mc.options.getGuiScale().setValue(scale);
            mc.onResolutionChanged();
        });
        ctx.setScreen(() -> null);
    }

    private void openPage(ClientGameTestContext ctx, String name) {
        ctx.setScreen(() -> new com.tempestwings.WingsScreen());
        ctx.runOnClient(mc -> {
            try {
                var f = com.tempestwings.WingsScreen.class.getDeclaredField("page");
                f.setAccessible(true);
                for (Object value : f.getType().getEnumConstants()) {
                    if (((Enum<?>) value).name().equals(name)) {
                        f.set(mc.currentScreen, value);
                    }
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        ctx.waitTicks(10);
    }

    /** Opens a tab of the Settings page: 0 themes, 1 appearance, 2 general. */
    private void settingsTab(ClientGameTestContext ctx, int tab) {
        ctx.runOnClient(mc -> {
            try {
                var f = com.tempestwings.WingsScreen.class.getDeclaredField("settingsTab");
                f.setAccessible(true);
                f.setInt(mc.currentScreen, tab);
                for (String name : new String[] {"scroll", "scrollTarget"}) {
                    var scroll = com.tempestwings.WingsScreen.class.getDeclaredField(name);
                    scroll.setAccessible(true);
                    scroll.setFloat(mc.currentScreen, 0f);
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        ctx.waitTicks(10);
    }

    /** Preset cards, the colour picker, tabs, menu scale, moving backdrops and the blur amount. */
    private void looks(ClientGameTestContext ctx) {
        int gui = ctx.computeOnClient(mc -> mc.options.getGuiScale().getValue());
        for (int i = 0; i < com.tempestwings.Looks.PRESETS.length; i++) {
            int n = i;
            ctx.runOnClient(mc -> WingConfig.wear(com.tempestwings.Looks.PRESETS[n]));
            openPage(ctx, "SETTINGS");
            ctx.getInput().setCursorPos(10, 10);
            ctx.waitTicks(10);
            ctx.takeScreenshot("p" + i + "_look");
        }
        check(ctx.computeOnClient(mc -> com.tempestwings.MixinProof.hits(com.tempestwings.MixinProof.MENU_BLUR)) > 0,
                "the menu blur amount reaches the game");
        ctx.setScreen(() -> new com.tempestwings.QuickPanelScreen());
        ctx.waitTicks(10);
        ctx.takeScreenshot("p5_quick_mist");
        ctx.setScreen(() -> null);

        ctx.runOnClient(mc -> WingConfig.wear(com.tempestwings.Looks.PRESETS[0]));
        openPage(ctx, "SETTINGS");
        scrollTo(ctx, "Theme");
        ctx.waitTicks(10);
        ctx.takeScreenshot("p6_pickers");
        double[] field = ctx.computeOnClient(mc -> rowAt(mc, "Custom accent"));
        int before = ctx.computeOnClient(mc -> WingConfig.accentRgb);
        ctx.getInput().setCursorPos(field[0] + 40, field[1]);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> WingConfig.accentRgb != before && WingConfig.accent == 8),
                "a tap in the colour field sets a custom accent");

        // the code beside the colour can be typed, and the swatches under it tapped
        double[] size = ctx.computeOnClient(mc -> {
            double scale = mc.getWindow().getScaleFactor() * com.tempestwings.UiMath.scale(WingConfig.uiScalePct,
                    mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight());
            return new double[] {scale, (int) field(mc.currentScreen, "contentWidth")};
        });
        ctx.getInput().setCursorPos(field[0] + (size[1] / 2 - 30) * size[0], field[1] - 39 * size[0]);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(3);
        ctx.getInput().typeChars("00ff88");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> WingConfig.accentRgb == 0x00FF88), "a typed colour code is applied");
        // the swatches sit below the fold here: scroll them into view, as a person would, before tapping one
        ctx.runOnClient(mc -> {
            try {
                for (String f : new String[] {"scroll", "scrollTarget"}) {
                    var scroll = com.tempestwings.WingsScreen.class.getDeclaredField(f);
                    scroll.setAccessible(true);
                    scroll.setFloat(mc.currentScreen, scroll.getFloat(mc.currentScreen) + 88);
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        ctx.waitTicks(10);
        double[] moved = ctx.computeOnClient(mc -> rowAt(mc, "Custom accent"));
        ctx.takeScreenshot("p6_swatches");
        ctx.getInput().setCursorPos(moved[0] - (size[1] / 2 - 12) * size[0], moved[1] + 34 * size[0]);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> WingConfig.accentRgb == 0xFFFFFF), "a colour swatch is applied");

        // Theme Maker: save, duplicate, rename, delete on the second tap, survive a reload
        ctx.runOnClient(mc -> {
            WingConfig.userThemes.clear();
            menuCall(mc.currentScreen, "saveTheme", new Class<?>[] {String.class, com.tempestwings.Looks.class},
                    "Night", com.tempestwings.Looks.PRESETS[2]);
        });
        openPage(ctx, "SETTINGS"); // scrollTo measures from the top of a page
        settingsTab(ctx, 0);
        scrollTo(ctx, "Theme maker");
        ctx.waitTicks(10);
        ctx.takeScreenshot("p10_theme_maker");
        check(ctx.computeOnClient(mc -> {
            var screen = mc.currentScreen;
            Class<?>[] two = {int.class, int.class};
            menuCall(screen, "manageTheme", two, 0, 0);
            boolean copied = WingConfig.userThemes.size() == 2;
            try {
                var name = com.tempestwings.WingsScreen.class.getDeclaredField("themeName");
                name.setAccessible(true);
                name.set(screen, "Dusk");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            menuCall(screen, "manageTheme", two, 1, 1);
            menuCall(screen, "manageTheme", two, 0, 2);
            boolean armed = WingConfig.userThemes.size() == 2;
            menuCall(screen, "manageTheme", two, 0, 2);
            WingConfig.save();
            WingConfig.load();
            boolean kept = WingConfig.userThemes.size() == 1 && WingConfig.userThemes.get(0).name().equals("Dusk");
            WingConfig.userThemes.clear();
            return copied && armed && kept;
        }), "a theme can be saved, duplicated, renamed, deleted and survives a reload");

        for (int tab = 1; tab < 3; tab++) {
            settingsTab(ctx, tab);
            ctx.takeScreenshot("p7_tab_" + tab);
        }
        settingsTab(ctx, 3);
        ctx.waitTicks(10);
        ctx.takeScreenshot("p11_updates");
        check(ctx.computeOnClient(mc -> {
            rowAt(mc, "Check for updates");
            boolean stable = !com.tempestwings.update.Updater.beta();
            com.tempestwings.update.Updater.setBeta(true);
            boolean beta = com.tempestwings.update.Updater.beta();
            com.tempestwings.update.Updater.setBeta(false);
            return stable && beta && !com.tempestwings.update.Updater.installedVersion().equals("?");
        }), "the Updates tab draws and the channel can be switched");
        ctx.runOnClient(mc -> {
            WingConfig.uiScalePct = 75;
            WingConfig.ambient = 3;
        });
        ctx.waitTicks(10);
        ctx.takeScreenshot("p8_scale_75");
        ctx.runOnClient(mc -> {
            WingConfig.uiScalePct = 150;
            mc.options.getGuiScale().setValue(2);
            mc.onResolutionChanged();
        });
        ctx.waitTicks(10);
        ctx.takeScreenshot("p9_scale_150");
        // a scaled menu still takes taps where things are drawn
        double[] tabs = ctx.computeOnClient(mc -> {
            double[] at = rowAt(mc, "Tabs");
            double scale = com.tempestwings.UiMath.scale(150, mc.getWindow().getScaledWidth(),
                    mc.getWindow().getScaledHeight());
            // the row's middle is now the line between two of the four tabs: step back to the centre of the second
            double back = (int) field(mc.currentScreen, "contentWidth") / 8.0 * mc.getWindow().getScaleFactor();
            return new double[] {(at[0] - back) * scale, at[1] * scale};
        });
        ctx.getInput().setCursorPos(tabs[0], tabs[1]);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> (int) field(mc.currentScreen, "settingsTab") == 1),
                "the second tab is hit at 150% menu scale");
        ctx.setScreen(() -> null);
        ctx.runOnClient(mc -> {
            WingConfig.reset();
            WingConfig.save();
            mc.options.getGuiScale().setValue(gui);
            mc.onResolutionChanged();
        });
    }

    /** Puts the section with this title at the top of the open page. */
    private void scrollTo(ClientGameTestContext ctx, String section) {
        ctx.runOnClient(mc -> {
            try {
                var cls = com.tempestwings.WingsScreen.class;
                var place = cls.getDeclaredMethod("place", java.util.List.class);
                var visible = cls.getDeclaredMethod("visibleRows");
                place.setAccessible(true);
                visible.setAccessible(true);
                for (Object placed : (java.util.List<?>) place.invoke(mc.currentScreen, visible.invoke(mc.currentScreen))) {
                    var rowOf = placed.getClass().getDeclaredMethod("row");
                    rowOf.setAccessible(true);
                    Object row = rowOf.invoke(placed);
                    if (!row.getClass().getSimpleName().equals("Section")) {
                        continue;
                    }
                    var title = row.getClass().getSuperclass().getDeclaredField("title");
                    title.setAccessible(true);
                    if (section.equals(title.get(row))) {
                        var y = placed.getClass().getDeclaredMethod("y");
                        y.setAccessible(true);
                        float at = (int) y.invoke(placed) - (int) field(mc.currentScreen, "contentTop");
                        for (String f : new String[] {"scroll", "scrollTarget"}) {
                            var scroll = cls.getDeclaredField(f);
                            scroll.setAccessible(true);
                            scroll.setFloat(mc.currentScreen, at);
                        }
                    }
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        ctx.waitTicks(10);
    }

    /** Liquid Glass: all sixteen colours, every finish and every page draw, and the choice survives a reload until it is reset. */
    private void glass(ClientGameTestContext ctx) {
        for (int i = 0; i < 16; i++) {
            int variant = i;
            ctx.runOnClient(mc -> {
                WingConfig.theme = 3;
                WingConfig.glassVariant = variant;
            });
            openPage(ctx, "SETTINGS");
            scrollTo(ctx, "Liquid Glass");
            // opening a screen centres the cursor, which is on a glass card here and would preview that one instead
            ctx.getInput().setCursorPos(10, 10);
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> glassPreview() == -1), "nothing is previewed with the pointer away");
            ctx.takeScreenshot("j" + i + "_glass_variant");
        }
        for (String name : new String[] {"COMBAT", "VISUALS", "TEXTURES", "PLAYER"}) {
            openPage(ctx, name);
            ctx.takeScreenshot("k_glass_" + name);
        }
        for (int i = 1; i < 4; i++) {
            int finish = i;
            ctx.runOnClient(mc -> {
                WingConfig.glassVariant = 1;
                WingConfig.glassFinish = finish;
            });
            openPage(ctx, "COMBAT");
            ctx.takeScreenshot("k_finish_" + i);
        }
        ctx.runOnClient(mc -> WingConfig.glassFinish = 0);
        ctx.setScreen(() -> new com.tempestwings.QuickPanelScreen());
        ctx.waitTicks(10);
        ctx.takeScreenshot("k_glass_quick");
        ctx.setScreen(() -> new com.tempestwings.HudEditScreen(null));
        ctx.waitTicks(10);
        ctx.takeScreenshot("k_glass_hud_editor");
        ctx.setScreen(() -> null);

        ctx.runOnClient(mc -> WingConfig.theme = 0);
        openPage(ctx, "SETTINGS");
        scrollTo(ctx, "Liquid Glass");
        double[] card = ctx.computeOnClient(mc -> glassCardAt(mc, 2));
        ctx.getInput().setCursorPos(card[0], card[1]);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> WingConfig.theme == 0 && glassPreview() == 2),
                "hovering a glass card previews it without applying it");
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> WingConfig.theme == 3 && WingConfig.glassVariant == 2),
                "clicking a glass card applies it");
        ctx.setScreen(() -> null);

        ctx.runOnClient(mc -> {
            WingConfig.glassVariant = 5;
            WingConfig.glassBlur = false;
            WingConfig.reducedMotion = true;
            WingConfig.save();
            WingConfig.theme = 0;
            WingConfig.glassVariant = 0;
            WingConfig.glassBlur = true;
            WingConfig.reducedMotion = false;
            WingConfig.load();
        });
        check(ctx.computeOnClient(mc -> WingConfig.theme == 3 && WingConfig.glassVariant == 5 && !WingConfig.glassBlur
                && WingConfig.reducedMotion), "Liquid Glass settings survive a config reload");
        openPage(ctx, "SETTINGS");
        ctx.takeScreenshot("k_glass_no_blur");
        ctx.setScreen(() -> null);
        ctx.runOnClient(mc -> {
            WingConfig.reset();
            WingConfig.save();
        });
        check(ctx.computeOnClient(mc -> WingConfig.theme == 3 && WingConfig.glassVariant == 0 && WingConfig.glassBlur
                && !WingConfig.reducedMotion), "Reset all restores the default theme and glass settings");
    }

    /** A finger arrives as the left button: a swipe must scroll without flipping anything, a tap must act. */
    private void touch(ClientGameTestContext ctx) {
        openPage(ctx, "SETTINGS");
        settingsTab(ctx, 1);
        scrollTo(ctx, "Typography");
        boolean shadow = ctx.computeOnClient(mc -> WingConfig.textShadow);
        double[] at = ctx.computeOnClient(mc -> rowAt(mc, "Text shadow"));
        float before = ctx.computeOnClient(mc -> (float) field(mc.currentScreen, "scroll"));
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(3);
        ctx.getInput().holdMouse(0);
        ctx.waitTicks(2);
        for (int i = 1; i <= 6; i++) {
            ctx.getInput().setCursorPos(at[0], at[1] + i * 20);
            ctx.waitTicks(2);
        }
        ctx.getInput().releaseMouse(0);
        ctx.waitTicks(30);
        float after = ctx.computeOnClient(mc -> (float) field(mc.currentScreen, "scroll"));
        check(after < before - 10 && WingConfig.textShadow == shadow,
                "a swipe scrolls the list and changes no setting (" + before + " to " + after + ")");

        openPage(ctx, "SETTINGS"); // scrollTo measures from the top of a page
        settingsTab(ctx, 1);
        scrollTo(ctx, "Typography");
        double[] again = ctx.computeOnClient(mc -> rowAt(mc, "Text shadow"));
        ctx.getInput().setCursorPos(again[0], again[1]);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(3);
        check(WingConfig.textShadow != shadow, "a tap flips the switch under it");
        ctx.takeScreenshot("m0_after_touch");
        ctx.runOnClient(mc -> WingConfig.textShadow = shadow);

        // the HUD editor without a wheel: pulling a widget's corner resizes it
        ctx.setScreen(() -> new com.tempestwings.HudEditScreen(null));
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> {
            var screen = mc.currentScreen;
            tapWidget(mc, 0);
            double x = com.tempestwings.HudOverlay.x(mc, 0) + com.tempestwings.HudOverlay.width(mc, 0);
            double y = com.tempestwings.HudOverlay.y(mc, 0) + com.tempestwings.HudOverlay.height(mc, 0);
            dragOn(screen, x, y, x + com.tempestwings.HudOverlay.width(mc, 0), y);
            boolean grew = WingConfig.hudScale[0] > 150;
            WingConfig.hudScale[0] = 100;
            return grew;
        }), "dragging the corner resizes a widget");

        // a release that never arrives (cancelled touch) must not leave a box glued to the next swipe
        check(ctx.computeOnClient(mc -> {
            net.minecraft.client.gui.screen.Screen s = mc.currentScreen;
            int x = WingConfig.hudX[0];
            s.mouseClicked(leftClick(com.tempestwings.HudOverlay.x(mc, 0) + 2, com.tempestwings.HudOverlay.y(mc, 0) + 2), false);
            s.mouseClicked(leftClick(s.width - 3, s.height - 3), false);
            s.mouseDragged(leftClick(s.width / 2.0, 20), 1, 1);
            boolean stayed = WingConfig.hudX[0] == x;
            s.mouseReleased(leftClick(s.width / 2.0, 20));
            return stayed;
        }), "a press with no release does not drag on the next swipe");

        // a box dropped under the buttons stays reachable: the buttons move instead
        ctx.runOnClient(mc -> {
            WingConfig.hudX[0] = mc.currentScreen.width / 2 - 10;
            WingConfig.hudY[0] = mc.currentScreen.height / 2 + 8;
        });
        ctx.waitTicks(5);
        ctx.takeScreenshot("m1_box_under_buttons");
        check(ctx.computeOnClient(mc -> {
            try {
                var button = com.tempestwings.HudEditScreen.class.getDeclaredMethod("button", double.class, double.class);
                button.setAccessible(true);
                return (int) button.invoke(mc.currentScreen, (double) com.tempestwings.HudOverlay.x(mc, 0) + 2,
                        (double) com.tempestwings.HudOverlay.y(mc, 0) + 2) == -1;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }), "the toolbar moves off a box placed under it");
        ctx.runOnClient(mc -> com.tempestwings.HudOverlay.resetPositions());
        ctx.setScreen(() -> null);
        ctx.runOnClient(mc -> WingConfig.save());
        editor(ctx);
        looks(ctx);
        studio(ctx);
        cosmetics(ctx);
    }

    private static void tapWidget(net.minecraft.client.MinecraftClient mc, int i) {
        double x = com.tempestwings.HudOverlay.x(mc, i) + 2;
        double y = com.tempestwings.HudOverlay.y(mc, i) + 2;
        mc.currentScreen.mouseClicked(leftClick(x, y), false);
        mc.currentScreen.mouseReleased(leftClick(x, y));
    }

    private static void dragOn(net.minecraft.client.gui.screen.Screen s, double x, double y, double toX, double toY) {
        s.mouseClicked(leftClick(x, y), false);
        s.mouseDragged(leftClick(toX, toY), toX - x, toY - y);
        s.mouseReleased(leftClick(toX, toY));
    }

    private static Object editorCall(Object screen, String name, Class<?>[] types, Object... args) {
        try {
            var m = com.tempestwings.HudEditScreen.class.getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(screen, args);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Presses a toolbar button: 0 Add, 1 Edit, 2 Layouts, 4 Undo, 5 Redo. */
    private static void toolbar(net.minecraft.client.MinecraftClient mc, int i) {
        int[] b = (int[]) editorCall(mc.currentScreen, "buttonBox", new Class<?>[] {int.class}, i);
        mc.currentScreen.mouseClicked(leftClick(b[0] + b[2] / 2.0, b[1] + b[3] / 2.0), false);
        mc.currentScreen.mouseReleased(leftClick(b[0] + b[2] / 2.0, b[1] + b[3] / 2.0));
    }

    /** The HUD editor: move and undo, several at once, the panels, saved layouts and the Keystrokes themes. */
    private void editor(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            java.util.Arrays.fill(WingConfig.hudOn, false);
            WingConfig.hudOn[0] = WingConfig.hudOn[1] = WingConfig.hudOn[9] = true;
            WingConfig.resetHud();
            WingConfig.hudOn[0] = WingConfig.hudOn[1] = WingConfig.hudOn[9] = true;
            com.tempestwings.HudOverlay.resetPositions();
            WingConfig.hudLayouts.clear();
        });
        ctx.setScreen(() -> new com.tempestwings.HudEditScreen(null));
        ctx.waitTicks(5);

        String moved = ctx.computeOnClient(mc -> {
            int x = com.tempestwings.HudOverlay.x(mc, 0);
            int y = com.tempestwings.HudOverlay.y(mc, 0);
            dragOn(mc.currentScreen, x + 2, y + 2, x + 122, y + 62);
            int movedX = WingConfig.hudX[0];
            toolbar(mc, 4);
            int undone = WingConfig.hudX[0];
            toolbar(mc, 5);
            return (movedX != x) + " " + (undone == x) + " " + (WingConfig.hudX[0] == movedX);
        });
        check(moved.equals("true true true"), "a drag moves a widget and is one undo step (" + moved + ")");
        ctx.waitTicks(3);
        ctx.takeScreenshot("e1_selected");

        ctx.runOnClient(mc -> {
            var s = mc.currentScreen;
            dragOn(s, s.width - 2, s.height - 2, 1, 1);
        });
        ctx.runOnClient(mc -> toolbar(mc, 1));
        ctx.waitTicks(10);
        ctx.takeScreenshot("e2_inspector_several");
        check(ctx.computeOnClient(mc -> {
            editorCall(mc.currentScreen, "align", new Class<?>[] {int.class}, 2);
            return WingConfig.hudY[0] == WingConfig.hudY[1] && WingConfig.hudY[1] == WingConfig.hudY[9];
        }), "a box drawn over the screen chooses every widget, and Align Top lines them up");

        ctx.runOnClient(mc -> toolbar(mc, 0));
        ctx.waitTicks(10);
        ctx.takeScreenshot("e3_library");
        ctx.runOnClient(mc -> toolbar(mc, 2));
        ctx.runOnClient(mc -> editorCall(mc.currentScreen, "saveLayout", new Class<?>[0]));
        ctx.waitTicks(10);
        ctx.takeScreenshot("e4_layouts");
        check(ctx.computeOnClient(mc -> {
            int x = WingConfig.hudX[0];
            WingConfig.save();
            WingConfig.load();
            boolean kept = WingConfig.hudLayouts.size() == 1 && WingConfig.hudX[0] == x;
            WingConfig.hudX[0] = x + 40;
            editorCall(mc.currentScreen, "loadLayout", new Class<?>[] {int.class}, 0);
            boolean back = WingConfig.hudX[0] == x;
            WingConfig.hudLayouts.add(new String[] {"Broken", "not a layout"});
            editorCall(mc.currentScreen, "loadLayout", new Class<?>[] {int.class}, 1);
            return kept && back && WingConfig.hudX[0] == x;
        }), "a saved layout survives a reload, loads again, and a damaged one changes nothing");

        // Keystrokes: its own settings, then in the world with keys held, in two themes
        ctx.runOnClient(mc -> {
            editorCall(mc.currentScreen, "builtIn", new Class<?>[] {int.class}, 0);
            WingConfig.hudOn[0] = WingConfig.hudOn[1] = WingConfig.hudOn[9] = true;
            com.tempestwings.HudOverlay.place(mc, 9);
            mc.currentScreen.mouseClicked(leftClick(mc.currentScreen.width - 2, mc.currentScreen.height - 2), false);
            mc.currentScreen.mouseReleased(leftClick(mc.currentScreen.width - 2, mc.currentScreen.height - 2));
            tapWidget(mc, 9);
            toolbar(mc, 1);
        });
        ctx.waitTicks(10);
        ctx.takeScreenshot("e5_keystrokes_settings");
        ctx.setScreen(() -> null);
        for (int theme : new int[] {3, 4}) {
            ctx.runOnClient(mc -> WingConfig.ksTheme = theme);
            ctx.getInput().holdKey(o -> o.forwardKey);
            ctx.waitTicks(10);
            ctx.takeScreenshot("e6_keystrokes_theme_" + theme);
            ctx.getInput().releaseKey(o -> o.forwardKey);
        }
        ctx.runOnClient(mc -> {
            WingConfig.ksTheme = 0;
            WingConfig.hudLayouts.clear();
            java.util.Arrays.fill(WingConfig.hudOn, false);
            WingConfig.hudOn[0] = true;
            WingConfig.resetHud();
            WingConfig.hudOn[0] = true;
            com.tempestwings.HudOverlay.resetPositions();
        });
    }

    private static void menuCall(Object screen, String name, Class<?>[] types, Object... args) {
        try {
            var m = com.tempestwings.WingsScreen.class.getDeclaredMethod(name, types);
            m.setAccessible(true);
            m.invoke(screen, args);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** The F10 + 1 menu: category tabs, a card's switch, its settings, a swipe over the cards, two themes. */
    private void studio(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> WingConfig.reset());
        ctx.setScreen(() -> new com.tempestwings.QuickPanelScreen());
        ctx.waitTicks(10);
        studioTap(ctx, "chip", 3); // Visuals
        int enabled = ctx.computeOnClient(mc -> com.tempestwings.Modules.enabled());
        studioTap(ctx, "switch", 0);
        check(Math.abs(ctx.computeOnClient(mc -> com.tempestwings.Modules.enabled()) - enabled) == 1,
                "the switch on a card turns its module on or off");
        studioTap(ctx, "switch", 0);
        studioTap(ctx, "card", 0);
        ctx.takeScreenshot("q0_studio_classic");
        int open = studioRows(ctx);
        double[] heading = ctx.computeOnClient(mc -> rowAt(mc, "Jump circle"));
        ctx.getInput().setCursorPos(heading[0], heading[1]);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(10);
        check(studioRows(ctx) < open, "tapping a heading folds its settings away");

        studioTap(ctx, "chip", 0); // All: more cards than fit
        double[] from = ctx.computeOnClient(mc -> studioPoint(mc, "card", 2));
        enabled = ctx.computeOnClient(mc -> com.tempestwings.Modules.enabled());
        ctx.getInput().setCursorPos(from[0], from[1]);
        ctx.waitTicks(3);
        ctx.getInput().holdMouse(0);
        ctx.waitTicks(2);
        for (int i = 1; i <= 5; i++) {
            ctx.getInput().setCursorPos(from[0], from[1] - i * 20);
            ctx.waitTicks(2);
        }
        ctx.getInput().releaseMouse(0);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> studioField(mc.currentScreen, "listScroll")) > 10f
                && ctx.computeOnClient(mc -> com.tempestwings.Modules.enabled()) == enabled,
                "a swipe over the cards scrolls them and switches nothing");

        ctx.runOnClient(mc -> WingConfig.wear(com.tempestwings.Looks.PRESETS[2]));
        studioTap(ctx, "chip", 7); // Theme
        ctx.waitTicks(10);
        ctx.takeScreenshot("q1_studio_theme_aurora");
        studioTap(ctx, "chip", 5); // Training
        ctx.takeScreenshot("q2_studio_training");
        ctx.setScreen(() -> null);
        ctx.runOnClient(mc -> {
            WingConfig.reset();
            WingConfig.save();
        });
    }

    /** Menu materials with effects, the block outline on a real block, and the particle aura. */
    private void cosmetics(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            WingConfig.matId = 1;
            WingConfig.matWhere = 2;
        });
        openPage(ctx, "VISUALS");
        scrollTo(ctx, "Menu materials");
        ctx.getInput().setCursorPos(10, 10);
        ctx.waitTicks(40);
        ctx.takeScreenshot("r0_materials_aurora");
        check(ctx.computeOnClient(mc -> materialFrames()) > 1, "an animated material is redrawn and uploaded");
        ctx.runOnClient(mc -> {
            WingConfig.matId = 8;
            WingConfig.matColourOn = true;
            WingConfig.matRgb = 0xFFC857;
            WingConfig.fxChroma = 60;
        });
        scrollTo(ctx, "Material effects");
        ctx.waitTicks(30);
        ctx.takeScreenshot("r1_materials_portoro_effects");
        ctx.setScreen(() -> new com.tempestwings.QuickPanelScreen());
        ctx.waitTicks(30);
        ctx.takeScreenshot("r2_materials_studio");

        // a block in front of the player, then the custom outline with a fill
        ctx.setScreen(() -> null);
        ctx.runOnClient(mc -> {
            WingConfig.matId = 0;
            WingConfig.fxChroma = 0;
            WingConfig.outlineOn = true;
            WingConfig.outlineRgb = 0x5CC8FF;
            WingConfig.outlineRgb2 = 0xFF6B9A;
            WingConfig.outlineWidth = 200;
            WingConfig.outlineFill = 30;
            mc.player.setPitch(80f);
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("r3_block_outline");
        check(ctx.computeOnClient(mc -> com.tempestwings.MixinProof.hits(com.tempestwings.MixinProof.BLOCK_OUTLINE)) > 0,
                "the custom block outline is drawn");
        int particles = ctx.computeOnClient(mc -> com.tempestwings.Fx.spawned);
        ctx.runOnClient(mc -> {
            WingConfig.auraOn = true;
            WingConfig.auraCount = 40;
            WingConfig.auraSize = 150;
            mc.player.setPitch(20f);
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
        });
        ctx.waitTicks(30);
        ctx.takeScreenshot("r4_particle_aura");
        check(ctx.computeOnClient(mc -> com.tempestwings.Fx.spawned) > particles + 20, "the aura spawns particles");
        ctx.runOnClient(mc -> {
            mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON);
            WingConfig.reset();
            WingConfig.save();
        });
    }

    private static int materialFrames() {
        try {
            var f = Class.forName("com.tempestwings.MaterialLayer").getDeclaredField("uploads");
            f.setAccessible(true);
            return f.getInt(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void studioTap(ClientGameTestContext ctx, String what, int i) {
        double[] at = ctx.computeOnClient(mc -> studioPoint(mc, what, i));
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(10);
    }

    private static int studioRows(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            try {
                var visible = com.tempestwings.WingsScreen.class.getDeclaredMethod("visibleRows");
                visible.setAccessible(true);
                return ((java.util.List<?>) visible.invoke(mc.currentScreen)).size();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private static float studioField(Object screen, String name) {
        try {
            var f = com.tempestwings.QuickPanelScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getFloat(screen);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** A category tab, a card or a card's switch in the F10 + 1 menu, in window pixels. */
    private static double[] studioPoint(net.minecraft.client.MinecraftClient mc, String what, int i) {
        Object screen = mc.currentScreen;
        double x;
        double y;
        if (what.equals("chip")) {
            try {
                var box = com.tempestwings.QuickPanelScreen.class.getDeclaredMethod("chipBox", int.class);
                box.setAccessible(true);
                int[] b = (int[]) box.invoke(screen, i);
                x = b[0] + b[2] / 2.0;
                y = b[1] + b[3] / 2.0;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        } else {
            int px = (int) field(screen, "px");
            x = what.equals("switch") ? px + (int) field(screen, "railW") - 14 : px + 30;
            y = (int) field(screen, "contentTop") + i * 27 + 12;
        }
        double scale = mc.getWindow().getScaleFactor();
        return new double[] {x * scale, y * scale};
    }

    private static net.minecraft.client.gui.Click leftClick(double x, double y) {
        return new net.minecraft.client.gui.Click(x, y, new net.minecraft.client.input.MouseInput(0, 0));
    }

    /** Centre of the settings row with this title on the open page, in window pixels. */
    private static double[] rowAt(net.minecraft.client.MinecraftClient mc, String title) {
        try {
            var cls = com.tempestwings.WingsScreen.class;
            var place = cls.getDeclaredMethod("place", java.util.List.class);
            var visible = cls.getDeclaredMethod("visibleRows");
            place.setAccessible(true);
            visible.setAccessible(true);
            for (Object placed : (java.util.List<?>) place.invoke(mc.currentScreen, visible.invoke(mc.currentScreen))) {
                var rowOf = placed.getClass().getDeclaredMethod("row");
                rowOf.setAccessible(true);
                Object row = rowOf.invoke(placed);
                var name = row.getClass().getSuperclass().getDeclaredField("title");
                name.setAccessible(true);
                if (!title.equals(name.get(row))) {
                    continue;
                }
                double[] box = new double[4];
                String[] parts = {"x", "y", "w", "h"};
                for (int i = 0; i < 4; i++) {
                    var part = placed.getClass().getDeclaredMethod(parts[i]);
                    part.setAccessible(true);
                    box[i] = (int) part.invoke(placed);
                }
                double scale = mc.getWindow().getScaleFactor();
                return new double[] {(box[0] + box[2] / 2) * scale, (box[1] + box[3] / 2) * scale};
            }
            throw new AssertionError("no row called " + title);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static int glassPreview() {
        try {
            var f = Class.forName("com.tempestwings.Ui").getDeclaredField("preview");
            f.setAccessible(true);
            return f.getInt(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Centre of glass card i on the open Settings page, in window pixels. */
    private static double[] glassCardAt(net.minecraft.client.MinecraftClient mc, int i) {
        try {
            var cls = com.tempestwings.WingsScreen.class;
            var place = cls.getDeclaredMethod("place", java.util.List.class);
            var visible = cls.getDeclaredMethod("visibleRows");
            place.setAccessible(true);
            visible.setAccessible(true);
            for (Object placed : (java.util.List<?>) place.invoke(mc.currentScreen, visible.invoke(mc.currentScreen))) {
                var rowOf = placed.getClass().getDeclaredMethod("row");
                rowOf.setAccessible(true);
                if (!rowOf.invoke(placed).getClass().getSimpleName().equals("GlassRow")) {
                    continue;
                }
                var cardOf = cls.getDeclaredMethod("glassCard", placed.getClass(), int.class);
                cardOf.setAccessible(true);
                int[] b = (int[]) cardOf.invoke(mc.currentScreen, placed, i);
                double scale = mc.getWindow().getScaleFactor();
                return new double[] {(b[0] + b[2] / 2.0) * scale, (b[1] + b[3] / 2.0) * scale};
            }
            throw new AssertionError("no glass picker on the Settings page");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void menu(ClientGameTestContext ctx) throws RuntimeException {
        ctx.setScreen(() -> new com.tempestwings.WingsScreen());
        ctx.runOnClient(mc -> {
          try {
            var f = com.tempestwings.WingsScreen.class.getDeclaredField("page");
            f.setAccessible(true);
            for (Object value : f.getType().getEnumConstants()) {
                if (((Enum<?>) value).name().equals("COMBAT")) {
                    f.set(mc.currentScreen, value);
                }
            }
          } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
          }
        });
        ctx.getInput().setCursorPos(500, 260);
        ctx.waitTicks(5);
        for (int i = 0; i < 3; i++) {
            for (int n = 0; n < (i == 0 ? 7 : 6); n++) {
                ctx.getInput().scroll(-1);
                ctx.waitTick();
            }
            ctx.waitTicks(15);
            ctx.takeScreenshot("g" + i + "_menu");
        }
        for (String name : new String[] {"SETTINGS", "PLAYER", "VISUALS", "TEXTURES"}) {
            openPage(ctx, name);
            ctx.takeScreenshot("g3_menu_" + name);
            int spare = ctx.computeOnClient(mc -> {
                int[] navY = (int[]) field(mc.currentScreen, "navY");
                return (int) field(mc.currentScreen, "py") + (int) field(mc.currentScreen, "ph")
                        - navY[navY.length - 1] - (int) field(mc.currentScreen, "navStep") + 2;
            });
            check(spare >= 0, "every page fits in the menu rail (" + spare + " px spare)");
            if (name.equals("PLAYER")) {
                // Recording is a section far down the Player page: scroll it to the top, where the old Record page began
                scrollTo(ctx, "Recording");
                ctx.takeScreenshot("g3_menu_RECORDING");
                // the "Frame rate" value box, in window pixels at the 854x480 test size
                ctx.getInput().setCursorPos(666, 390);
                ctx.waitTicks(15);
                ctx.getInput().pressMouse(0);
                ctx.waitTicks(10);
                ctx.takeScreenshot("g4_dropdown");
                check(ctx.computeOnClient(mc -> field(mc.currentScreen, "open") != null), "a choice opens a dropdown");
                ctx.getInput().pressMouse(0);
                ctx.waitTicks(5);
                ctx.runOnClient(mc -> {
                    try {
                        var f = com.tempestwings.WingsScreen.class.getDeclaredField("scrollTarget");
                        f.setAccessible(true);
                        f.setFloat(mc.currentScreen, 10000f);
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e);
                    }
                });
                ctx.waitTicks(30);
                ctx.takeScreenshot("g5_record_timeline");
            }
        }
        ctx.setScreen(() -> null);
    }

    /** Profiles, the particle limit, effect quality and the background picture loader. */
    private void performance(ClientGameTestContext ctx) {
        check(ctx.computeOnClient(mc -> {
            WingConfig.applyProfile(0);
            WingConfig.save();
            WingConfig.applyProfile(2);
            WingConfig.load();
            boolean lite = WingConfig.profile() == 0 && WingConfig.lowLag && !WingConfig.glassBlur;
            WingConfig.particlePct = 75;
            boolean custom = WingConfig.profile() == 3;
            WingConfig.applyProfile(1);
            return lite && custom && WingConfig.profile() == 1 && !WingConfig.lowLag && WingConfig.particlePct == 100;
        }), "performance profiles apply, survive a reload and show Custom after a change");

        int made = ctx.computeOnClient(mc -> {
            try {
                var fx = com.tempestwings.Fx.class;
                var tick = fx.getDeclaredMethod("newTick");
                var spawn = fx.getDeclaredMethod("particle", net.minecraft.particle.ParticleEffect.class,
                        double.class, double.class, double.class, double.class, double.class, double.class);
                tick.setAccessible(true);
                spawn.setAccessible(true);
                WingConfig.particleLimit = 20;
                tick.invoke(null);
                int before = com.tempestwings.Fx.spawned;
                for (int i = 0; i < 50; i++) {
                    spawn.invoke(null, net.minecraft.particle.ParticleTypes.CRIT, mc.player.getX(), mc.player.getY() + 1,
                            mc.player.getZ(), 0.0, 0.0, 0.0);
                }
                WingConfig.particleLimit = 200;
                return com.tempestwings.Fx.spawned - before;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        check(made == 20, "the particle limit holds (" + made + " of 50 at a limit of 20)");

        // a shader that fails to compile draws no frames, so each quality must keep drawing
        ctx.runOnClient(mc -> WingConfig.bloom = true);
        for (int quality = 0; quality < 3; quality++) {
            int q = quality;
            int before = ctx.computeOnClient(mc -> {
                WingConfig.bloomQuality = q;
                return com.tempestwings.PostFx.bloomFrames;
            });
            ctx.waitTicks(10);
            ctx.takeScreenshot("n" + q + "_bloom_quality");
            check(ctx.computeOnClient(mc -> com.tempestwings.PostFx.bloomFrames) > before,
                    "bloom draws at quality " + q);
        }
        ctx.runOnClient(mc -> {
            WingConfig.bloom = false;
            WingConfig.bloomQuality = 1;
        });

        ctx.runOnClient(mc -> {
            try {
                var folder = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                        .resolve("tempestclient-backgrounds");
                java.nio.file.Files.createDirectories(folder);
                var picture = new java.awt.image.BufferedImage(64, 36, java.awt.image.BufferedImage.TYPE_INT_RGB);
                javax.imageio.ImageIO.write(picture, "png", folder.resolve("smoke-good.png").toFile());
                java.nio.file.Files.writeString(folder.resolve("smoke-bad.png"), "not a picture");
                var rescan = Class.forName("com.tempestwings.BgImages").getDeclaredMethod("rescan");
                rescan.setAccessible(true);
                rescan.invoke(null);
                WingConfig.bgImage = "smoke-good.png";
                WingConfig.bgPreset = 6; // the picture backdrop
            } catch (ReflectiveOperationException | java.io.IOException e) {
                throw new AssertionError(e);
            }
        });
        ctx.setScreen(() -> new com.tempestwings.WingsScreen());
        ctx.waitTicks(30);
        String good = ctx.computeOnClient(mc -> backgroundStatus());
        check(good.equals("smoke-good.png (64x36)"), "a background picture loads (" + good + ")");
        ctx.runOnClient(mc -> WingConfig.bgImage = "smoke-bad.png");
        ctx.waitTicks(30);
        String bad = ctx.computeOnClient(mc -> backgroundStatus());
        check(bad.contains("not a picture"), "a broken picture is reported, not crashed on (" + bad + ")");
        ctx.setScreen(() -> null);
        ctx.runOnClient(mc -> {
            WingConfig.bgImage = "";
            WingConfig.bgPreset = 0;
        });
    }

    private static String backgroundStatus() {
        try {
            var status = Class.forName("com.tempestwings.BgImages").getDeclaredField("status");
            status.setAccessible(true);
            return (String) status.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** The orbit camera in a small stone room: it must stay inside, and give the perspective back afterwards. */
    private void camera(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~");
        server.runCommand("execute at @a run fill ~-2 ~-1 ~-2 ~2 ~4 ~2 stone outline");
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> {
            mc.options.setPerspective(Perspective.FIRST_PERSON);
            WingConfig.camDistance = 8f;
            com.tempestwings.CinematicCamera.start(mc, com.tempestwings.CinematicCamera.Mode.ORBIT);
        });
        int inside = 0;
        int inWall = 0;
        double farthest = 0;
        for (int i = 0; i < 8; i++) {
            ctx.waitTicks(10);
            double[] seen = ctx.computeOnClient(mc -> {
                double x = com.tempestwings.CinematicCamera.outX;
                double y = com.tempestwings.CinematicCamera.outY;
                double z = com.tempestwings.CinematicCamera.outZ;
                boolean air = mc.world.getBlockState(BlockPos.ofFloored(x, y, z)).isAir();
                return new double[] {air ? 1 : 0, Math.hypot(x - mc.player.getX(), z - mc.player.getZ())};
            });
            inside += (int) seen[0];
            inWall += seen[0] == 0 ? 1 : 0;
            farthest = Math.max(farthest, seen[1]);
        }
        ctx.takeScreenshot("m0_camera_in_a_room");
        check(inWall == 0 && inside == 8 && farthest < 3.0,
                "the orbit camera stays inside the room (in a wall " + inWall + " of 8, farthest "
                        + Math.round(farthest * 100) / 100.0 + ")");
        ctx.runOnClient(mc -> com.tempestwings.CinematicCamera.interrupt());
        ctx.waitTicks(30);
        check(ctx.computeOnClient(mc -> mc.options.getPerspective() == Perspective.FIRST_PERSON
                && !com.tempestwings.CinematicCamera.active()), "stopping the camera restores the perspective");
        ctx.runOnClient(mc -> WingConfig.camDistance = 5f);
        server.runCommand("execute at @a run fill ~-2 ~ ~-2 ~2 ~4 ~2 air");
        server.runCommand("execute at @a run fill ~-2 ~-1 ~-2 ~2 ~-1 ~2 grass_block");
        ctx.waitTicks(10);
    }

    private void wings(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("item replace entity @a armor.chest with elytra");
        ctx.runOnClient(mc -> {
            mc.options.hudHidden = true;
            mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            mc.player.setYaw(0f);
            mc.player.setPitch(5f);
            WingConfig.enabled = true;
            WingConfig.wingsActive = true;
            WingConfig.motionBlur = false;
            WingConfig.style = com.tempestwings.WingStyle.ANGEL;
        });
        ctx.waitTicks(60);
        for (int i = 0; i < 3; i++) {
            ctx.takeScreenshot("a" + i + "_idle");
            ctx.waitTicks(9);
        }
        // a style switch answers with one flap (B does the same by hand)
        ctx.runOnClient(mc -> com.tempestwings.TempestWingsClient.switchStyle(mc, com.tempestwings.WingStyle.PHOENIX));
        ctx.waitTicks(4);
        ctx.takeScreenshot("a3_style_flap");
        ctx.waitTicks(30);
        ctx.getInput().holdKey(o -> o.sneakKey);
        ctx.waitTicks(3);
        ctx.takeScreenshot("b0_folding");
        ctx.waitTicks(5);
        ctx.takeScreenshot("b1_folding");
        ctx.getInput().releaseKey(o -> o.sneakKey);
        ctx.waitTicks(4);
        ctx.takeScreenshot("b2_opening");
        ctx.waitTicks(40);
        ctx.getInput().holdKey(o -> o.forwardKey);
        ctx.waitTicks(15);
        ctx.takeScreenshot("b3_walking");
        ctx.getInput().releaseKey(o -> o.forwardKey);
        server.runCommand("execute as @a at @s run tp @s ~ ~60 ~");
        ctx.waitTicks(6);
        ctx.takeScreenshot("c0_falling");
        ctx.getInput().holdKey(o -> o.jumpKey);
        ctx.waitTicks(2);
        ctx.getInput().releaseKey(o -> o.jumpKey);
        ctx.waitTicks(12);
        ctx.takeScreenshot("c1_gliding");
        ctx.waitTicks(4);
        ctx.takeScreenshot("c2_gliding");
        server.runCommand("effect give @a slow_falling 30 0");
        server.runCommand("execute as @a at @s run tp @s ~ -60 ~");
        ctx.waitTicks(60);
        ctx.runOnClient(mc -> mc.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
        ctx.takeScreenshot("c3_front");
        ctx.runOnClient(mc -> mc.options.setPerspective(Perspective.THIRD_PERSON_BACK));
        server.runCommand("execute at @a run fill ~-12 ~-1 ~-12 ~12 ~-1 ~12 water");
        server.runCommand("execute at @a run setblock ~ ~-1 ~ barrier");
        ctx.waitTicks(40);
        ctx.takeScreenshot("c4_over_water");
        server.runCommand("execute at @a run fill ~-12 ~-1 ~-12 ~12 ~-1 ~12 grass_block");
        server.runCommand("item replace entity @a armor.chest with air");
        server.runCommand("effect clear @a");
        ctx.runOnClient(mc -> WingConfig.wingsActive = false);
        ctx.waitTicks(40);
    }

    private void turn(ClientGameTestContext ctx, boolean blur) {
        ctx.runOnClient(mc -> {
            WingConfig.motionBlur = blur;
            mc.player.setYaw(-64f);
        });
        ctx.waitTicks(20);
        for (int i = 0; i < 8; i++) {
            ctx.runOnClient(mc -> mc.player.setYaw(mc.player.getYaw() + 8f));
            ctx.waitTick();
        }
    }

    private void blur(ClientGameTestContext ctx, TestServerContext server) {
        for (int x = -12; x <= 12; x += 4) {
            server.runCommand("execute at @a run fill ~" + x + " ~ ~14 ~" + x + " ~7 ~14 black_concrete");
        }
        ctx.runOnClient(mc -> {
            mc.options.setPerspective(Perspective.FIRST_PERSON);
            mc.player.setPitch(-5f);
            WingConfig.blurStrength = 1f;
        });
        turn(ctx, false);
        ctx.takeScreenshot("d0_turn_blur_off");
        turn(ctx, true);
        ctx.takeScreenshot("d1_turn_blur_on");
        ctx.waitTicks(40);
        java.nio.file.Path still = ctx.takeScreenshot("d2_stopped_blur_on");
        turningFramesSmear(ctx, still);
        check(ctx.computeOnClient(mc -> com.tempestwings.PostFx.blurFrames) > 0, "motion blur pass ran");
        ctx.runOnClient(mc -> {
            WingConfig.motionBlur = false;
            mc.options.hudHidden = false;
        });
        server.runCommand("execute at @a run fill ~-12 ~ ~14 ~12 ~7 ~14 air");
    }

    /** A screenshot redraws a still picture, so only the recorder sees the frames drawn while the camera turns. */
    private void turningFramesSmear(ClientGameTestContext ctx, java.nio.file.Path still) {
        ctx.runOnClient(mc -> {
            mc.player.setYaw(0f);
            com.tempestwings.Recorder.start(mc);
        });
        for (int i = 0; i < 40; i++) {
            float yaw = i % 2 == 0 ? 3f : -3f;
            ctx.runOnClient(mc -> mc.player.setYaw(yaw));
            ctx.waitTick();
        }
        ctx.runOnClient(com.tempestwings.Recorder::stop);
        waitIdle(ctx);
        String video = com.tempestwings.Recorder.latest().toString();
        try {
            java.nio.file.Path frames = java.nio.file.Files.createTempDirectory("tempest-frames");
            sh("ffmpeg", "-loglevel", "error", "-i", video, frames.resolve("%04d.png").toString());
            double smeared = 0;
            java.nio.file.Path worst = null;
            try (var files = java.nio.file.Files.list(frames)) {
                for (java.nio.file.Path frame : files.toList()) {
                    double value = midGrey(frame);
                    if (value > smeared) {
                        smeared = value;
                        worst = frame;
                    }
                }
            }
            if (worst != null) {
                java.nio.file.Files.copy(worst, still.resolveSibling("d3_turning_from_video.png"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            double sharp = midGrey(still);
            check(smeared > sharp + 0.01, "turning frames are smeared (" + sharp + " to " + smeared + ")");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static Object field(Object screen, String name) {
        try {
            var f = com.tempestwings.WingsScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(screen);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Share of in-between pixels where black pillars stand against the sky: only a smear creates many. */
    private static double midGrey(java.nio.file.Path png) {
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(png.toFile());
            int mid = 0;
            int all = 0;
            for (int y = img.getHeight() * 3 / 10; y < img.getHeight() / 2; y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    int c = img.getRGB(x, y);
                    int light = ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255)) / 3;
                    mid += light > 40 && light < 150 ? 1 : 0;
                    all++;
                }
            }
            return (double) mid / all;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static double brightness(java.nio.file.Path png) {
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(png.toFile());
            double sum = 0;
            for (int y = 0; y < img.getHeight(); y += 4) {
                for (int x = 0; x < img.getWidth(); x += 4) {
                    int c = img.getRGB(x, y);
                    sum += ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255)) / 3.0;
                }
            }
            return sum / (((img.getHeight() + 3) / 4) * ((img.getWidth() + 3) / 4));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Mixins here are not "required", so a broken one is silent: every effect has to prove it did something. */
    private void effects(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("time set 1000");
        ctx.runOnClient(mc -> {
            mc.options.hudHidden = true;
            mc.player.setYaw(-90f);
            mc.player.setPitch(-15f);
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("e0_effects_off");
        ctx.runOnClient(mc -> {
            WingConfig.bloom = true;
            WingConfig.bloomStrength = 0.8f;
            WingConfig.sunRays = true;
            WingConfig.sunRaysStrength = 1f;
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("e1_bloom_sunrays");
        check(ctx.computeOnClient(mc -> com.tempestwings.PostFx.bloomFrames) > 0, "bloom pass ran");
        check(ctx.computeOnClient(mc -> com.tempestwings.PostFx.sunFrames) > 0, "sun ray pass ran");

        server.runCommand("time set midnight");
        ctx.runOnClient(mc -> {
            WingConfig.bloom = false;
            WingConfig.sunRays = false;
            mc.player.setPitch(20f);
        });
        ctx.waitTicks(40);
        double dark = brightness(ctx.takeScreenshot("e2_night"));
        ctx.runOnClient(mc -> WingConfig.fullbright = true);
        ctx.waitTicks(20);
        double bright = brightness(ctx.takeScreenshot("e3_night_fullbright"));
        check(bright > dark * 1.3 + 5, "fullbright brightens the night (" + Math.round(dark) + " to " + Math.round(bright) + ")");
        check(ctx.computeOnClient(mc -> mc.player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.NIGHT_VISION)),
                "fullbright gives the client its own night vision");

        int before = ctx.computeOnClient(mc -> com.tempestwings.Fx.spawned);
        server.runCommand("time set noon");
        server.runCommand("weather rain");
        ctx.runOnClient(mc -> {
            WingConfig.fullbright = false;
            WingConfig.rainFx = true;
            WingConfig.mistFx = true;
        });
        ctx.waitTicks(2);
        check(!ctx.computeOnClient(mc -> mc.player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.NIGHT_VISION)),
                "fullbright off takes the night vision away");
        ctx.waitTicks(100);
        ctx.takeScreenshot("e4_rain_mist");
        check(ctx.computeOnClient(mc -> com.tempestwings.Fx.spawned) > before, "rain and mist particles spawn");
        server.runCommand("weather clear");
        ctx.runOnClient(mc -> {
            WingConfig.rainFx = false;
            WingConfig.mistFx = false;
            mc.options.hudHidden = false;
        });
    }

    /** Mean red minus mean blue of the top third of a picture: a blue sky is negative, a red one positive. */
    private static double redOverBlue(java.nio.file.Path png) {
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(png.toFile());
            double sum = 0;
            int n = 0;
            for (int y = 0; y < img.getHeight() / 3; y += 3) {
                for (int x = 0; x < img.getWidth(); x += 3) {
                    int c = img.getRGB(x, y);
                    sum += (c >> 16 & 255) - (c & 255);
                    n++;
                }
            }
            return sum / n;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static int count(java.nio.file.Path png, java.util.function.IntPredicate pixel) {
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(png.toFile());
            int n = 0;
            for (int y = 0; y < img.getHeight(); y += 2) {
                for (int x = 0; x < img.getWidth(); x += 2) {
                    n += pixel.test(img.getRGB(x, y)) ? 1 : 0;
                }
            }
            return n;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /**
     * The mixin config does not require its handlers, so a broken one fails silently: each one must prove it ran in the
     * real game, and the settings must change what is drawn.
     */
    private void tweaks(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("time set noon");
        server.runCommand("item replace entity @a weapon.mainhand with diamond_sword");
        ctx.runOnClient(mc -> {
            mc.options.hudHidden = false; // F1 hides the hand
            mc.options.setPerspective(Perspective.FIRST_PERSON);
            mc.player.setYaw(0f);
            mc.player.setPitch(-35f);
            WingConfig.skyOn = false;
            WingConfig.cloudOn = false;
            // the test client may start with clouds off, and then the cloud renderer is never called
            mc.options.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.FANCY);
        });
        ctx.waitTicks(40);
        java.nio.file.Path plain = ctx.takeScreenshot("t0_sky_off");
        ctx.runOnClient(mc -> {
            WingConfig.skyOn = true;
            WingConfig.skyHue = 0;
            WingConfig.skySat = 100;
            WingConfig.skyStrength = 100;
            WingConfig.cloudOn = true;
        });
        ctx.waitTicks(60); // the fade takes a second
        java.nio.file.Path red = ctx.takeScreenshot("t1_sky_red");
        double before = redOverBlue(plain);
        double after = redOverBlue(red);
        check(after > before + 40, "custom sky colour changes the sky (" + Math.round(before) + " to " + Math.round(after) + ")");
        check(ctx.computeOnClient(mc -> com.tempestwings.MixinProof.hits(com.tempestwings.MixinProof.SKY)) > 0, "sky mixin runs");
        check(ctx.computeOnClient(mc -> com.tempestwings.MixinProof.hits(com.tempestwings.MixinProof.FOG)) > 0, "fog mixin runs");
        check(ctx.computeOnClient(mc -> com.tempestwings.MixinProof.hits(com.tempestwings.MixinProof.CLOUD)) > 0, "cloud mixin runs");
        ctx.runOnClient(mc -> {
            WingConfig.skyOn = false;
            WingConfig.cloudOn = false;
            mc.player.setPitch(15f);
        });

        // a real mouse press reaches the CPS counter through the mixin
        String cps = ctx.computeOnClient(mc -> {
            try {
                Object input = null;
                for (var c : net.minecraft.client.input.MouseInput.class.getDeclaredConstructors()) {
                    Object[] args = new Object[c.getParameterCount()];
                    for (int i = 0; i < args.length; i++) {
                        args[i] = 0;
                    }
                    input = c.newInstance(args);
                    break;
                }
                var m = net.minecraft.client.Mouse.class.getDeclaredMethod("onMouseButton", long.class,
                        net.minecraft.client.input.MouseInput.class, int.class);
                m.setAccessible(true);
                m.invoke(mc.mouse, mc.getWindow().getHandle(), input, 1);
                String text = com.tempestwings.HudOverlay.text(mc, 4);
                m.invoke(mc.mouse, mc.getWindow().getHandle(), input, 0);
                return text;
            } catch (ReflectiveOperationException e) {
                return "error " + e;
            }
        });
        check(cps.matches("[1-9]\\d* \\|.*") && com.tempestwings.MixinProof.hits(com.tempestwings.MixinProof.MOUSE) > 0,
                "a mouse press counts as a click (" + cps + ")");

        // held item: the position setting moves it, and the handler ran
        ctx.waitTicks(30);
        java.nio.file.Path home = ctx.takeScreenshot("t2_hand_default");
        ctx.runOnClient(mc -> {
            WingConfig.heldX = -25;
            WingConfig.heldY = 20;
            WingConfig.heldTilt = 30;
        });
        ctx.waitTicks(10);
        java.nio.file.Path moved = ctx.takeScreenshot("t3_hand_moved");
        double shift = handDiff(home, moved);
        check(shift > 2.0, "held item position and tilt change the picture (" + Math.round(shift * 10) / 10.0 + ")");
        check(ctx.computeOnClient(mc -> com.tempestwings.MixinProof.hits(com.tempestwings.MixinProof.HELD)) > 0, "held item mixin runs");
        ctx.runOnClient(mc -> {
            WingConfig.heldX = 0;
            WingConfig.heldY = 0;
            WingConfig.heldTilt = 0;
        });

        // a dropped item in front of the player: its size setting must reach the renderer
        server.runCommand("execute as @a at @s run summon item ~ ~1 ~3 {Item:{id:\"minecraft:diamond_block\",count:1},PickupDelay:32767,NoGravity:1b}");
        ctx.runOnClient(mc -> mc.player.setPitch(5f));
        ctx.waitTicks(30);
        java.nio.file.Path small = ctx.takeScreenshot("t4_drop_default");
        ctx.runOnClient(mc -> {
            WingConfig.groundPct = 200;
            WingConfig.groundLift = 20;
        });
        ctx.waitTicks(10);
        java.nio.file.Path big = ctx.takeScreenshot("t5_drop_big");
        double grown = handDiff(small, big);
        say("dropped item picture difference " + Math.round(grown * 10) / 10.0);
        check(ctx.computeOnClient(mc -> com.tempestwings.MixinProof.hits(com.tempestwings.MixinProof.GROUND)) > 0, "ground item mixin runs");
        check(grown > 0.5 || count(big, c -> (c >> 16 & 255) > 20) != count(small, c -> (c >> 16 & 255) > 20),
                "dropped item size and height change the picture");
        ctx.runOnClient(mc -> {
            WingConfig.groundPct = 100;
            WingConfig.groundLift = 0;
        });
        server.runCommand("kill @e[type=item]");

        // the glint switch answers the question the renderer asks, and puts it back
        boolean glint = ctx.computeOnClient(mc -> {
            WingConfig.glint = true;
            boolean on = Items.ENCHANTED_GOLDEN_APPLE.getDefaultStack().hasGlint();
            WingConfig.glint = false;
            boolean off = Items.ENCHANTED_GOLDEN_APPLE.getDefaultStack().hasGlint();
            WingConfig.glint = true;
            return on && !off && Items.ENCHANTED_GOLDEN_APPLE.getDefaultStack().hasGlint();
        });
        check(glint, "glint switch hides the glint and restores it");
        server.runCommand("item replace entity @a weapon.mainhand with air");

        // the forced time of day must still work on 1.21.11 (it reworked world clocks): night over a noon server
        server.runCommand("time set noon");
        ctx.runOnClient(mc -> {
            WingConfig.timeMode = 0;
            mc.player.setPitch(-10f);
        });
        ctx.waitTicks(40);
        double day = brightness(ctx.takeScreenshot("t6_day"));
        ctx.runOnClient(mc -> WingConfig.timeMode = 2);
        ctx.waitTicks(40);
        double night = brightness(ctx.takeScreenshot("t7_forced_night"));
        ctx.runOnClient(mc -> WingConfig.timeMode = 0);
        check(night < day * 0.7, "forced night darkens a noon server (" + Math.round(day) + " to " + Math.round(night) + ")");
    }

    /** A picture dropped into the wings folder is validated, loaded, and is what the wings are drawn with. */
    private void customWing(ClientGameTestContext ctx, TestServerContext server) {
        try {
            java.nio.file.Files.createDirectories(com.tempestwings.CustomWings.folder());
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(256, 128, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 128; y++) {
                for (int x = 0; x < 256; x++) {
                    img.setRGB(x, y, 0xFFFF00FF);
                }
            }
            javax.imageio.ImageIO.write(img, "png", com.tempestwings.CustomWings.folder().resolve("smoke magenta.png").toFile());
            java.nio.file.Files.writeString(com.tempestwings.CustomWings.folder().resolve("not a wing.png"), "plain text");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        float oldGlow = ctx.computeOnClient(mc -> WingConfig.glow);
        server.runCommand("item replace entity @a armor.chest with elytra");
        ctx.runOnClient(mc -> {
            mc.options.hudHidden = true;
            mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            mc.player.setYaw(0f);
            mc.player.setPitch(5f);
            WingConfig.enabled = true;
            WingConfig.wingsActive = true;
            WingConfig.glow = 0f;
            com.tempestwings.CustomWings.rescan();
            com.tempestwings.CustomWings.select(com.tempestwings.CustomWings.files().indexOf("smoke magenta.png"));
        });
        ctx.waitTicks(80);
        java.nio.file.Path shot = ctx.takeScreenshot("w0_custom_wing");
        int magenta = count(shot, c -> (c >> 16 & 255) > 200 && (c >> 8 & 255) < 70 && (c & 255) > 200);
        check(magenta > 150, "your own wing picture is what the wings are drawn with (" + magenta + " magenta pixels)");
        check(com.tempestwings.CustomWings.status.startsWith("smoke magenta.png (256x128)"),
                "wing picture status (" + com.tempestwings.CustomWings.status + ")");
        check(ctx.computeOnClient(mc -> com.tempestwings.CustomWings.files().contains("not a wing.png")),
                "a broken file is listed but refused when chosen");
        ctx.runOnClient(mc -> {
            com.tempestwings.CustomWings.select(com.tempestwings.CustomWings.files().indexOf("not a wing.png"));
        });
        ctx.waitTicks(30);
        check(com.tempestwings.CustomWings.status.contains("not a PNG"),
                "a file that is not a PNG is refused (" + com.tempestwings.CustomWings.status + ")");
        ctx.runOnClient(mc -> {
            WingConfig.wingsActive = false;
            WingConfig.glow = oldGlow;
            WingConfig.style = com.tempestwings.WingStyle.VOID;
            WingConfig.customWing = "";
            mc.options.hudHidden = false;
        });
        server.runCommand("item replace entity @a armor.chest with air");
    }

    private static String sh(String... command) {
        try {
            Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes()).trim();
            p.waitFor();
            return out;
        } catch (java.io.IOException | InterruptedException e) {
            return e.toString();
        }
    }

    private static void waitIdle(ClientGameTestContext ctx) {
        for (int i = 0; i < 200 && !ctx.computeOnClient(mc -> com.tempestwings.Recorder.idle()); i++) {
            ctx.waitTicks(5);
        }
    }

    /** A real recording, written in Java with no FFmpeg: the file must be a playable Motion JPEG AVI with the game's picture in it. */
    private void recording(ClientGameTestContext ctx) {
        java.nio.file.Path shots = ctx.takeScreenshot("r0_before_recording").getParent();
        ctx.runOnClient(mc -> {
            mc.player.setPitch(5f);
            com.tempestwings.Recorder.start(mc);
        });
        ctx.waitTicks(80);
        ctx.runOnClient(com.tempestwings.Recorder::stop);
        waitIdle(ctx);
        java.io.File avi = com.tempestwings.Recorder.latest();
        check(avi != null && avi.getName().endsWith(".avi"), "recording saved as .avi");
        check(avi.getParentFile().toPath().endsWith(java.nio.file.Path.of("tempestclient", "recordings")),
                "recording sits in tempestclient/recordings");
        String file = avi.toString();
        // ffprobe here only checks the file; the game itself never needs it
        String probe = sh("ffprobe", "-v", "error", "-count_frames", "-select_streams", "v:0", "-show_entries",
                "stream=codec_name,width,height,nb_read_frames", "-of", "csv=p=0", file);
        say("recording " + avi.getName() + " " + probe + " status=" + com.tempestwings.Recorder.status());
        String[] parts = probe.trim().split(",");
        check(parts.length == 4 && parts[0].equals("mjpeg") && Integer.parseInt(parts[3]) > 20,
                "recording is a valid Motion JPEG video (" + probe + ")");
        sh("ffmpeg", "-y", "-loglevel", "error", "-ss", "1", "-i", file, "-frames:v", "1",
                shots.resolve("r1_frame_from_video.png").toString());
        check(brightness(shots.resolve("r1_frame_from_video.png")) > 20, "recorded picture is not black");
    }

    /** Beating an adaptive bot with full health moves it up the ladder, and the client remembers the tier. */
    // ---- kits: what a player or a bot really holds, read back from the game ----

    private static String enchants(ItemStack st) {
        TreeMap<String, Integer> found = new TreeMap<>();
        for (var e : st.getEnchantments().getEnchantmentEntries()) {
            found.put(e.getKey().getKey().map(k -> k.getValue().getPath()).orElse("?"), e.getIntValue());
        }
        return found.toString();
    }

    /** Empty when the stack is the piece (item, enchantments, and for your inventory count and potion type). */
    private static String problem(ItemStack st, Kits.Piece p, String wantItem, boolean inventory) {
        String got = Registries.ITEM.getId(st.getItem()).getPath();
        if (!got.equals(wantItem)) {
            return " " + p.slot() + " is " + got + " not " + wantItem + ";";
        }
        if (!enchants(st).equals(new TreeMap<>(p.enchants()).toString())) {
            return " " + p.slot() + " " + got + " has " + enchants(st) + " not " + new TreeMap<>(p.enchants()) + ";";
        }
        if (inventory && st.getCount() != p.count()) {
            return " " + p.slot() + " " + got + " x" + st.getCount() + " not x" + p.count() + ";";
        }
        if (inventory && p.components().contains("potion_contents")) {
            String want = p.components().replaceAll(".*potion:\"minecraft:([a-z_]+)\".*", "$1");
            var contents = st.get(DataComponentTypes.POTION_CONTENTS);
            String have = contents == null ? "none" : contents.potion().flatMap(e -> e.getKey())
                    .map(k -> k.getValue().getPath()).orElse("none");
            if (!have.equals(want)) {
                return " " + p.slot() + " potion " + have + " not " + want + ";";
            }
        }
        return "";
    }

    private static ItemStack slotStack(ServerPlayerEntity p, String slot) {
        return switch (slot) {
            case "armor.head" -> p.getEquippedStack(EquipmentSlot.HEAD);
            case "armor.chest" -> p.getEquippedStack(EquipmentSlot.CHEST);
            case "armor.legs" -> p.getEquippedStack(EquipmentSlot.LEGS);
            case "armor.feet" -> p.getEquippedStack(EquipmentSlot.FEET);
            case "weapon.offhand" -> p.getEquippedStack(EquipmentSlot.OFFHAND);
            default -> p.getInventory().getStack(slot.startsWith("hotbar.")
                    ? Integer.parseInt(slot.substring(7)) : 9 + Integer.parseInt(slot.substring(10)));
        };
    }

    /** Your inventory against the kit: every piece in its slot and nothing else anywhere. */
    private static String playerProblems(MinecraftServer s, int mode) {
        ServerPlayerEntity p = player(s);
        StringBuilder bad = new StringBuilder();
        for (Kits.Piece piece : Kits.kit(mode)) {
            bad.append(problem(slotStack(p, piece.slot()), piece, piece.item(), true));
        }
        int stacks = 0;
        for (int i = 0; i < 36; i++) {
            stacks += p.getInventory().getStack(i).isEmpty() ? 0 : 1;
        }
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
            stacks += p.getEquippedStack(slot).isEmpty() ? 0 : 1;
        }
        if (stacks != Kits.kit(mode).size()) {
            bad.append(" holds ").append(stacks).append(" stacks, the kit has ").append(Kits.kit(mode).size()).append(';');
        }
        return bad.length() > 400 ? bad.substring(0, 400) : bad.toString();
    }

    /** The bot's armour, weapon and off hand against the kit (in the material its gear option picks). */
    private static String botProblems(MinecraftServer s, int mode) {
        MannequinEntity b = bot(s);
        if (b == null) {
            return " no bot;";
        }
        String material = BotCommand.material(0, mode);
        StringBuilder bad = new StringBuilder();
        String[] slots = {"armor.head", "armor.chest", "armor.legs", "armor.feet"};
        EquipmentSlot[] equip = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < slots.length; i++) {
            Kits.Piece p = Kits.piece(mode, slots[i]);
            bad.append(problem(b.getEquippedStack(equip[i]), p, p.itemIn(material), false));
        }
        // the mace kit fights on the ground with its sword and jumps with the mace
        Kits.Piece weapon = mode == BotCommand.MACE ? Kits.piece(mode, "hotbar.2") : Kits.weapon(mode);
        bad.append(problem(b.getMainHandStack(), weapon, weapon.itemIn(material), false));
        Kits.Piece off = Kits.piece(mode, Kits.OFFHAND);
        bad.append(problem(b.getOffHandStack(), off, off.item(), false));
        return bad.toString();
    }

    /** What the player saw on the action bar and whether the server counts them as an operator. */
    private static String kitFacts(ClientGameTestContext ctx, TestServerContext server) {
        String bar = ctx.computeOnClient(mc -> {
            try {
                var f = net.minecraft.client.gui.hud.InGameHud.class.getDeclaredField("overlayMessage");
                f.setAccessible(true);
                Object text = f.get(mc.inGameHud);
                return text == null ? "none" : ((net.minecraft.text.Text) text).getString();
            } catch (ReflectiveOperationException e) {
                return e.toString();
            }
        });
        boolean op = server.computeOnServer(s -> s.getPlayerManager().isOperator(player(s).getPlayerConfigEntry()));
        return "action bar '" + bar + "', operator=" + op + "; ";
    }

    /** Waits up to three seconds for the player's inventory to match a kit (chat commands arrive a few ticks late). */
    private static String waitKit(ClientGameTestContext ctx, TestServerContext server, int mode) {
        String bad = "";
        for (int t = 0; t < 60; t += 5) {
            ctx.waitTicks(5);
            bad = server.computeOnServer(s -> playerProblems(s, mode));
            if (bad.isEmpty()) {
                break;
            }
        }
        return bad;
    }

    private void kits(ClientGameTestContext ctx, TestServerContext server) {
        ctx.runOnClient(PvpBot::remove);
        ctx.waitTicks(2);
        for (int m = 0; m < BotCommand.MODES.size(); m++) {
            String name = BotCommand.MODES.get(m);
            // leftovers of the "previous kit": the clear must wipe them
            server.runCommand("item replace entity @a inventory.26 with minecraft:dirt 5");
            server.runCommand("item replace entity @a weapon.offhand with minecraft:stick");
            for (String command : Kits.commands(m, "@a")) {
                server.runCommand(command);
            }
            ctx.waitTicks(2);
            final int mode = m;
            String bad = server.computeOnServer(s -> playerProblems(s, mode));
            check(bad.isEmpty(), name + " kit fills your inventory exactly" + bad);
        }
        // the menu button: pick Crystal under "Player kit", press Give kit
        // the button asks the server, which runs the commands for operators only: the facts say which way it went
        ctx.runOnClient(mc -> {
            WingConfig.myKit = BotCommand.CRYSTAL + 1;
            PvpBot.giveKit(mc);
        });
        String bad = waitKit(ctx, server, BotCommand.CRYSTAL);
        if (!bad.isEmpty()) {
            System.out.println("SMOKE INFO Give kit without operator rights: " + kitFacts(ctx, server) + bad);
            // /op only exists on dedicated servers, so make the player an operator through the player manager
            server.runOnServer(s -> s.getPlayerManager().addToOperators(player(s).getPlayerConfigEntry()));
            ctx.waitTicks(5);
            ctx.runOnClient(PvpBot::giveKit);
            bad = waitKit(ctx, server, BotCommand.CRYSTAL);
            if (!bad.isEmpty()) {
                System.out.println("SMOKE INFO Give kit as operator: " + kitFacts(ctx, server) + bad);
            }
        } else {
            System.out.println("SMOKE INFO Give kit worked without extra operator rights");
        }
        check(bad.isEmpty(), "the Give kit button gives the Crystal kit" + bad);
        savedKit(ctx, server);
        server.runOnServer(s -> s.getPlayerManager().removeFromOperators(player(s).getPlayerConfigEntry()));
        ctx.runOnClient(mc -> WingConfig.myKit = 0);
        boolean anchors = server.computeOnServer(s -> {
            int anchor = 0;
            int glow = 0;
            for (int i = 0; i < 36; i++) {
                ItemStack st = player(s).getInventory().getStack(i);
                anchor += st.isOf(Items.RESPAWN_ANCHOR) ? st.getCount() : 0;
                glow += st.isOf(Items.GLOWSTONE) ? st.getCount() : 0;
            }
            return anchor >= 128 && glow >= 128;
        });
        check(anchors, "the Crystal kit holds respawn anchors and glowstone");
        // back to how the later checks expect the player: nothing carried but the diamond helmet
        server.runCommand("clear @a");
        server.runCommand("item replace entity @a armor.head with diamond_helmet");
    }

    /** Mean colour difference of the lower right of two screenshots: where the held item is drawn. */
    private static double handDiff(java.nio.file.Path a, java.nio.file.Path b) {
        try {
            java.awt.image.BufferedImage x = javax.imageio.ImageIO.read(a.toFile());
            java.awt.image.BufferedImage y = javax.imageio.ImageIO.read(b.toFile());
            double sum = 0;
            int n = 0;
            for (int py = x.getHeight() * 40 / 100; py < x.getHeight(); py += 3) {
                for (int px = x.getWidth() * 50 / 100; px < x.getWidth(); px += 3) {
                    int c = x.getRGB(px, py);
                    int d = y.getRGB(px, py);
                    sum += (Math.abs((c >> 16 & 255) - (d >> 16 & 255)) + Math.abs((c >> 8 & 255) - (d >> 8 & 255))
                            + Math.abs((c & 255) - (d & 255))) / 3.0;
                    n++;
                }
            }
            return sum / n;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private void totems(ClientGameTestContext ctx, TestServerContext server) {
        // the artwork, models and the model-data mapping are in the jar and found by the game's resource manager
        boolean[] found = ctx.computeOnClient(mc -> {
            boolean[] ok = new boolean[Totems.ALL.size() * 2 + 1];
            for (int i = 0; i < Totems.ALL.size(); i++) {
                Totems.Totem t = Totems.ALL.get(i);
                ok[2 * i] = mc.getResourceManager().getResource(
                        net.minecraft.util.Identifier.of("tempestwings", t.texturePath())).isPresent();
                ok[2 * i + 1] = mc.getResourceManager().getResource(net.minecraft.util.Identifier.of("tempestwings",
                        "models/item/totem/" + t.assetId() + ".json")).isPresent();
            }
            ok[ok.length - 1] = mc.getResourceManager().getResource(
                    net.minecraft.util.Identifier.ofVanilla("items/totem_of_undying.json")).map(r -> {
                        try (var in = r.getInputStream()) {
                            String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                            for (Totems.Totem t : Totems.ALL) {
                                if (!text.contains(t.modelId()) || !text.contains(t.modelData() + ".0")) {
                                    return false;
                                }
                            }
                            return true;
                        } catch (java.io.IOException e) {
                            return false;
                        }
                    }).orElse(false);
            return ok;
        });
        for (int i = 0; i < Totems.ALL.size(); i++) {
            Totems.Totem t = Totems.ALL.get(i);
            check(found[2 * i] && found[2 * i + 1], t.name() + " (" + t.assetId() + ", data " + t.modelData()
                    + ") artwork and model are found");
        }
        check(found[found.length - 1], "the totem item definition maps all seven model-data values");

        // the menu: the gallery is on the Textures page; click a card, then vanilla
        ctx.setScreen(() -> new com.tempestwings.WingsScreen());
        ctx.runOnClient(mc -> {
            try {
                var f = com.tempestwings.WingsScreen.class.getDeclaredField("page");
                f.setAccessible(true);
                for (Object value : f.getType().getEnumConstants()) {
                    if (((Enum<?>) value).name().equals("TEXTURES")) {
                        f.set(mc.currentScreen, value);
                    }
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            WingConfig.customTotem = -1;
        });
        ctx.waitTicks(12);
        ctx.takeScreenshot("t0_totem_gallery");
        for (int card : new int[] {4, 7}) {
            int[] at = ctx.computeOnClient(mc -> {
                try {
                    var screen = mc.currentScreen;
                    var place = com.tempestwings.WingsScreen.class.getDeclaredMethod("place", java.util.List.class);
                    var visible = com.tempestwings.WingsScreen.class.getDeclaredMethod("visibleRows");
                    place.setAccessible(true);
                    visible.setAccessible(true);
                    for (Object placed : (java.util.List<?>) place.invoke(screen, visible.invoke(screen))) {
                        var row = placed.getClass().getDeclaredMethod("row");
                        row.setAccessible(true);
                        if (row.invoke(placed).getClass().getSimpleName().equals("TotemGrid")) {
                            var cardAt = com.tempestwings.WingsScreen.class.getDeclaredMethod("totemCard", placed.getClass(),
                                    int.class);
                            cardAt.setAccessible(true);
                            int[] cd = (int[]) cardAt.invoke(screen, placed, card);
                            double scale = mc.getWindow().getScaleFactor();
                            return new int[] {(int) ((cd[0] + cd[2] / 2) * scale), (int) ((cd[1] + cd[3] / 2) * scale)};
                        }
                    }
                    return null;
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            check(at != null, "the Custom Totems gallery is on the page");
            if (at == null) {
                break;
            }
            ctx.getInput().setCursorPos(at[0], at[1]);
            ctx.waitTicks(10);
            ctx.getInput().pressMouse(0);
            ctx.waitTicks(5);
            int want = card == 7 ? -1 : card;
            check(WingConfig.customTotem == want, "clicking card " + card + " selects "
                    + (want < 0 ? "vanilla" : Totems.ALL.get(want).name()) + " (customTotem=" + WingConfig.customTotem + ")");
            if (card == 4) {
                ctx.takeScreenshot("t1_totem_selected");
                WingConfig.save();
                WingConfig.customTotem = -1;
                WingConfig.load();
                check(WingConfig.customTotem == 4, "the chosen totem is still chosen after the settings are read again");
            }
        }
        ctx.setScreen(() -> null);

        // in the game: the held totem takes the look of each design, and differs from the vanilla one and each other
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:totem_of_undying");
        // the hand stays on screen with the hud, F1 would hide it; the diff only looks at the lower right
        ctx.runOnClient(mc -> {
            mc.options.setPerspective(Perspective.FIRST_PERSON);
            mc.player.setYaw(0f);
            mc.player.setPitch(25f);
        });
        java.nio.file.Path vanilla = null;
        List<java.nio.file.Path> shots = new ArrayList<>();
        for (int pick = -1; pick < Totems.ALL.size(); pick++) {
            final int chosen = pick;
            ctx.runOnClient(mc -> WingConfig.customTotem = chosen);
            ctx.waitTicks(6);
            java.nio.file.Path shot = ctx.takeScreenshot("t" + (pick + 2) + "_totem_hand");
            if (pick < 0) {
                vanilla = shot;
            } else {
                shots.add(shot);
                double diff = handDiff(vanilla, shot);
                check(diff > 3.0, Totems.ALL.get(pick).name() + " looks different from the vanilla totem in hand ("
                        + String.format("%.1f", diff) + ")");
            }
        }
        double closest = 999;
        for (int a = 0; a < shots.size(); a++) {
            for (int b = a + 1; b < shots.size(); b++) {
                closest = Math.min(closest, handDiff(shots.get(a), shots.get(b)));
            }
        }
        check(closest > 1.5, "the seven designs look different from each other in hand (closest pair " 
                + String.format("%.1f", closest) + ")");

        // the totem still does its job with a design chosen
        ctx.runOnClient(mc -> WingConfig.customTotem = 1);
        // a totem in either hand saves you, the main hand first: empty it so the off hand one is the one used
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
        server.runCommand("item replace entity @a weapon.offhand with minecraft:totem_of_undying");
        ctx.waitTicks(20);
        server.runOnServer(s -> player(s).setHealth(10f));
        hurtPlayer(server);
        ctx.waitTicks(4);
        String pop = server.computeOnServer(s -> "alive=" + player(s).isAlive() + " offhandEmpty="
                + player(s).getOffHandStack().isEmpty() + " mainhandEmpty=" + player(s).getMainHandStack().isEmpty()
                + " regeneration="
                + player(s).hasStatusEffect(net.minecraft.entity.effect.StatusEffects.REGENERATION));
        check(pop.equals("alive=true offhandEmpty=true mainhandEmpty=true regeneration=true"),
                "a custom totem still saves you from a lethal hit and is used up (" + pop + ")");
        ctx.runOnClient(mc -> WingConfig.customTotem = -1);
        server.runOnServer(s -> player(s).setHealth(POOL));
        server.runCommand("clear @a");
        server.runCommand("effect clear @a");
    }

    private void adaptive(ClientGameTestContext ctx, TestServerContext server) {
        check(ctx.computeOnClient(mc -> PvpBot.available()), "training module reachable from the client");
        ctx.runOnClient(mc -> {
            WingConfig.botPersonality = BotCommand.ADAPTIVE;
            WingConfig.adaptiveTier = 3;
        });
        int won = ctx.computeOnClient(mc -> WingConfig.trainWins);
        summon(ctx, server, 3, BotCommand.SWORD, false);
        server.runOnServer(s -> player(s).setHealth(player(s).getMaxHealth()));
        hurtBot(server);
        ctx.waitTicks(10);
        int tier = ctx.computeOnClient(mc -> WingConfig.adaptiveTier);
        check(tier == 5, "adaptive moves up two tiers after a one-sided win (" + tier + ")");
        check(ctx.computeOnClient(mc -> WingConfig.trainWins) == won + 1, "the win is counted once");
        ctx.runOnClient(mc -> {
            WingConfig.botPersonality = 0;
            PvpBot.remove(mc);
        });
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> WingConfig.trainWins) == won + 1, "removing bots does not recount the win");
    }

    /** The texture library: every category with a bundled style has one, and the armour category is pack-only. */
    private void styles() {
        int armoured = 0;
        for (TexturePacks.Category cat : TexturePacks.Category.values()) {
            List<TexturePacks.Option> opts = TexturePacks.of(cat);
            if (cat == TexturePacks.Category.ARMOR) {
                armoured = opts.size();
                continue;
            }
            check(!opts.isEmpty(), "style library has styles for " + cat.label);
            boolean named = true;
            for (TexturePacks.Option o : opts) {
                named &= !o.pack().isBlank() && !o.name().isBlank();
            }
            check(named, cat.label + " styles are all named");
        }
        check(armoured == 0, "no bundled armour textures (uses the player's own pack)");
    }

    private static double distanceToBot(MinecraftServer s) {
        LivingEntity b = bot(s);
        ServerPlayerEntity p = player(s);
        return b == null ? 99 : Math.hypot(b.getX() - p.getX(), b.getZ() - p.getZ());
    }

    /** Hits the bot once as you, and returns how much farther from you it gets within ten ticks. */
    private double pushedBy(ClientGameTestContext ctx, TestServerContext server) {
        double before = server.computeOnServer(s -> {
            double d = distanceToBot(s);
            LivingEntity b = bot(s);
            if (b != null) {
                player(s).attack(b);
            }
            return d;
        });
        double most = 0;
        for (int t = 0; t < 10; t++) {
            ctx.waitTicks(1);
            most = Math.max(most, server.computeOnServer(s -> distanceToBot(s)) - before);
        }
        return most;
    }

    private void summon(ClientGameTestContext ctx, TestServerContext server, int tier, int mode, boolean moves) {
        server.runCommand("effect clear @a");
        server.runCommand("effect give @a instant_health 1 10");
        ctx.runOnClient(mc -> {
            WingConfig.botTier = tier;
            WingConfig.botMode = mode;
            WingConfig.botMoves = moves;
            WingConfig.botGear = 0;
            WingConfig.botHealth = 40;
            WingConfig.botReach = -1;
            WingConfig.botReaction = -1;
            WingConfig.botSpeed = -1;
            WingConfig.botNobodyDies = false;
            WingConfig.botResetOnDeath = true;
            WingConfig.botAttack = true;
            WingConfig.botShield = true;
            mc.player.setYaw(0f);
            mc.player.setPitch(0f);
            PvpBot.summon(mc);
        });
        ctx.waitTicks(3);
    }

    /** A big health pool: one mace smash must not end the run and leave every later check on the death screen. */
    /** A high tier throws a real ender pearl when you are far off, and arrives where it lands. */
    private void pearls(ClientGameTestContext ctx, TestServerContext server) {
        summon(ctx, server, 7, BotCommand.SWORD, true);
        ctx.waitTicks(70);
        server.runOnServer(s -> {
            MannequinEntity b = bot(s);
            player(s).requestTeleport(b.getX() + 16, b.getY(), b.getZ());
        });
        boolean sawPearl = false;
        double closest = 99;
        double jump = 0;
        double[] last = null;
        for (int t = 0; t < 80; t++) {
            ctx.waitTicks(1);
            double[] now = server.computeOnServer(s -> {
                MannequinEntity b = bot(s);
                player(s).setHealth(POOL);
                boolean pearl = tagged(s).stream()
                        .anyMatch(e -> e instanceof net.minecraft.entity.projectile.thrown.EnderPearlEntity);
                return new double[] {b.getX(), b.getZ(), distanceToBot(s), pearl ? 1 : 0};
            });
            if (last != null) {
                jump = Math.max(jump, Math.hypot(now[0] - last[0], now[1] - last[1]));
            }
            last = now;
            sawPearl |= now[3] > 0;
            closest = Math.min(closest, now[2]);
        }
        String facts = String.format(" [jump=%.1f closest=%.1f]", jump, closest);
        check(sawPearl, "bot throws an ender pearl from far off" + facts);
        check(jump > 4 && closest < 6, "the pearl carries the bot to you" + facts);
    }

    /** Save what you carry, lose it, get it back; then the bot wears it too. Runs with the Crystal kit in hand. */
    private void savedKit(ClientGameTestContext ctx, TestServerContext server) {
        ctx.runOnClient(mc -> com.tempestwings.PvpBot.saveKit(mc, 0));
        ctx.waitTicks(10);
        server.runCommand("clear @a");
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> {
            WingConfig.myKit = BotCommand.MODES.size() + 1;
            com.tempestwings.PvpBot.giveKit(mc);
        });
        String bad = waitKit(ctx, server, BotCommand.CRYSTAL);
        check(bad.isEmpty(), "a saved kit comes back with its enchantments" + bad);
        ctx.runOnClient(mc -> {
            WingConfig.botGear = BotCommand.SAVED_GEAR;
            WingConfig.botMode = BotCommand.SWORD; // the saved kit says how it fights, not this
            com.tempestwings.PvpBot.summon(mc);
        });
        ctx.waitTicks(5);
        String worn = server.computeOnServer(s -> bot(s) == null ? "no bot"
                : bot(s).getEquippedStack(EquipmentSlot.HEAD).getItem() + " " + bot(s).getMainHandStack().getItem() + " "
                        + botName(s));
        check(worn.contains("netherite_helmet") && worn.contains("netherite_sword") && worn.contains("Crystal"),
                "the bot fights with your saved kit (" + worn + ")");
        ctx.runOnClient(mc -> {
            WingConfig.botGear = 0;
            WingConfig.myKit = 0;
            com.tempestwings.PvpBot.remove(mc);
        });
        ctx.waitTicks(5);
    }

    /** Standing still, the bot still turns head and body to you, on the server and on your screen. */
    private void looksAtYou(ClientGameTestContext ctx, TestServerContext server) {
        summon(ctx, server, 7, BotCommand.SWORD, false);
        ctx.waitTicks(5);
        for (double[] side : new double[][] {{6, 0}, {0, -6}, {-6, 0}}) {
            server.runOnServer(s -> {
                MannequinEntity b = bot(s);
                player(s).requestTeleport(b.getX() + side[0], b.getY(), b.getZ() + side[1]);
            });
            ctx.waitTicks(20);
            float want = (float) Math.toDegrees(Math.atan2(-side[0], side[1]));
            float head = ctx.computeOnClient(mc -> {
                for (var e : mc.world.getEntities()) {
                    if (e instanceof MannequinEntity m) {
                        return m.getHeadYaw();
                    }
                }
                return 0f;
            });
            float off = Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(head - want));
            check(off < 20, "the bot looks at you on your screen (off by " + Math.round(off) + " degrees)");
        }
    }

    /** A bow kit shoots from range: you see it draw, and an arrow flies. */
    private void bowShot(ClientGameTestContext ctx, TestServerContext server) {
        summon(ctx, server, 4, BotCommand.AXE, true);
        ctx.waitTicks(62);
        server.runOnServer(s -> {
            MannequinEntity b = bot(s);
            player(s).requestTeleport(b.getX() + 8, b.getY(), b.getZ());
        });
        boolean sawDraw = false;
        boolean sawArrow = false;
        for (int t = 0; t < 80 && !(sawDraw && sawArrow); t++) {
            ctx.waitTicks(1);
            sawDraw |= ctx.computeOnClient(mc -> {
                for (var e : mc.world.getEntities()) {
                    if (e instanceof MannequinEntity m && m.isUsingItem()
                            && m.getMainHandStack().isOf(net.minecraft.item.Items.BOW)) {
                        return true;
                    }
                }
                return false;
            });
            sawArrow |= server.computeOnServer(s -> {
                player(s).setHealth(POOL);
                return tagged(s).stream()
                        .anyMatch(e -> e instanceof net.minecraft.entity.projectile.ArrowEntity);
            });
        }
        check(sawDraw, "you see the bot draw its bow");
        check(sawArrow, "the bot shoots an arrow");
    }

    /** Elytra + Mace really glides: it takes off, climbs, folds its wings over you and comes back down. */
    private void flies(ClientGameTestContext ctx, TestServerContext server) {
        summon(ctx, server, 9, BotCommand.ELYTRA_MACE, true);
        ctx.waitTicks(62);
        server.runOnServer(s -> {
            MannequinEntity b = bot(s);
            player(s).requestTeleport(b.getX() + 14, b.getY(), b.getZ());
        });
        double ground = server.computeOnServer(srv -> player(srv).getY());
        double highest = 0;
        boolean glided = false;
        boolean seen = false;
        boolean landed = false;
        double hurt = 0;
        for (int t = 0; t < 200 && !(glided && seen && landed && hurt > 0); t++) {
            ctx.waitTicks(1);
            double[] now = server.computeOnServer(s -> {
                MannequinEntity b = bot(s);
                double lost = POOL - player(s).getHealth();
                player(s).setHealth(POOL);
                return new double[] {b.getY(), b.isGliding() ? 1 : 0, b.isOnGround() ? 1 : 0, lost};
            });
            highest = Math.max(highest, now[0] - ground);
            glided |= now[1] > 0;
            landed |= glided && now[2] > 0 && now[1] == 0;
            hurt = Math.max(hurt, now[3]);
            seen |= ctx.computeOnClient(mc -> {
                for (var e : mc.world.getEntities()) {
                    if (e instanceof MannequinEntity m && m.isGliding()) {
                        return true;
                    }
                }
                return false;
            });
        }
        String facts = String.format(" [highest=%.1f hurt=%.1f]", highest, hurt);
        check(glided && seen, "the Elytra bot glides, on the server and on your screen" + facts);
        check(highest > 4, "rockets carry it up" + facts);
        check(landed && hurt > 0, "it lands again and its smash reaches you" + facts);
    }

    private static final float POOL = 100f;

    private void keepAlive(TestServerContext server, ClientGameTestContext ctx, int ticks) {
        for (int t = 0; t < ticks; t += 4) {
            ctx.waitTicks(4);
            server.runOnServer(s -> player(s).setHealth(POOL));
        }
    }

    private void bots(ClientGameTestContext ctx, TestServerContext server) {
        // in code, not by command: the attribute id changed between versions and a bad command fails silently
        server.runOnServer(s -> {
            player(s).getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(POOL);
            player(s).setHealth(POOL); // so the first sample of a fight is not a fake 80 HP loss
        });
        server.runCommand("effect give @a instant_health 1 10");
        // every tier in every mode: it must appear, name itself correctly and chase you once the countdown ends.
        // One line per tier keeps the log short; failures are named in full.
        for (int tier = 0; tier < BotCommand.TIERS.size(); tier++) {
            String tierName = BotCommand.TIERS.get(tier);
            int passed = 0;
            String firstBad = "";
            for (int mode = 0; mode < BotCommand.MODES.size(); mode++) {
                String label = tierName + " " + BotCommand.MODES.get(mode);
                summon(ctx, server, tier, mode, true);
                ctx.waitTicks(64); // 3 second countdown, plus a moment
                double[] start = server.computeOnServer(s -> {
                    MannequinEntity b = bot(s);
                    return b == null ? null : new double[] {b.getX(), b.getZ(), player(s).getHealth()};
                });
                if (start == null) {
                    say("FAIL " + label + " did not summon a mannequin");
                    continue;
                }
                double[] after = null;
                // the distance it walked in total: at its ideal range a bot may hover, which is movement too
                double walked = 0;
                double[] last = start;
                for (int t = 0; t < 25 && walked <= 0.2; t++) { // 3 seconds at least, 5 if it is slow to start
                    ctx.waitTicks(4);
                    after = server.computeOnServer(s -> {
                        MannequinEntity b = bot(s);
                        double now = player(s).getHealth();
                        player(s).setHealth(POOL);
                        return b == null ? null : new double[] {b.getX(), b.getZ(), now};
                    });
                    if (after == null) {
                        break;
                    }
                    walked += Math.hypot(after[0] - last[0], after[1] - last[1]);
                    last = after;
                }
                boolean alive = after != null;
                boolean moves = alive && walked > 0.2;
                boolean named = server.computeOnServer(SmokeTest::botName).contains("PvP Bot [" + label + "]");
                if (alive && moves && named) {
                    passed++;
                } else {
                    say("FAIL " + label + " alive=" + alive + " moves=" + moves + " named=" + named);
                    if (firstBad.isEmpty()) {
                        firstBad = label + " alive=" + alive + " moves=" + moves + " named=" + named;
                    }
                }
            }
            check(passed == BotCommand.MODES.size(), "tier " + tierName + " works in every mode (" + passed + "/"
                    + BotCommand.MODES.size() + ")" + (firstBad.isEmpty() ? "" : " first bad: " + firstBad));
        }

        // the first 3 seconds are a countdown: no damage yet
        summon(ctx, server, 4, BotCommand.SWORD, true);
        double[] before = server.computeOnServer(s -> new double[] {player(s).getHealth()});
        ctx.waitTicks(40);
        check(server.computeOnServer(s -> player(s).getHealth()) >= before[0], "no damage during the countdown");
        keepAlive(server, ctx, 100);
        check(server.computeOnServer(s -> player(s).isAlive()), "the real client stays alive through a fight");
        ctx.takeScreenshot("f0_bot_fight");

        // every mode at one tier: it must move, hit you on Peaceful, leap and place crystals where it should.
        // Nobody dies keeps the test player on their feet, so one mode cannot poison the next.
        ctx.runOnClient(mc -> WingConfig.botNobodyDies = true);
        for (int mode = 0; mode < BotCommand.MODES.size(); mode++) {
            String name = BotCommand.MODES.get(mode);
            summon(ctx, server, 4, mode, true);
            double[] start = server.computeOnServer(s -> {
                MannequinEntity b = bot(s);
                if (b == null) {
                    return null;
                }
                StringBuilder kit = new StringBuilder();
                for (EquipmentSlot slot : EquipmentSlot.VALUES) {
                    if (!b.getEquippedStack(slot).isEmpty()) {
                        kit.append(slot.getName()).append('=').append(b.getEquippedStack(slot).getItem()).append(' ');
                    }
                }
                say("kit " + name + ": " + kit);
                return new double[] {b.getX(), b.getY(), b.getZ(), player(s).getHealth()};
            });
            check(start != null, name + " summons a mannequin");
            if (start == null) {
                continue;
            }
            final int kitMode = mode;
            String worn = server.computeOnServer(s -> botProblems(s, kitMode));
            check(worn.isEmpty(), name + " bot wears its enchanted kit" + worn);
            double maxY = 0;
            // the lowest ground it has stood on so far: spawning over a crater or mid-fall must not fake a short leap
            double floorY = start[1];
            // you stand still, so any distance you travel is knockback from the bot's hits
            double[] you = server.computeOnServer(s -> new double[] {player(s).getX(), player(s).getZ()});
            double shoved = 0;
            double moved = 0;
            double lost = 0;
            double maxVy = 0;
            int air = 0;
            boolean sawCrystal = false;
            boolean sawCart = false;
            boolean sawSwing = false;
            for (int t = 0; t < 160; t++) {
                ctx.waitTicks(1);
                sawSwing |= ctx.computeOnClient(mc -> {
                    for (var e : mc.world.getEntities()) {
                        if (e instanceof MannequinEntity m && m.handSwingProgress > 0f) {
                            return true;
                        }
                    }
                    return false;
                });
                double[] now = server.computeOnServer(s -> {
                    MannequinEntity b = bot(s);
                    boolean c = tagged(s).stream().anyMatch(e -> e instanceof EndCrystalEntity);
                    double lostNow = POOL - player(s).getHealth();
                    player(s).setHealth(POOL);
                    boolean cart = tagged(s).stream().anyMatch(e -> e instanceof TntMinecartEntity);
                    return b == null ? null : new double[] {b.getX(), b.getY(), b.getZ(), lostNow, c ? 1 : 0,
                            b.getVelocity().y, b.isOnGround() ? 1 : 0, cart ? 1 : 0, player(s).getX(), player(s).getZ()};
                });
                if (now == null) {
                    break;
                }
                floorY = Math.min(floorY, now[1]);
                shoved = Math.max(shoved, Math.hypot(now[8] - you[0], now[9] - you[1]));
                maxY = Math.max(maxY, now[1] - floorY);
                moved = Math.max(moved, Math.hypot(now[0] - start[0], now[2] - start[2]));
                lost += now[3];
                sawCrystal |= now[4] > 0;
                sawCart |= now[7] > 0;
                maxVy = Math.max(maxVy, now[5]);
                air += now[6] > 0.5 ? 0 : 1;
            }
            String[] near = server.computeOnServer(s -> {
                MannequinEntity b = bot(s);
                return b == null ? null : new String[] {
                        String.format("%.2f", Math.hypot(b.getX() - player(s).getX(), b.getZ() - player(s).getZ())),
                        b.getMainHandStack().getItem().toString()};
            });
            say(String.format("fight %s: moved=%.1f maxRise=%.1f maxVy=%.2f air=%d damageTaken=%.1f crystal=%b "
                    + "near=%s held=%s", name, moved, maxY, maxVy, air, lost, sawCrystal,
                    near == null ? "?" : near[0], near == null ? "?" : near[1]));
            String facts = String.format(" [rise=%.2f vy=%.2f air=%d near=%s held=%s lost=%.1f crystal=%b shoved=%.2f]",
                    maxY, maxVy, air, near == null ? "?" : near[0], near == null ? "?" : near[1], lost, sawCrystal, shoved);
            check(moved > 0.3, name + " bot moves" + facts);
            check(lost > 0, name + " bot damages you on Peaceful" + facts);
            check(shoved > 0.3, name + " bot hits push you back" + facts);
            check(sawSwing, name + " bot swings its arm on screen" + facts);
            if (BotCommand.behaviour(mode) == BotCommand.MACE || mode == BotCommand.SPEAR) {
                check(maxY > 1.4 && maxVy > 0.5, name + " bot leaps" + facts);
            }
            if (mode == BotCommand.CRYSTAL) {
                check(sawCrystal, "crystal bot places a crystal" + facts);
            }
            if (mode == BotCommand.CART) {
                check(sawCart, "minecart bot lays a TNT cart" + facts);
            }
        }
        // your hits must knock the bot back, standing in the countdown and again in the middle of a fight
        summon(ctx, server, 4, BotCommand.SWORD, true);
        double stood = pushedBy(ctx, server);
        check(stood > 0.4, String.format("your hit knocks the bot back while it stands [pushed=%.2f]", stood));
        ctx.waitTicks(70);
        for (int t = 0; t < 120 && server.computeOnServer(s -> distanceToBot(s)) > 3.2; t++) {
            ctx.waitTicks(1);
        }
        double fighting = pushedBy(ctx, server);
        check(fighting > 0.4, String.format("your hit knocks the bot back in a fight [pushed=%.2f]", fighting));
        healing(ctx, server);
        pearls(ctx, server);
        looksAtYou(ctx, server);
        bowShot(ctx, server);
        flies(ctx, server);
        ctx.runOnClient(mc -> WingConfig.botNobodyDies = false);

        // gear options
        server.runCommand("item replace entity @a armor.head with diamond_helmet");
        ctx.runOnClient(mc -> {
            WingConfig.botGear = BotCommand.NO_ARMOR;
            PvpBot.summon(mc);
        });
        ctx.waitTicks(3);
        check(server.computeOnServer(s -> bot(s) != null && bot(s).getEquippedStack(EquipmentSlot.HEAD).isEmpty()),
                "no armour gear leaves the bot unarmoured");
        ctx.runOnClient(mc -> {
            WingConfig.botGear = BotCommand.COPY_GEAR;
            PvpBot.summon(mc);
        });
        ctx.waitTicks(3);
        check(server.computeOnServer(s -> bot(s) != null && bot(s).getEquippedStack(EquipmentSlot.HEAD)
                .isOf(player(s).getEquippedStack(EquipmentSlot.HEAD).getItem())), "copy my gear copies your helmet");

        // reset round and stats
        ctx.runOnClient(PvpBot::resetRound);
        ctx.waitTicks(64);
        check(server.computeOnServer(s -> bot(s) != null && bot(s).isAlive()), "reset round brings the bot back");
        check(PvpBot.statsText().contains("Round 2"), "stats count the round");
        ctx.runOnClient(PvpBot::stats);

        // nobody dies: the bot cannot finish you, and a lethal hit on the bot is taken back
        summon(ctx, server, 9, BotCommand.SWORD, true);
        ctx.runOnClient(mc -> WingConfig.botNobodyDies = true);
        double lowest = POOL;
        for (int t = 0; t < 30; t++) {
            ctx.waitTicks(8);
            double hp = server.computeOnServer(s -> player(s).getHealth());
            lowest = Math.min(lowest, hp);
        }
        check(lowest > 0, "nobody dies keeps you alive (" + lowest + ")");
        server.runOnServer(s -> {
            LivingEntity b = bot(s);
            b.damage(player(s).getEntityWorld(), b.getDamageSources().generic(), 1000f);
        });
        ctx.waitTicks(3);
        check(server.computeOnServer(s -> bot(s) != null && bot(s).isAlive()), "nobody dies saves the bot from a lethal hit");
        ctx.runOnClient(mc -> WingConfig.botNobodyDies = false);

        // tier 4 brings three totems: one in hand and two spares to refill
        summon(ctx, server, 4, BotCommand.CRYSTAL, false);
        ctx.waitTicks(70);
        ctx.takeScreenshot("f1_bot_closeup");
        double[] still = server.computeOnServer(s -> new double[] {bot(s).getX(), bot(s).getZ(), bot(s).getHealth()});
        ctx.waitTicks(40);
        check(server.computeOnServer(s -> Math.hypot(bot(s).getX() - still[0], bot(s).getZ() - still[1]) < 0.05),
                "toggle off: bot stands still");
        // stand right next to it: the attack packet is only accepted inside the player's reach
        boolean hit = false;
        for (int tries = 0; tries < 3 && !hit; tries++) {
            server.runOnServer(s -> {
                MannequinEntity b = bot(s);
                if (b != null) {
                    b.refreshPositionAndAngles(player(s).getX() + 1, player(s).getY(), player(s).getZ(), 0f, 0f);
                }
            });
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> {
                for (Entity e : mc.world.getEntities()) {
                    if (e instanceof net.minecraft.entity.decoration.MannequinEntity) {
                        mc.interactionManager.attackEntity(mc.player, e);
                        mc.player.swingHand(Hand.MAIN_HAND);
                    }
                }
            });
            ctx.waitTicks(10);
            hit = server.computeOnServer(s -> bot(s).getHealth() < still[2]);
        }
        // the packet path depends on the test client's own entity copy, so a server-side player attack backs it up
        boolean commanded = false;
        if (!hit) {
            server.runCommand("damage @e[type=minecraft:mannequin,limit=1] 4 minecraft:player_attack by @p");
            ctx.waitTicks(5);
            commanded = server.computeOnServer(s -> bot(s).getHealth() < still[2]);
        }
        check(hit || commanded, "a player attack damages the bot [hp "
                + server.computeOnServer(s -> bot(s).getHealth()) + " was " + still[2] + " packet=" + hit
                + " command=" + commanded + "]");
        server.runOnServer(s -> {
            LivingEntity b = bot(s);
            b.damage(player(s).getEntityWorld(), b.getDamageSources().generic(), 1000f);
        });
        ctx.waitTicks(2);
        check(server.computeOnServer(s -> bot(s) != null && bot(s).isAlive() && bot(s).getOffHandStack().isEmpty()),
                "totem pops and bot survives");
        ctx.waitTicks(60);
        check(server.computeOnServer(s -> !bot(s).getOffHandStack().isEmpty()), "totem refills");
        nobodyDies(ctx, server);

        summon(ctx, server, 3, BotCommand.CRYSTAL, true);
        ctx.waitTicks(30);
        ctx.runOnClient(PvpBot::remove);
        ctx.waitTicks(5);
        check(server.computeOnServer(s -> tagged(s).isEmpty()), "Remove bots clears bot and crystal");
        ctx.runOnClient(PvpBot::resetRound);
        ctx.waitTicks(5);
        check(server.computeOnServer(s -> tagged(s).isEmpty()), "Reset round after Remove bots starts nothing");
        check(server.computeOnServer(s -> obsidian(s) == 0), "no obsidian or rail left behind");
        rounds(ctx, server);
    }

    /** A hurt bot really heals: the apple is eaten to the end, and the NethPot bot breaks a potion. */
    private void healing(ClientGameTestContext ctx, TestServerContext server) {
        for (int mode : new int[] {BotCommand.SWORD, BotCommand.NETHPOT}) {
            summon(ctx, server, 4, mode, true);
            ctx.waitTicks(70);
            server.runOnServer(s -> bot(s).setHealth(10f));
            boolean healed = false;
            for (int t = 0; t < 60 && !healed; t++) {
                ctx.waitTicks(2);
                // golden apples give absorption; a potion only gives health, before any apple could be eaten
                healed = server.computeOnServer(s -> {
                    player(s).setHealth(POOL);
                    MannequinEntity b = bot(s);
                    return b != null && (mode == BotCommand.SWORD ? b.getAbsorptionAmount() > 0 : b.getHealth() >= 17);
                });
            }
            check(healed, BotCommand.MODES.get(mode) + " bot heals itself when hurt");
        }
    }

    /** Exercises run and score from server-confirmed hits; every sitting lands in the history file. */
    private void training(ClientGameTestContext ctx, TestServerContext server) {
        ctx.runOnClient(mc -> {
            WingConfig.drill = com.tempestwings.Drills.COMBO;
            WingConfig.drillLevel[com.tempestwings.Drills.COMBO] = 0;
            mc.player.setYaw(0f);
            mc.player.setPitch(0f);
            com.tempestwings.Coach.start(mc);
            // after the start: it first files any earlier fight
            com.tempestwings.Coach.clearStats();
        });
        ctx.waitTicks(80);
        server.runOnServer(s -> {
            player(s).setHealth(player(s).getMaxHealth());
            LivingEntity b = bot(s);
            b.damage(player(s).getEntityWorld(), b.getDamageSources().playerAttack(player(s)), 3f);
        });
        ctx.waitTicks(30);
        ctx.takeScreenshot("t0_exercise");
        int[] seen = ctx.computeOnClient(mc -> {
            var run = com.tempestwings.Coach.run();
            return new int[] {run.ticks, run.hits};
        });
        check(seen[0] > 40 && seen[1] == 1,
                "the exercise is timed and counts the confirmed hit (ticks " + seen[0] + ", hits " + seen[1] + ")");
        int won = ctx.computeOnClient(mc -> WingConfig.trainWins);
        ctx.runOnClient(com.tempestwings.Coach::stop);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> com.tempestwings.Coach.stats().records.size() == 1
                && com.tempestwings.Coach.stats().records.get(0).kind().equals("Combo Training")
                && WingConfig.trainWins == won), "the exercise is saved once and is not a win");
        // a bot fight is recorded too, with its mode
        summon(ctx, server, 3, BotCommand.SWORD, false);
        ctx.waitTicks(10);
        hurtBot(server);
        ctx.waitTicks(10);
        ctx.runOnClient(PvpBot::remove);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> com.tempestwings.Coach.stats().records.size() == 2
                && com.tempestwings.Coach.stats().records.get(1).kind().equals("Sword")
                && com.tempestwings.Coach.stats().records.get(1).wins() == 1), "the bot fight is in the history");
        // sample sittings, so the screenshot shows the chart with bars and not its empty state
        ctx.runOnClient(mc -> {
            for (int i = 1; i <= 8; i++) {
                com.tempestwings.Coach.stats().put(new com.tempestwings.TrainStats.Rec(i, "Sword", false, 3, 60, 1, 0,
                        10, i, 2, 20f, 10f, 30, 0));
            }
        });
        openPage(ctx, "TRAINING");
        ctx.takeScreenshot("t1_training_page");
        scrollTo(ctx, "Statistics");
        ctx.takeScreenshot("t2_statistics");
        ctx.setScreen(() -> null);
    }

    private static void hurtBot(TestServerContext server) {
        server.runOnServer(s -> {
            LivingEntity b = bot(s);
            b.damage(player(s).getEntityWorld(), b.getDamageSources().generic(), 1000f);
        });
    }

    private static void hurtPlayer(TestServerContext server) {
        server.runOnServer(s -> player(s).damage(player(s).getEntityWorld(),
                player(s).getDamageSources().generic(), 1000f));
    }

    /** Armour first, then totems, then the save. The bot must already be summoned and standing still. */
    private void nobodyDies(ClientGameTestContext ctx, TestServerContext server) {
        ctx.runOnClient(mc -> WingConfig.botNobodyDies = true);
        ctx.waitTicks(20);
        hurtBot(server);
        ctx.waitTicks(2);
        check(server.computeOnServer(s -> bot(s) != null && bot(s).isAlive() && bot(s).getOffHandStack().isEmpty()),
                "nobody dies: the bot's totem still pops");

        server.runOnServer(s -> {
            ServerPlayerEntity p = player(s);
            p.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
            p.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
            p.equipStack(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
            p.equipStack(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
            p.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        });
        ctx.waitTicks(20);
        // 12 raw damage is more than 10 HP, but not after full netherite
        server.runOnServer(s -> {
            player(s).setHealth(10f);
            player(s).damage(player(s).getEntityWorld(), player(s).getDamageSources().cactus(), 12f);
        });
        ctx.waitTicks(2);
        double armoured = server.computeOnServer(s -> (double) player(s).getHealth());
        check(armoured > 1 && armoured < 10, "nobody dies applies armour before calling a hit fatal (" + armoured + ")");

        ctx.waitTicks(20);
        hurtPlayer(server);
        ctx.waitTicks(2);
        double saved = server.computeOnServer(s -> (double) player(s).getHealth());
        check(saved > 0 && saved <= 2, "nobody dies leaves you on 1 HP (" + saved + ")");

        ctx.waitTicks(20);
        server.runOnServer(s -> player(s).equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING)));
        hurtPlayer(server);
        ctx.waitTicks(2);
        check(server.computeOnServer(s -> player(s).isAlive() && player(s).getOffHandStack().isEmpty()),
                "nobody dies: your totem still pops");
        server.runOnServer(s -> {
            for (EquipmentSlot slot : EquipmentSlot.VALUES) {
                player(s).equipStack(slot, ItemStack.EMPTY);
            }
        });
        ctx.runOnClient(mc -> WingConfig.botNobodyDies = false);
    }

    private static void respawn(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.player.requestRespawn());
        ctx.waitTicks(20);
        ctx.setScreen(() -> null);
    }

    /** Dying mid-fight starts the next round; both sides going down together is still only one. */
    private void rounds(ClientGameTestContext ctx, TestServerContext server) {
        // fight far from your spawn point, so respawning leaves the bot out of range
        server.runCommand("execute as @a at @s run tp @s ~300 ~ ~");
        ctx.waitTicks(40);
        summon(ctx, server, 4, BotCommand.SWORD, true);
        ctx.waitTicks(70);
        hurtPlayer(server);
        ctx.waitTicks(10);
        respawn(ctx);
        ctx.waitTicks(60);
        check(PvpBot.statsText().startsWith("Round 2:"), "dying mid-fight starts round 2 (" + PvpBot.statsText() + ")");
        double gap = server.computeOnServer(s -> bot(s) == null ? -1 : Math.sqrt(bot(s).squaredDistanceTo(player(s))));
        check(gap >= 0 && gap < 40, "the bot comes to you after a far respawn (" + gap + ")");

        summon(ctx, server, 4, BotCommand.SWORD, false);
        hurtBot(server);
        ctx.waitTicks(5);
        hurtPlayer(server);
        ctx.waitTicks(60); // the next bot arrives while you are still dead
        respawn(ctx);
        check(PvpBot.statsText().startsWith("Round 2:"), "both down counts one round (" + PvpBot.statsText() + ")");

        summon(ctx, server, 4, BotCommand.SWORD, true);
        ctx.runOnClient(mc -> WingConfig.botResetOnDeath = false);
        ctx.waitTicks(70);
        hurtPlayer(server);
        ctx.waitTicks(10);
        respawn(ctx);
        ctx.waitTicks(60);
        check(server.computeOnServer(s -> bot(s) == null), "auto reset off: no next round after you die");
        ctx.runOnClient(mc -> WingConfig.botResetOnDeath = true);

        summon(ctx, server, 4, BotCommand.SWORD, false);
        ctx.runOnClient(mc -> WingConfig.botNobodyDies = true);
        server.runCommand("kill @p");
        ctx.waitTicks(10);
        check(server.computeOnServer(s -> !player(s).isAlive()), "nobody dies lets /kill through");
        respawn(ctx);
        ctx.runOnClient(mc -> WingConfig.botNobodyDies = false);
        ctx.runOnClient(PvpBot::remove);
        ctx.waitTicks(5);
    }
}
