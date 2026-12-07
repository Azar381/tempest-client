package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;

/** Client-only world view: weather hiding (WorldMixin) and a forced time of day. The server is never told. */
public final class WorldFx {
    private WorldFx() {}

    public static final String[] TIMES = {"Normal", "Always day", "Always night", "Sunset"};
    private static final long[] TICKS = {0L, 6000L, 18000L, 12800L};

    public static void tick(MinecraftClient mc) {
        ClientWorld world = mc.world;
        int mode = WingConfig.timeMode;
        if (world == null || mode <= 0 || mode >= TICKS.length) {
            return;
        }
        // the server's own time packets put the real time back as soon as this is set to Normal
        world.setTime(world.getTime(), TICKS[mode], false);
    }
}
