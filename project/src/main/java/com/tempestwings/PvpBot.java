package com.tempestwings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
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
        ClientPlayNetworking.registerGlobalReceiver(Training.KitReply.ID, (packet, context) -> onKitReply(packet));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            status = Training.Status.NONE;
            slots = new int[0];
            notice = "";
            pending = null;
            last = null;
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (pending != null && ++waited > REPLY_TICKS) {
                pending = null;
                notice = "No reply from the server: nothing is confirmed";
            }
        });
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
        // exercise rounds are not fights: they stay out of the all-time record
        boolean drill = Coach.drillRounds();
        int won = drill ? 0 : Math.max(0, next.wins() - status.wins());
        int lost = drill ? 0 : Math.max(0, next.losses() - status.losses());
        if (!next.active()) {
            Coach.endSession();
        }
        status = next;
        if (!drill && WingConfig.botPersonality == BotCommand.ADAPTIVE && next.tier() >= 0) {
            WingConfig.adaptiveTier = next.tier();
        }
        if (won + lost > 0) {
            WingConfig.trainWins += won;
            WingConfig.trainLosses += lost;
        }
        WingConfig.save();
    }

    private static BotCommand.Settings settings() {
        BotCommand.Settings drill = Coach.preset();
        return drill != null ? drill : new BotCommand.Settings(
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
        Coach.summonedFromMenu();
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

    // ---- saved kits: what the server last said, and what is still on the way ----
    /** A vanilla client packet tops out at 32767 bytes. */
    private static final int MAX_IMPORT = 32000;
    private static final int REPLY_TICKS = 200;
    private static int[] slots = new int[0];
    private static String notice = "";
    private static Training.KitAction pending;
    private static int pendingArg;
    private static int waited;
    private static Training.KitReply last;

    /** The latest thing the server (or a kit file) had to say. */
    public static String kitNotice() {
        return notice;
    }

    /** Empty, Saved, Saving, Loading, Restored or Error, for the menu. */
    public static String kitState(int slot) {
        if (!ClientPlayNetworking.canSend(Training.KitRequest.ID)) {
            return "Not on this server";
        }
        if (pending != null && pendingArg == slot && pending != Training.KitAction.LIST
                && pending != Training.KitAction.GIVE_MODE) {
            return pending == Training.KitAction.SAVE ? "Saving..." : "Loading...";
        }
        if (slot >= slots.length) {
            return "Unknown";
        }
        boolean mine = last != null && last.arg() == slot && last.action() != null
                && last.action() != Training.KitAction.LIST && last.action() != Training.KitAction.GIVE_MODE;
        if (mine && !last.ok()) {
            return "Error: see the message";
        }
        if (slots[slot] == -2) {
            return "Error: unreadable file";
        }
        if (slots[slot] < 0) {
            return "Empty";
        }
        String done = mine && last.action() == Training.KitAction.GIVE ? "Restored" : "Saved";
        return done + " (" + slots[slot] + " stacks)";
    }

    /** Asks for the state of the saved kits; the menu does this when it opens. */
    public static void refreshKits() {
        if (MinecraftClient.getInstance().player != null && pending == null
                && ClientPlayNetworking.canSend(Training.KitRequest.ID)) {
            request(Training.KitAction.LIST, 0, new NbtCompound());
        }
    }

    private static void request(Training.KitAction action, int arg, NbtCompound data) {
        pending = action;
        pendingArg = arg;
        waited = 0;
        last = null;
        ClientPlayNetworking.send(new Training.KitRequest(action, arg, data));
    }

    private static void onKitReply(Training.KitReply reply) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (reply.slots().length > 0) {
            slots = reply.slots();
        }
        if (reply.action() != null && reply.action() == pending) {
            pending = null;
            last = reply;
        }
        if (!reply.message().isEmpty()) {
            notice = reply.message();
            // the menu row may cut a long reason short, so failures also go to chat
            if (!reply.ok() && reply.action() != null && reply.action() != Training.KitAction.LIST && mc.player != null) {
                mc.player.sendMessage(Text.literal(reply.message()), false);
            }
        }
        if (reply.ok() && reply.action() == Training.KitAction.EXPORT) {
            Path file = kitFile(reply.arg());
            try {
                Files.createDirectories(file.getParent());
                Loadout.writeAtomically(reply.data(), file);
                notice = "Exported to tempestclient/kits/" + file.getFileName();
            } catch (IOException e) {
                notice = "Export failed: " + e.getMessage();
            }
        }
    }

    public static Path kitFile(int slot) {
        return FabricLoader.getInstance().getGameDir().resolve("tempestclient").resolve("kits")
                .resolve("kit-" + (slot + 1) + ".nbt");
    }

    /** True when the server answers kit requests; otherwise says why in the menu and on screen. */
    private static boolean kitsReachable(MinecraftClient mc) {
        if (mc.player == null) {
            return false;
        }
        if (ClientPlayNetworking.canSend(Training.KitRequest.ID)) {
            return true;
        }
        notice = ClientPlayNetworking.canSend(Training.Request.ID)
                ? "This server runs an older TEMPEST: update it" : "This server has no TEMPEST training module";
        mc.player.sendMessage(Text.literal(notice), true);
        return false;
    }

    /** Stores what you carry and wear as saved kit {@code slot}. */
    public static void saveKit(MinecraftClient mc, int slot) {
        if (kitsReachable(mc)) {
            request(Training.KitAction.SAVE, slot, new NbtCompound());
        }
    }

    /**
     * Replaces your whole inventory with your chosen kit. The server does it only if you have cheats or operator
     * rights.
     */
    public static void giveKit(MinecraftClient mc) {
        if (!kitsReachable(mc)) {
            return;
        }
        int mine = WingConfig.myKit - 1; // -1 is "match bot mode", which follows the bot's mode or saved kit
        int saved = mine >= 0 ? mine - BotCommand.MODES.size() : BotCommand.savedSlot(WingConfig.botGear);
        if (saved >= 0) {
            request(Training.KitAction.GIVE, saved, new NbtCompound());
        } else {
            request(Training.KitAction.GIVE_MODE, mine >= 0 ? mine : WingConfig.botMode, new NbtCompound());
        }
    }

    /** Writes saved kit {@code slot} to a file in the game folder. */
    public static void exportKit(MinecraftClient mc, int slot) {
        if (kitsReachable(mc)) {
            request(Training.KitAction.EXPORT, slot, new NbtCompound());
        }
    }

    /** Reads that file back into saved kit {@code slot}; the server checks every item. */
    public static void importKit(MinecraftClient mc, int slot) {
        if (!kitsReachable(mc)) {
            return;
        }
        Path file = kitFile(slot);
        try {
            if (!Files.exists(file)) {
                notice = "No file at tempestclient/kits/" + file.getFileName();
                return;
            }
            NbtCompound data = NbtIo.readCompressed(file, NbtSizeTracker.of(4L << 20));
            if (Training.wireSize(data) > MAX_IMPORT) {
                notice = "That kit is too large to send to a server";
                return;
            }
            request(Training.KitAction.IMPORT, slot, data);
        } catch (IOException | RuntimeException e) {
            notice = "Could not read " + file.getFileName() + ": it is damaged";
        }
    }
}
