package com.tempestwings;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.decoration.MannequinEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.slf4j.LoggerFactory;

/** Client side of training: runs the exercises, draws their overlay and records every sitting. */
public final class Coach {
    private Coach() {}

    private static TrainStats stats = new TrainStats();
    /** False when the history file exists but could not be read: then it is never overwritten. */
    private static boolean writable = true;

    private static Drills.Run run;
    private static boolean running;
    private static long runAt;

    /** The latest score of the current bot session, or null. */
    private static Training.Score score;
    private static long scoreAt;
    private static int swingBase;
    private static int seenPresses;
    private static Vec3d last;
    /** A bot session whose late packets must not be counted again. */
    private static int ignore = -1;
    /** True from a bot exercise's start until the next summon from the menu: late rounds are not fights. */
    private static boolean drillRounds;
    private static long savedAt;

    public static void init() {
        try {
            stats = TrainStats.load(file());
        } catch (IOException e) {
            writable = false;
            LoggerFactory.getLogger("tempestclient").warn("Training history is unreadable and left untouched", e);
        }
        ClientPlayNetworking.registerGlobalReceiver(Training.Score.ID, (packet, context) -> onScore(packet));
        ClientTickEvents.END_CLIENT_TICK.register(Coach::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> disconnect());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> disconnect());
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("tempestclient-training.csv");
    }

    public static TrainStats stats() {
        return stats;
    }

    public static void clearStats() {
        // otherwise the fight already counted would be written straight back
        ignore = score == null ? ignore : score.session();
        score = null;
        stats.clear();
        writable = true;
        save();
    }

    private static void save() {
        if (!writable) {
            return;
        }
        try {
            stats.save(file());
        } catch (IOException e) {
            LoggerFactory.getLogger("tempestclient").warn("Could not save the training history", e);
        }
    }

    private static void disconnect() {
        stop(null);
        endSession();
        score = null;
        ignore = -1;
        drillRounds = false;
    }

    // ---- exercises ----
    public static boolean running() {
        return running;
    }

    static boolean drillRounds() {
        return drillRounds;
    }

    /** A summon asked for outside an exercise: rounds count again. */
    static void summonedFromMenu() {
        drillRounds &= running;
    }

    private static boolean botDrill() {
        return running && Drills.bot(run.drill, 0, 100) != null;
    }

    /** The run being played, or the last one for its numbers; null before the first. */
    public static Drills.Run run() {
        return run;
    }

    /** The bot settings the running exercise wants, or null when the menu's own settings apply. */
    static BotCommand.Settings preset() {
        return running ? Drills.bot(run.drill, run.level, speed()) : null;
    }

    private static int speed() {
        return run.drill == Drills.AIM ? WingConfig.drillSpeed : 100;
    }

    public static void start(MinecraftClient mc) {
        if (mc.player == null) {
            return;
        }
        int drill = WingConfig.drill;
        boolean needsBot = Drills.bot(drill, 0, 100) != null;
        if (needsBot && !PvpBot.available()) {
            mc.player.sendMessage(Text.literal("This exercise needs the practice bot: not on this server"), true);
            return;
        }
        stop(mc);
        if (needsBot) {
            endSession(); // Reaction needs no bot, so a fight in progress keeps being recorded beside it
        }
        run = new Drills.Run(drill, WingConfig.drillLevel[drill], new Random());
        running = true;
        runAt = System.currentTimeMillis();
        seenPresses = HudOverlay.attackPresses;
        last = null;
        if (needsBot) {
            ignore = score == null ? ignore : score.session();
            score = null;
            drillRounds = true;
            PvpBot.summon(mc);
        }
    }

    public static void stop(MinecraftClient mc) {
        if (!running) {
            return;
        }
        boolean bot = botDrill();
        running = false;
        int seconds = run.drill == Drills.REACTION ? (int) ((System.currentTimeMillis() - runAt) / 1000) : run.ticks / 20;
        if (run.swings > 0 || run.hits > 0 || seconds >= 10) { // a confirmed hit counts even if no press was sampled
            stats.put(new TrainStats.Rec(runAt, Drills.NAMES[run.drill], true, run.level, seconds, 0, 0, run.swings,
                    run.hits, run.taken, !bot || score == null ? 0 : score.dealt(),
                    !bot || score == null ? 0 : score.received(),
                    0, run.score()));
            save();
        }
        if (bot) {
            ignore = score == null ? ignore : score.session();
            score = null;
            if (mc != null) {
                PvpBot.remove(mc);
            }
        }
    }

    /** Zeroes the numbers of the running exercise and starts it over. */
    public static void restart(MinecraftClient mc) {
        if (running) {
            if (botDrill()) {
                ignore = score == null ? ignore : score.session(); // thrown away, not a bot fight
                score = null;
            }
            running = false;
            start(mc);
        } else {
            run = null;
        }
    }

    // ---- recording ----
    private static void onScore(Training.Score next) {
        if (next.session() == ignore) {
            return;
        }
        boolean fresh = score == null || score.session() != next.session();
        if (botDrill()) {
            run.score(next.hits() - (fresh ? 0 : score.hits()), next.crits() - (fresh ? 0 : score.crits()),
                    next.botHits() - (fresh ? 0 : score.botHits()), next.blocked() - (fresh ? 0 : score.blocked()));
            score = next;
            return;
        }
        if (fresh) {
            endSession();
            scoreAt = System.currentTimeMillis();
            swingBase = HudOverlay.attackPresses;
        }
        score = next;
        if (System.currentTimeMillis() - savedAt > 30_000) {
            endSession(); // a crash mid-fight loses half a minute at most
        }
    }

    /** Writes the bot fight so far; called again for the same fight it replaces its own record. */
    static void endSession() {
        Training.Score s = score;
        if (s == null || botDrill()) {
            return;
        }
        int swings = HudOverlay.attackPresses - swingBase;
        if (swings == 0 && s.wins() + s.losses() == 0) {
            return;
        }
        stats.put(new TrainStats.Rec(scoreAt, BotCommand.MODES.get(BotCommand.clamp(s.mode(), BotCommand.MODES)), false,
                s.tier(), (int) ((System.currentTimeMillis() - scoreAt) / 1000), s.wins(), s.losses(), swings,
                s.hits(), s.botHits(), s.dealt(), s.received(), s.fightTicks() / 20, 0));
        savedAt = System.currentTimeMillis();
        save();
    }

    private static void tick(MinecraftClient mc) {
        if (!running || mc.player == null) {
            return;
        }
        if (run.drill == Drills.REACTION) {
            return; // timed by the frame, below
        }
        for (; seenPresses < HudOverlay.attackPresses; seenPresses++) {
            run.swing();
        }
        MannequinEntity bot = bot(mc);
        Vec3d at = mc.player.getEntityPos();
        Vec3d moved = last == null ? Vec3d.ZERO : at.subtract(last);
        last = at;
        if (bot == null || mc.currentScreen != null) {
            return; // nothing is measured without the bot, or while a menu is open
        }
        double yaw = Math.toRadians(mc.player.getYaw());
        double forward = -Math.sin(yaw) * moved.x + Math.cos(yaw) * moved.z;
        double right = -Math.cos(yaw) * moved.x - Math.sin(yaw) * moved.z;
        Vec3d eye = mc.player.getEyePos();
        boolean aimed = bot.getBoundingBox().raycast(eye, eye.add(mc.player.getRotationVec(1f).multiply(8))).isPresent();
        run.sample(aimed, forward, right);
    }

    private static MannequinEntity bot(MinecraftClient mc) {
        for (var e : mc.world.getEntities()) {
            if (e instanceof MannequinEntity m && m.getCustomName() != null
                    && m.getCustomName().getString().startsWith("PvP Bot")) {
                return m;
            }
        }
        return null;
    }

    public static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!running || mc.player == null) {
            return;
        }
        if (mc.options.hudHidden) {
            seenPresses = HudOverlay.attackPresses; // no cue was on screen: these are not reactions
            return;
        }
        if (run.drill == Drills.REACTION) {
            long now = System.currentTimeMillis();
            if (mc.currentScreen == null) {
                for (; seenPresses < HudOverlay.attackPresses; seenPresses++) {
                    run.swing();
                    run.cuePress(now);
                }
                run.cueTick(now);
            }
        }
        var tr = mc.textRenderer;
        int cx = ctx.getScaledWindowWidth() / 2;
        String[] lines = {Drills.NAMES[run.drill] + " - " + Drills.LEVELS[run.level], run.stats(),
                Drills.bot(run.drill, run.level, 100) != null && bot(mc) == null
                        ? "Waiting for the practice bot " + PvpBot.kitNotice() : run.tip()};
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, tr.getWidth(line));
        }
        Ui.hud(ctx, cx - width / 2 - 6, 4, width + 12, 34, 0x90000000);
        for (int i = 0; i < lines.length; i++) {
            ctx.drawCenteredTextWithShadow(tr, lines[i], cx, 7 + 10 * i, i == 0 ? Ui.accent() : 0xFFFFFFFF);
        }
        if (run.drill == Drills.REACTION && run.cue != Drills.Run.CUE_NONE) {
            boolean go = run.cue == Drills.Run.CUE_GO;
            int cy = ctx.getScaledWindowHeight() / 2 - 40;
            Ui.rrect(ctx, cx - 30, cy - 12, 60, 24, 8, go ? 0xE022A04A : 0xE0B02A2A);
            if (Ui.glass()) {
                Ui.shine(ctx, cx - 30, cy - 12, 60, 24, 8, 1f, 1f);
            }
            ctx.drawCenteredTextWithShadow(tr, go ? "NOW!" : "WAIT", cx, cy - 4, 0xFFFFFFFF);
        }
    }
}
