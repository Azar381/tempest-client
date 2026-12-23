package com.tempestwings;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** What travels between a TEMPEST client and the training module on a server (also the integrated one). */
public final class Training {
    private Training() {}

    public enum Action { SUMMON, UPDATE, RESET, REMOVE, STATS, KIT, SAVE }

    /** Client to server. The server clamps every number. */
    public record Request(Action action, BotCommand.Settings settings) implements CustomPayload {
        public static final CustomPayload.Id<Request> ID = new CustomPayload.Id<>(Identifier.of("tempestwings", "train"));
        public static final PacketCodec<RegistryByteBuf, Request> CODEC = PacketCodec.of(Request::write, Request::read);

        private void write(RegistryByteBuf buf) {
            buf.writeVarInt(action.ordinal());
            for (int v : settings.toArray()) {
                buf.writeVarInt(v);
            }
        }

        private static Request read(RegistryByteBuf buf) {
            Action action = Action.values()[Math.floorMod(buf.readVarInt(), Action.values().length)];
            int[] v = new int[BotCommand.Settings.SIZE];
            for (int i = 0; i < v.length; i++) {
                v[i] = buf.readVarInt();
            }
            return new Request(action, BotCommand.Settings.of(v));
        }

        @Override
        public CustomPayload.Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Server to client: the session, sent when it starts, after each round and when it ends. */
    public record Status(boolean active, int tier, int round, int wins, int losses, float dealt, float taken)
            implements CustomPayload {
        public static final CustomPayload.Id<Status> ID = new CustomPayload.Id<>(Identifier.of("tempestwings", "status"));
        public static final PacketCodec<RegistryByteBuf, Status> CODEC = PacketCodec.of(Status::write, Status::read);
        public static final Status NONE = new Status(false, 0, 0, 0, 0, 0f, 0f);

        private void write(RegistryByteBuf buf) {
            buf.writeBoolean(active);
            buf.writeVarInt(tier);
            buf.writeVarInt(round);
            buf.writeVarInt(wins);
            buf.writeVarInt(losses);
            buf.writeFloat(dealt);
            buf.writeFloat(taken);
        }

        private static Status read(RegistryByteBuf buf) {
            return new Status(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readFloat(), buf.readFloat());
        }

        @Override
        public CustomPayload.Id<? extends CustomPayload> getId() {
            return ID;
        }
    }
}
