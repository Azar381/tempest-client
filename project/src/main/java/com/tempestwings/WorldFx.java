package com.tempestwings;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.Heightmap;
import net.minecraft.client.world.ClientWorld;

/** Client-only world view: weather hiding (WorldMixin) and a forced time of day. The server is never told. */
public final class WorldFx {
    private WorldFx() {}

    public static final String[] TIMES = {"Normal", "Always day", "Always night", "Sunset"};
    private static final long[] TICKS = {0L, 6000L, 18000L, 12800L};

    /**
     * Track the exact hidden effect instance Tempest adds. This avoids removing a real potion or another mod's effect
     * when fullbright is turned off. The effect is applied only for the Adaptive and Night Vision Only modes.
     */
    private static UUID nightVisionOwner;
    private static StatusEffectInstance nightVisionEffect;

    /**
     * Night vision is a compatibility fallback for renderers that bypass the lightmap gamma hook. Adaptive mode uses
     * both paths; Gamma Only leaves the player's status effects untouched. Everything here is client-side.
     */
    private static void nightVision(MinecraftClient mc) {
        ClientPlayerEntity player = mc.player;
        if (player == null) {
            nightVisionOwner = null;
            nightVisionEffect = null;
            return;
        }

        UUID playerId = player.getUuid();
        if (nightVisionOwner != null && !nightVisionOwner.equals(playerId)) {
            nightVisionOwner = null;
            nightVisionEffect = null;
        }

        boolean enabled = WingConfig.fullbright
                && (WingConfig.fullbrightMode == 0 || WingConfig.fullbrightMode == 2);
        if (!enabled) {
            StatusEffectInstance active = player.getStatusEffect(StatusEffects.NIGHT_VISION);
            if (nightVisionEffect != null && playerId.equals(nightVisionOwner) && active == nightVisionEffect) {
                player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            }
            nightVisionOwner = null;
            nightVisionEffect = null;
            return;
        }

        // Respect an existing potion or another mod's night vision. Add our fallback only when there is none.
        if (player.getStatusEffect(StatusEffects.NIGHT_VISION) == null) {
            StatusEffectInstance effect = new StatusEffectInstance(StatusEffects.NIGHT_VISION,
                    StatusEffectInstance.INFINITE, 0, true, false, false);
            if (player.addStatusEffect(effect)) {
                nightVisionOwner = playerId;
                nightVisionEffect = effect;
            }
        }
    }

    public static void tick(MinecraftClient mc) {
        nightVision(mc);
        ClientWorld world = mc.world;
        if (world != null && mc.player != null && !mc.isPaused() && !WingConfig.lowLag) {
            if (WingConfig.rainFx && world.getRainGradient(1f) > 0.2f) {
                onGround(mc, ParticleTypes.SPLASH, 24, 0, 10, 0.1);
            }
            if (WingConfig.mistFx && mc.player.age % 4 == 0) {
                onGround(mc, ParticleTypes.CLOUD, 2, 5, 14, 0.3);
            }
        }
        int mode = WingConfig.timeMode;
        if (world == null || mode <= 0 || mode >= TICKS.length) {
            return;
        }
        // the server's own time packets put the real time back as soon as this is set to Normal
        world.setTime(world.getTime(), TICKS[mode], false);
    }

    /** Particles on the surface in a ring around you; spots far above or below you (roofs, ravines) are skipped. */
    private static void onGround(MinecraftClient mc, ParticleEffect fx, int amount, double near, double far, double lift) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < amount; i++) {
            double a = r.nextDouble(Math.PI * 2);
            double d = near + r.nextDouble(far - near);
            double x = mc.player.getX() + Math.cos(a) * d;
            double z = mc.player.getZ() + Math.sin(a) * d;
            int y = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(x), MathHelper.floor(z));
            if (Math.abs(y - mc.player.getY()) <= 12) {
                Fx.particle(fx, x, y + lift, z, 0, 0, 0);
            }
        }
    }
}
