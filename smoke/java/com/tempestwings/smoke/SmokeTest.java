package com.tempestwings.smoke;

import java.util.ArrayList;
import java.util.List;

import com.tempestwings.BotCommand;
import com.tempestwings.PvpBot;
import com.tempestwings.WingConfig;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.block.Blocks;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.decoration.MannequinEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

public class SmokeTest implements FabricClientGameTest {
    private static void say(String s) {
        System.out.println("SMOKE " + s);
    }

    private static final List<String> FAILURES = new ArrayList<>();

    private static void check(boolean ok, String what) {
        say((ok ? "PASS " : "FAIL ") + what);
        if (!ok) {
            FAILURES.add(what);
        }
    }

    private static ServerPlayerEntity player(MinecraftServer s) {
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

    private static MannequinEntity bot(MinecraftServer s) {
        for (Entity e : tagged(s)) {
            if (e instanceof MannequinEntity m) {
                return m;
            }
        }
        return null;
    }

    private static int obsidian(MinecraftServer s) {
        int n = 0;
        BlockPos at = player(s).getBlockPos();
        for (BlockPos p : BlockPos.iterate(at.add(-12, -2, -12), at.add(12, 4, 12))) {
            if (player(s).getEntityWorld().getBlockState(p).isOf(Blocks.OBSIDIAN)) {
                n++;
            }
        }
        return n;
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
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
            bots(ctx, server);
            menu(ctx);
            say("DONE");
        }
        // thrown at the end so one run reports every failed check
        if (!FAILURES.isEmpty()) {
            throw new AssertionError("smoke checks failed: " + FAILURES);
        }
    }

    private static boolean hudClean(net.minecraft.client.MinecraftClient mc) {
        int n = com.tempestwings.HudOverlay.NAMES.length;
        int[][] r = new int[n][];
        for (int i = 0; i < n; i++) {
            r[i] = new int[] {com.tempestwings.HudOverlay.x(mc, i), com.tempestwings.HudOverlay.y(mc, i),
                    com.tempestwings.HudOverlay.width(mc, i), com.tempestwings.HudOverlay.height(mc, i)};
            for (int j = 0; j < i; j++) {
                if (r[i][0] < r[j][0] + r[j][2] && r[j][0] < r[i][0] + r[i][2]
                        && r[i][1] < r[j][1] + r[j][3] && r[j][1] < r[i][1] + r[i][3]) {
                    say("overlap " + com.tempestwings.HudOverlay.NAMES[j] + " / " + com.tempestwings.HudOverlay.NAMES[i]);
                    return false;
                }
            }
        }
        return true;
    }

    private void hud(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> java.util.Arrays.fill(WingConfig.hudOn, true));
        ctx.getInput().holdKey(o -> o.forwardKey);
        ctx.getInput().holdKey(o -> o.attackKey);
        ctx.waitTicks(5);
        ctx.takeScreenshot("h0_hud_default");
        ctx.getInput().releaseKey(o -> o.forwardKey);
        ctx.getInput().releaseKey(o -> o.attackKey);
        check(ctx.computeOnClient(SmokeTest::hudClean), "default HUD boxes do not overlap");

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
        ctx.setScreen(() -> null);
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
        ctx.takeScreenshot("d2_stopped_blur_on");
        check(ctx.computeOnClient(mc -> mc.getShaderLoader().loadPostEffect(
                net.minecraft.util.Identifier.of("tempestwings", "motion_blur_5"),
                net.minecraft.client.render.DefaultFramebufferSet.MAIN_ONLY) != null), "blur post effect loads");
        ctx.runOnClient(mc -> {
            WingConfig.motionBlur = false;
            mc.options.hudHidden = false;
        });
        server.runCommand("execute at @a run fill ~-12 ~ ~14 ~12 ~7 ~14 air");
    }

    private void summon(ClientGameTestContext ctx, TestServerContext server, int level, int mode, boolean moves) {
        server.runCommand("effect clear @a");
        server.runCommand("effect give @a instant_health 1 10");
        ctx.runOnClient(mc -> {
            WingConfig.botLevel = level;
            WingConfig.botMode = mode;
            WingConfig.botMoves = moves;
            WingConfig.botGear = 0;
            WingConfig.botHealth = 40;
            mc.player.setYaw(0f);
            mc.player.setPitch(0f);
            PvpBot.summon(mc);
        });
        ctx.waitTicks(3);
    }

    private void bots(ClientGameTestContext ctx, TestServerContext server) {
        for (int mode = 0; mode < BotCommand.MODES.size(); mode++) {
            String name = BotCommand.MODES.get(mode);
            summon(ctx, server, 2, mode, true);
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
            double maxY = 0;
            double moved = 0;
            double lost = 0;
            boolean sawCrystal = false;
            for (int t = 0; t < 50; t++) {
                ctx.waitTicks(4);
                double[] now = server.computeOnServer(s -> {
                    MannequinEntity b = bot(s);
                    boolean c = tagged(s).stream().anyMatch(e -> e instanceof EndCrystalEntity);
                    double lostNow = 20 - player(s).getHealth();
                    player(s).setHealth(20f);
                    return b == null ? null : new double[] {b.getX(), b.getY(), b.getZ(), lostNow, c ? 1 : 0};
                });
                if (now == null) {
                    break;
                }
                maxY = Math.max(maxY, now[1] - start[1]);
                moved = Math.max(moved, Math.hypot(now[0] - start[0], now[2] - start[2]));
                lost += now[3];
                sawCrystal |= now[4] > 0;
            }
            say(String.format("fight %s: moved=%.1f maxRise=%.1f damageTaken=%.1f crystal=%b", name, moved, maxY, lost,
                    sawCrystal));
            check(moved > 0.3, name + " bot moves");
            check(lost > 0, name + " bot damages you on Peaceful");
            if (mode == BotCommand.MACE || mode == BotCommand.SPEAR) {
                check(maxY > 2, name + " bot leaps");
            }
            if (mode == BotCommand.CRYSTAL) {
                check(sawCrystal, "crystal bot places a crystal");
            }
        }

        for (int level : new int[] {0, 3}) {
            summon(ctx, server, level, BotCommand.SWORD, true);
            double lost = 0;
            for (int t = 0; t < 40; t++) {
                ctx.waitTicks(5);
                lost += server.computeOnServer(s -> {
                    double d = 20 - player(s).getHealth();
                    player(s).setHealth(20f);
                    return d;
                });
            }
            say(String.format("difficulty %s: damage in 10s=%.1f", BotCommand.LEVELS.get(level), lost));
        }

        summon(ctx, server, 1, BotCommand.CRYSTAL, false);
        ctx.waitTicks(20);
        ctx.takeScreenshot("f_bot_closeup");
        double[] still = server.computeOnServer(s -> new double[] {bot(s).getX(), bot(s).getZ(), bot(s).getHealth()});
        ctx.waitTicks(40);
        check(server.computeOnServer(s -> Math.hypot(bot(s).getX() - still[0], bot(s).getZ() - still[1]) < 0.05),
                "toggle off: bot stands still");
        ctx.runOnClient(mc -> {
            for (Entity e : mc.world.getEntities()) {
                if (e instanceof net.minecraft.entity.decoration.MannequinEntity) {
                    mc.interactionManager.attackEntity(mc.player, e);
                    mc.player.swingHand(Hand.MAIN_HAND);
                }
            }
        });
        ctx.waitTicks(10);
        check(server.computeOnServer(s -> bot(s).getHealth() < still[2]), "your attack damages the bot");
        server.runOnServer(s -> {
            LivingEntity b = bot(s);
            b.damage(player(s).getEntityWorld(), b.getDamageSources().generic(), 1000f);
        });
        ctx.waitTicks(2);
        check(server.computeOnServer(s -> bot(s) != null && bot(s).isAlive() && bot(s).getOffHandStack().isEmpty()),
                "totem pops and bot survives");
        ctx.waitTicks(40);
        check(server.computeOnServer(s -> !bot(s).getOffHandStack().isEmpty()), "totem refills");

        summon(ctx, server, 3, BotCommand.CRYSTAL, true);
        ctx.waitTicks(30);
        ctx.runOnClient(PvpBot::remove);
        ctx.waitTicks(5);
        check(server.computeOnServer(s -> tagged(s).isEmpty()), "Remove bots clears bot and crystal");
        check(server.computeOnServer(s -> obsidian(s) == 0), "no obsidian left behind");
    }
}
