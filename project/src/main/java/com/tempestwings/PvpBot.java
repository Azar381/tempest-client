package com.tempestwings;

import java.util.UUID;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * Menu side of the practice bot. The bot itself ({@link PracticeBot}) runs on your own singleplayer server; this
 * class only hands requests over to the server thread. It is refused on any server you did not host alone.
 */
public final class PvpBot {
    private PvpBot() {}

    /** Hooks the bot into the integrated server. Call once at startup. */
    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(PracticeBot::tick);
        // takes the bot and its obsidian out of the world before it is saved
        ServerLifecycleEvents.SERVER_STOPPING.register(PracticeBot::clear);
        // hit stats and shield hits
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                PracticeBot.allowDamage(entity, source, amount));
        // "nobody dies": fires after armour and before totems
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
                PracticeBot.allowDeath(entity, source));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> PracticeBot.onDeath(entity));
    }

    public static void summon(MinecraftClient mc) {
        if (!allowed(mc)) {
            return;
        }
        MinecraftServer server = mc.getServer();
        UUID owner = mc.player.getUuid();
        int tier = WingConfig.botTier;
        int mode = WingConfig.botMode;
        int gear = WingConfig.botGear;
        float health = WingConfig.botHealth;
        server.execute(() -> {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(owner);
            if (player != null) {
                PracticeBot.summon(server, player, tier, mode, gear, health);
            }
        });
    }

    /** Starts another round with the same settings, after either side died. */
    public static void resetRound(MinecraftClient mc) {
        if (!allowed(mc)) {
            return;
        }
        if (!PracticeBot.hasSetup()) {
            tell(mc, "No practice bot yet: summon one first");
            return;
        }
        MinecraftServer server = mc.getServer();
        server.execute(() -> PracticeBot.resetRound(server));
    }

    /** Prints this round's numbers in chat. */
    public static void stats(MinecraftClient mc) {
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal(statsText()), false);
        }
    }

    /** This round's numbers as one line: rounds, damage both ways and hits. */
    public static String statsText() {
        return PracticeBot.statsLine();
    }

    /** Adds the items for your chosen kit to your inventory (vanilla /give, so it needs cheats). */
    public static void giveKit(MinecraftClient mc) {
        if (!allowed(mc)) {
            return;
        }
        int mode = WingConfig.myKit == 0 ? WingConfig.botMode : WingConfig.myKit - 1;
        for (String command : BotCommand.kit(mode)) {
            mc.player.networkHandler.sendChatCommand(command);
        }
        tell(mc, BotCommand.MODES.get(BotCommand.clamp(mode, BotCommand.MODES)) + " kit requested (needs cheats on)");
    }

    public static void remove(MinecraftClient mc) {
        if (allowed(mc)) {
            MinecraftServer server = mc.getServer();
            server.execute(() -> PracticeBot.clear(server));
            tell(mc, "Removing practice bots");
        }
    }

    private static void tell(MinecraftClient mc, String message) {
        mc.player.sendMessage(Text.literal(message), true);
    }

    private static boolean allowed(MinecraftClient mc) {
        if (mc.player == null) {
            return false;
        }
        if (!mc.isInSingleplayer() || mc.getServer() == null) {
            tell(mc, "Practice bot works in singleplayer only");
            return false;
        }
        if (mc.getServer().getPlayerManager().getCurrentPlayerCount() > 1) {
            tell(mc, "Practice bot needs the world to yourself");
            return false;
        }
        return true;
    }
}
