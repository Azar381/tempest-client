package com.tempestwings;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/**
 * Client half of the training system. It only sends requests and shows what comes back: the opponent lives on the
 * server ({@link TrainingServer}), so a server without TEMPEST has no practice bot.
 */
public final class PvpBot {
    private PvpBot() {}

    private static Training.Status status = Training.Status.NONE;
    private static BotCommand.Settings sent;

    /** Call once at startup. */
    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Training.Status.ID, (packet, context) -> onStatus(packet));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> status = Training.Status.NONE);
        // technique switches and tuning sliders apply to the bot you are already fighting
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (status.active() && mc.player != null && !settings().equals(sent)) {
                send(mc, Training.Action.UPDATE);
            }
        });
    }

    public static boolean available() {
        return MinecraftClient.getInstance().player != null && ClientPlayNetworking.canSend(Training.Request.ID);
    }

    public static Training.Status status() {
        return status;
    }

    private static void onStatus(Training.Status next) {
        // wins and losses restart with each summon: add only what is new to the all-time totals
        int won = Math.max(0, next.wins() - status.wins());
        int lost = Math.max(0, next.losses() - status.losses());
        status = next;
        if (WingConfig.botPersonality == BotCommand.ADAPTIVE && next.tier() >= 0) {
            WingConfig.adaptiveTier = next.tier();
        }
        if (won + lost > 0) {
            WingConfig.trainWins += won;
            WingConfig.trainLosses += lost;
        }
        WingConfig.save();
    }

    private static BotCommand.Settings settings() {
        return new BotCommand.Settings(
                BotCommand.personalityTier(WingConfig.botPersonality, WingConfig.botTier, WingConfig.adaptiveTier),
                WingConfig.botMode, WingConfig.botGear, WingConfig.botHealth,
                WingConfig.botPersonality == BotCommand.ADAPTIVE, WingConfig.botReach, WingConfig.botReaction,
                WingConfig.botSpeed, WingConfig.botToggles());
    }

    private static void send(MinecraftClient mc, Training.Action action) {
        if (mc.player == null) {
            return;
        }
        if (!ClientPlayNetworking.canSend(Training.Request.ID)) {
            mc.player.sendMessage(Text.literal("This server has no TEMPEST training module"), true);
            return;
        }
        sent = settings();
        ClientPlayNetworking.send(new Training.Request(action, sent));
    }

    public static void summon(MinecraftClient mc) {
        send(mc, Training.Action.SUMMON);
    }

    /** Starts another round with the same settings. */
    public static void resetRound(MinecraftClient mc) {
        send(mc, Training.Action.RESET);
    }

    public static void remove(MinecraftClient mc) {
        send(mc, Training.Action.REMOVE);
    }

    /** Prints this round's numbers in chat. */
    public static void stats(MinecraftClient mc) {
        send(mc, Training.Action.STATS);
    }

    /** This round's numbers from the integrated server (singleplayer only; remote clients get {@link #status}). */
    public static String statsText() {
        return PracticeBot.statsLine();
    }

    /** Stores what you carry and wear as saved kit {@code slot}. */
    public static void saveKit(MinecraftClient mc, int slot) {
        if (mc.player == null) {
            return;
        }
        if (!ClientPlayNetworking.canSend(Training.Request.ID)) {
            mc.player.sendMessage(Text.literal("This server has no TEMPEST training module"), true);
            return;
        }
        int[] values = settings().toArray();
        values[2] = BotCommand.SAVED_GEAR + slot;
        ClientPlayNetworking.send(new Training.Request(Training.Action.SAVE, BotCommand.Settings.of(values)));
    }

    /**
     * Replaces your whole inventory with your chosen kit. The server runs vanilla /clear and /item replace for you, and
     * only if you have cheats or operator rights.
     */
    public static void giveKit(MinecraftClient mc) {
        if (mc.player == null) {
            return;
        }
        if (!ClientPlayNetworking.canSend(Training.Request.ID)) {
            mc.player.sendMessage(Text.literal("This server has no TEMPEST training module"), true);
            return;
        }
        int[] values = settings().toArray();
        int mine = WingConfig.myKit - 1; // -1 is "match bot mode", which keeps the bot's mode and saved kit
        if (mine >= BotCommand.MODES.size()) {
            values[2] = BotCommand.SAVED_GEAR + mine - BotCommand.MODES.size();
        } else if (mine >= 0) {
            values[1] = mine;
            values[2] = 0;
        }
        ClientPlayNetworking.send(new Training.Request(Training.Action.KIT, BotCommand.Settings.of(values)));
    }
}
