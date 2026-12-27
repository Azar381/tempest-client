package com.tempestwings;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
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
        PayloadTypeRegistry.playS2C().register(Training.Score.ID, Training.Score.CODEC);
        PayloadTypeRegistry.playC2S().register(Training.KitRequest.ID, Training.KitRequest.CODEC);
        PayloadTypeRegistry.playS2C().register(Training.KitReply.ID, Training.KitReply.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Training.KitRequest.ID, (request, context) -> {
            Training.KitReply reply =
                    kit(context.server(), context.player(), request.action(), request.arg(), request.data());
            if (request.action() != Training.KitAction.LIST) {
                context.player().sendMessage(Text.literal(reply.message()), true);
            }
            ServerPlayNetworking.send(context.player(), reply);
        });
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
        BotCommand.Settings settings = request.settings().clamped();
        // your own kits are not a bot session: they do not need you to be alone, or the bot to be free
        int slot = BotCommand.savedSlot(settings.gear());
        if (request.action() == Training.Action.SAVE) {
            if (slot >= 0) {
                tell(player, kit(server, player, Training.KitAction.SAVE, slot, new NbtCompound()).message());
            }
            return;
        }
        if (request.action() == Training.Action.KIT) {
            tell(player, kit(server, player, slot >= 0 ? Training.KitAction.GIVE : Training.KitAction.GIVE_MODE,
                    slot >= 0 ? slot : settings.mode(), new NbtCompound()).message());
            return;
        }
        String refused = refusal(server, player);
        if (refused != null) {
            tell(player, refused);
            return;
        }
        switch (request.action()) {
            case SUMMON -> PracticeBot.summon(server, player, settings);
            case UPDATE -> PracticeBot.update(player.getUuid(), settings);
            case RESET -> {
                if (PracticeBot.hasSetup(player.getUuid())) {
                    PracticeBot.resetRound(server);
                } else {
                    tell(player, "No practice bot yet: summon one first");
                }
            }
            case REMOVE -> {
                if (PracticeBot.ownedByOther(player.getUuid())) {
                    tell(player, "That session belongs to someone else");
                    return;
                }
                PracticeBot.clear(server);
                PracticeBot.sendStatus(player);
                tell(player, "Practice bot removed");
            }
            case STATS -> {
                PracticeBot.sendStatus(player);
                player.sendMessage(Text.literal(PracticeBot.statsLine()), false);
            }
            case SAVE, KIT -> throw new IllegalStateException("handled above");
        }
    }

    /** Says something on the action bar and in the menu, which covers the action bar. */
    static void tell(ServerPlayerEntity player, String message) {
        player.sendMessage(Text.literal(message), true);
        if (ServerPlayNetworking.canSend(player, Training.KitReply.ID)) {
            ServerPlayNetworking.send(player,
                    new Training.KitReply(null, 0, false, message, new int[0], new NbtCompound()));
        }
    }

    private static Training.KitReply kit(MinecraftServer server, ServerPlayerEntity player, Training.KitAction action,
                                         int arg, NbtCompound data) {
        boolean operator = server.getPlayerManager().isOperator(player.getPlayerConfigEntry());
        if (server.isDedicated() ? !operator : !server.isHost(player.getPlayerConfigEntry())) {
            return reply(player, action, arg, false, server.isDedicated()
                    ? "Kits need operator rights on this server" : "Only the host can use kits in this world", false);
        }
        boolean changesItems = action == Training.KitAction.GIVE || action == Training.KitAction.GIVE_MODE
                || action == Training.KitAction.IMPORT;
        if (changesItems && !operator) {
            return reply(player, action, arg, false,
                    "Needs cheats on (operator rights): in singleplayer use Open to LAN, Allow Commands", true);
        }
        int slot = Math.max(0, Math.min(BotCommand.SAVED_KITS - 1, arg));
        String name = "Saved kit " + (slot + 1);
        try {
            switch (action) {
                case LIST -> {
                    return reply(player, action, arg, true, "", true);
                }
                case SAVE -> {
                    Loadout mine = Loadout.of(player);
                    if (mine.isEmpty()) {
                        return reply(player, action, slot, false, "You carry nothing: " + name + " is unchanged", true);
                    }
                    mine.save(player, slot);
                    return reply(player, action, slot, true, name + " saved (" + mine.size() + " stacks)", true);
                }
                case GIVE -> {
                    Loadout saved = Loadout.read(player, slot);
                    if (saved == null) {
                        return reply(player, action, slot, false, name + " is empty", true);
                    }
                    saved.give(player);
                    return reply(player, action, slot, true, name + " restored (" + saved.size() + " stacks)", true);
                }
                case GIVE_MODE -> {
                    int mode = BotCommand.clamp(arg, BotCommand.MODES);
                    // by name: /clear takes players only and refuses a UUID selector
                    for (String command : Kits.commands(mode, player.getName().getString())) {
                        server.getCommandManager().parseAndExecute(server.getCommandSource(), command);
                    }
                    return reply(player, action, mode, true, BotCommand.MODES.get(mode) + " kit given", true);
                }
                case EXPORT -> {
                    Loadout saved = Loadout.read(player, slot);
                    if (saved == null) {
                        return reply(player, action, slot, false, name + " is empty", true);
                    }
                    NbtCompound out = saved.toNbt(player.getRegistryManager());
                    if (Training.wireSize(out) > 1_000_000) {
                        return reply(player, action, slot, false, name + " is too large to export", true);
                    }
                    return new Training.KitReply(action, slot, true, name + " exported", states(player), out);
                }
                case IMPORT -> {
                    // parsed in full before anything is written, so a bad file leaves the old kit
                    Loadout in = Loadout.fromNbt(data, player.getRegistryManager());
                    in.save(player, slot);
                    return reply(player, action, slot, true, name + " imported (" + in.size() + " stacks)", true);
                }
            }
        } catch (java.io.IOException e) {
            String kept = action == Training.KitAction.GIVE ? "Your inventory is unchanged" : "The old kit is unchanged";
            return reply(player, action, slot, false, name + " failed: " + e.getMessage() + ". " + kept, true);
        }
        throw new IllegalStateException("unknown kit action " + action);
    }

    private static Training.KitReply reply(ServerPlayerEntity player, Training.KitAction action, int arg, boolean ok,
                                           String message, boolean allowed) {
        return new Training.KitReply(action, arg, ok, message, allowed ? states(player) : new int[0],
                new NbtCompound());
    }

    private static int[] states(ServerPlayerEntity player) {
        int[] out = new int[BotCommand.SAVED_KITS];
        for (int i = 0; i < out.length; i++) {
            try {
                Loadout l = Loadout.read(player, i);
                out[i] = l == null ? -1 : l.size();
            } catch (java.io.IOException e) {
                out[i] = -2;
            }
        }
        return out;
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
