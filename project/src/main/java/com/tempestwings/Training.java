package com.tempestwings;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** What travels between a TEMPEST client and the training module on a server (also the integrated one). */
public final class Training {
    private Training() {}

    /** Bytes this compound takes in a packet. */
    static int wireSize(NbtCompound nbt) {
        PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
        try {
            buf.writeNbt(nbt);
            return buf.readableBytes();
        } finally {
            buf.release();
        }
    }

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

    /** New actions go on this channel, so an older server never mistakes one for something else. */
    public enum KitAction { LIST, SAVE, GIVE, GIVE_MODE, EXPORT, IMPORT }

    /** Client to server. {@code arg} is a saved slot (a mode for GIVE_MODE); {@code data} is the kit for IMPORT. */
    public record KitRequest(KitAction action, int arg, NbtCompound data) implements CustomPayload {
        public static final CustomPayload.Id<KitRequest> ID = new CustomPayload.Id<>(Identifier.of("tempestwings", "kit"));
        public static final PacketCodec<RegistryByteBuf, KitRequest> CODEC =
                PacketCodec.of(KitRequest::write, KitRequest::read);

        private void write(RegistryByteBuf buf) {
            buf.writeVarInt(action.ordinal());
            buf.writeVarInt(arg);
            buf.writeNbt(data);
        }

        private static KitRequest read(RegistryByteBuf buf) {
            int a = buf.readVarInt();
            KitAction action = a >= 0 && a < KitAction.values().length ? KitAction.values()[a] : KitAction.LIST;
            int arg = buf.readVarInt();
            NbtCompound data = buf.readNbt();
            return new KitRequest(action, arg, data == null ? new NbtCompound() : data);
        }

        @Override
        public CustomPayload.Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /**
     * Server to client: what happened. {@code action} is null for a plain message. {@code slots} holds, per saved kit,
     * the number of stacks, -1 for empty or -2 for unreadable.
     */
    public record KitReply(KitAction action, int arg, boolean ok, String message, int[] slots, NbtCompound data)
            implements CustomPayload {
        public static final CustomPayload.Id<KitReply> ID =
                new CustomPayload.Id<>(Identifier.of("tempestwings", "kit_reply"));
        public static final PacketCodec<RegistryByteBuf, KitReply> CODEC = PacketCodec.of(KitReply::write, KitReply::read);

        private void write(RegistryByteBuf buf) {
            buf.writeVarInt(action == null ? 0 : action.ordinal() + 1);
            buf.writeVarInt(arg);
            buf.writeBoolean(ok);
            buf.writeString(message);
            buf.writeIntArray(slots);
            buf.writeNbt(data);
        }

        private static KitReply read(RegistryByteBuf buf) {
            int a = buf.readVarInt();
            KitAction action = a > 0 && a <= KitAction.values().length ? KitAction.values()[a - 1] : null;
            int arg = buf.readVarInt();
            boolean ok = buf.readBoolean();
            String message = buf.readString();
            int[] slots = buf.readIntArray();
            NbtCompound data = buf.readNbt();
            return new KitReply(action, arg, ok, message, slots, data == null ? new NbtCompound() : data);
        }

        @Override
        public CustomPayload.Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /**
     * Server to client: confirmed totals of the bot session since it was summoned ({@code session} tells sessions
     * apart). {@code hits}/{@code crits}/{@code dealt} are yours, {@code botHits}/{@code received} the bot's on you.
     */
    public record Score(int session, int tier, int mode, int hits, int crits, int botHits, int blocked, float dealt,
                        float received, int fightTicks, int wins, int losses) implements CustomPayload {
        public static final CustomPayload.Id<Score> ID = new CustomPayload.Id<>(Identifier.of("tempestwings", "score"));
        public static final PacketCodec<RegistryByteBuf, Score> CODEC = PacketCodec.of(Score::write, Score::read);

        private void write(RegistryByteBuf buf) {
            for (int v : new int[] {session, tier, mode, hits, crits, botHits, blocked, fightTicks, wins, losses}) {
                buf.writeVarInt(v);
            }
            buf.writeFloat(dealt);
            buf.writeFloat(received);
        }

        private static Score read(RegistryByteBuf buf) {
            int[] v = new int[10];
            for (int i = 0; i < v.length; i++) {
                v[i] = buf.readVarInt();
            }
            return new Score(v[0], v[1], v[2], v[3], v[4], v[5], v[6], buf.readFloat(), buf.readFloat(), v[7], v[8], v[9]);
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
