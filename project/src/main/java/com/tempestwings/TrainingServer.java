package com.tempestwings;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * The server half of the training system: install the same JAR on a Fabric server (or just play singleplayer, where
 * the integrated server runs it). Singleplayer: only the host, alone. Dedicated server: operators only, one session
 * at a time.
 */
public final class TrainingServer implements ModInitializer {
    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(Training.Request.ID, Training.Request.CODEC);
        PayloadTypeRegistry.playS2C().register(Training.Status.ID, Training.Status.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Training.Request.ID,
                (request, context) -> handle(context.server(), context.player(), request));

        ServerTickEvents.END_SERVER_TICK.register(PracticeBot::tick);
        // takes the bot and its obsidian out of the world before it is saved
        ServerLifecycleEvents.SERVER_STOPPING.register(PracticeBot::clear);
        // hit stats and shield hits
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(PracticeBot::allowDamage);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, done, blocked) ->
                PracticeBot.afterDamage(entity));
        // "nobody dies": fires after armour and before totems
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
                PracticeBot.allowDeath(entity, source));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> PracticeBot.onDeath(entity));
    }

    private static void handle(MinecraftServer server, ServerPlayerEntity player, Training.Request request) {
        String refused = refusal(server, player);
        if (refused != null) {
            player.sendMessage(Text.literal(refused), true);
            return;
        }
        BotCommand.Settings settings = request.settings().clamped();
        switch (request.action()) {
            case SUMMON -> PracticeBot.summon(server, player, settings);
            case UPDATE -> PracticeBot.update(player.getUuid(), settings);
            case RESET -> {
                if (PracticeBot.hasSetup(player.getUuid())) {
                    PracticeBot.resetRound(server);
                } else {
                    player.sendMessage(Text.literal("No practice bot yet: summon one first"), true);
                }
            }
            case REMOVE -> {
                if (PracticeBot.ownedByOther(player.getUuid())) {
                    player.sendMessage(Text.literal("That session belongs to someone else"), true);
                    return;
                }
                PracticeBot.clear(server);
                PracticeBot.sendStatus(player);
                player.sendMessage(Text.literal("Practice bot removed"), true);
            }
            case STATS -> {
                PracticeBot.sendStatus(player);
                player.sendMessage(Text.literal(PracticeBot.statsLine()), false);
            }
            case SAVE -> {
                int slot = BotCommand.savedSlot(settings.gear());
                if (slot >= 0) {
                    save(player, slot);
                }
            }
            // runs on the server, not as a chat command, so a long /item line is never dropped on the way
            case KIT -> {
                if (!server.getPlayerManager().isOperator(player.getPlayerConfigEntry())) {
                    player.sendMessage(Text.literal("Give kit needs cheats on (operator rights)"), true);
                    return;
                }
                int slot = BotCommand.savedSlot(settings.gear());
                if (slot >= 0) {
                    Loadout saved = Loadout.read(player, slot);
                    if (saved != null) {
                        saved.give(player);
                    }
                    player.sendMessage(Text.literal("Saved kit " + (slot + 1) + (saved != null ? " given" : " is empty")),
                            true);
                    return;
                }
                // by name: /clear takes players only and refuses a UUID selector
                for (String command : Kits.commands(settings.mode(), player.getName().getString())) {
                    server.getCommandManager().parseAndExecute(server.getCommandSource(), command);
                }
                player.sendMessage(Text.literal(BotCommand.MODES.get(settings.mode()) + " kit given"), true);
            }
        }
    }

    private static void save(ServerPlayerEntity player, int slot) {
        Loadout mine = Loadout.of(player);
        String said = "Saved kit " + (slot + 1) + " saved";
        if (mine.isEmpty()) {
            said = "You carry nothing: saved kit " + (slot + 1) + " is unchanged";
        } else {
            try {
                mine.save(player, slot);
            } catch (java.io.IOException e) {
                said = "Could not save the kit: " + e.getMessage();
            }
        }
        player.sendMessage(Text.literal(said), true);
    }

    private static String refusal(MinecraftServer server, ServerPlayerEntity player) {
        if (server.isDedicated()) {
            if (!server.getPlayerManager().isOperator(player.getPlayerConfigEntry())) {
                return "Training needs operator rights on this server";
            }
        } else if (!server.isHost(player.getPlayerConfigEntry())) {
            return "Only the host can train in this world";
        } else if (server.getPlayerManager().getCurrentPlayerCount() > 1) {
            return "Practice bot needs the world to yourself";
        }
        return PracticeBot.busyFor(player.getUuid()) ? "Someone else is training right now" : null;
    }
}
