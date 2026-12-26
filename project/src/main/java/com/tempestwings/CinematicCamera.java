package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Cinematic camera. It only overrides the render camera (see CameraMixin); the player's own yaw/pitch and the mouse
 * input are never touched. Every way out (stop key, pause menu, death, world unload, end of the sequence) fades the
 * camera back to the normal one and then restores the perspective the player had before.
 */
public final class CinematicCamera {
    private CinematicCamera() {}

    public enum Mode { OFF, ORBIT, SEQUENCE }

    private static final float INTERRUPT_FADE = 0.4f;
    /** Seconds to glide from one running shot into another. */
    private static final float SWITCH_TIME = 0.8f;

    private static Mode mode = Mode.OFF;
    private static boolean ending;
    private static float fadeOutRate;
    private static float blend;
    private static float time;
    private static float angle;
    private static float dist;
    private static float height;
    private static float baseYaw;
    private static boolean lowAngle;
    private static long lastNs;
    private static Perspective savedPerspective;
    private static CameraPath path = CameraPath.DEFAULT;
    private static Object world;
    /** 1 = steady; below 1 we are still gliding from the previous shot's last frame (kept relative to the player). */
    private static float switchT = 1f;
    private static double lastRelX;
    private static double lastRelY;
    private static double lastRelZ;
    private static float lastOutYaw;
    private static float lastOutPitch;
    private static double fromRelX;
    private static double fromRelY;
    private static double fromRelZ;
    private static float fromYaw;
    private static float fromPitch;
    private static final float[] EV = new float[3];
    /** Fraction of the way from the player to the wanted camera that is free of blocks (smoothed). */
    private static float clip = 1f;

    /** Result of {@link #apply}; read by the mixin right after it returns true. */
    public static double outX;
    public static double outY;
    public static double outZ;
    public static float outYaw;
    public static float outPitch;

    public static boolean active() {
        return mode != Mode.OFF;
    }

    public static Mode mode() {
        return mode;
    }

    /** Starts a shot, or fades out the one that is running when the same shot is requested again. */
    public static void toggle(MinecraftClient mc, Mode wanted) {
        if (mode == wanted && !ending) {
            interrupt();
        } else {
            start(mc, wanted);
        }
    }

    public static void start(MinecraftClient mc, Mode wanted) {
        if (mc.player == null || mc.options == null || wanted == Mode.OFF) {
            return;
        }
        if (mode == Mode.OFF) {
            savedPerspective = mc.options.getPerspective();
            // the player model is only drawn from a third-person camera
            mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            blend = 0f;
            switchT = 1f;
        } else {
            // already filming: glide from where the camera is now instead of cutting
            fromRelX = lastRelX;
            fromRelY = lastRelY;
            fromRelZ = lastRelZ;
            fromYaw = lastOutYaw;
            fromPitch = lastOutPitch;
            switchT = 0f;
        }
        world = mc.world;
        mode = wanted;
        ending = false;
        time = 0f;
        angle = 0f;
        dist = WingConfig.camDistance;
        height = WingConfig.camHeight;
        lowAngle = false;
        clip = 1f;
        baseYaw = mc.player.getYaw();
        path = CameraPath.parse(WingConfig.camSequence);
        lastNs = System.nanoTime();
    }

    /** Fades back to the normal camera (about 0.4 s), then restores the perspective. Safe to call any time. */
    public static void interrupt() {
        if (mode != Mode.OFF && !ending) {
            ending = true;
            fadeOutRate = 1f / INTERRUPT_FADE;
        }
    }

    /** Works from any state: starts (or switches to) the orbit first, then toggles the low shot. */
    public static void toggleLowAngle(MinecraftClient mc) {
        if (mode != Mode.ORBIT || ending) {
            start(mc, Mode.ORBIT);
        }
        if (mode == Mode.ORBIT) {
            lowAngle = !lowAngle;
        }
    }

    /**
     * Client tick: drops the camera immediately when there is no player/world, the world changed, or the player died.
     * Changing perspective (F5) ends the shot and keeps your choice; the pause menu fades it out.
     */
    public static void tick(MinecraftClient mc) {
        if (mode == Mode.OFF) {
            return;
        }
        if (mc.player == null || mc.world == null || mc.world != world || !mc.player.isAlive()) {
            finish(mc);
        } else if (mc.options.getPerspective() != Perspective.THIRD_PERSON_BACK) {
            savedPerspective = null;
            finish(mc);
        } else if (mc.currentScreen instanceof GameMenuScreen) {
            interrupt();
        }
    }

    private static void finish(MinecraftClient mc) {
        mode = Mode.OFF;
        ending = false;
        blend = 0f;
        lowAngle = false;
        if (savedPerspective != null && mc.options != null) {
            mc.options.setPerspective(savedPerspective);
        }
        savedPerspective = null;
        world = null;
        switchT = 1f;
    }

    private static float lerpAngle(float from, float to, float f) {
        float d = to - from;
        while (d > 180f) {
            d -= 360f;
        }
        while (d < -180f) {
            d += 360f;
        }
        return from + d * f;
    }

    /**
     * Computes the camera for this frame from the normal camera (cx..cpitch). Returns false when nothing should be
     * overridden. Allocation-free.
     */
    public static boolean apply(float tickProgress, double cx, double cy, double cz, float cyaw, float cpitch) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Entity p = mc.player;
        if (mode == Mode.OFF || p == null) {
            return false;
        }
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNs) / 1.0e9f);
        lastNs = now;

        if (ending) {
            blend -= dt * fadeOutRate;
            if (blend <= 0f) {
                finish(mc);
                return false;
            }
        } else {
            blend = Math.min(1f, blend + dt / Math.max(0.2f, WingConfig.camBlendSec));
        }

        float a;
        float d;
        float h;
        if (mode == Mode.ORBIT) {
            angle += WingConfig.camSpeed * dt;
            float k = 1f - (float) Math.exp(-3f * dt);
            dist += (WingConfig.camDistance - dist) * k;
            height += ((lowAngle ? -3.2f : WingConfig.camHeight) - height) * k;
            a = angle;
            d = dist;
            h = height;
        } else {
            time += dt;
            path.eval(time, WingConfig.camEase, EV);
            a = EV[0];
            d = EV[1];
            h = EV[2];
            if (!ending && time >= path.duration()) {
                ending = true;
                fadeOutRate = 1f / Math.max(0.5f, WingConfig.camBlendSec);
            }
        }

        // focus point: the middle of the player's body, interpolated like the renderer does
        double fx = p.lastRenderX + (p.getX() - p.lastRenderX) * tickProgress;
        double fy = p.lastRenderY + (p.getY() - p.lastRenderY) * tickProgress + 1.0;
        double fz = p.lastRenderZ + (p.getZ() - p.lastRenderZ) * tickProgress;
        double rad = Math.toRadians(baseYaw + a);
        double camX = fx + Math.sin(rad) * d;
        double camZ = fz - Math.cos(rad) * d;
        double camY = fy + h;
        float yaw = (float) Math.toDegrees(Math.atan2(camX - fx, fz - camZ));
        float pitch = (float) -Math.toDegrees(Math.atan2(fy - camY, d));

        if (switchT < 1f) {
            switchT = Math.min(1f, switchT + dt / SWITCH_TIME);
            float s = CameraPath.ease(switchT, WingConfig.camEase);
            camX = fx + fromRelX + (camX - fx - fromRelX) * s;
            camY = fy + fromRelY + (camY - fy - fromRelY) * s;
            camZ = fz + fromRelZ + (camZ - fz - fromRelZ) * s;
            yaw = lerpAngle(fromYaw, yaw, s);
            pitch = fromPitch + (pitch - fromPitch) * s;
        }
        lastRelX = camX - fx;
        lastRelY = camY - fy;
        lastRelZ = camZ - fz;
        lastOutYaw = yaw;
        lastOutPitch = pitch;

        float e = CameraPath.ease(blend, WingConfig.camEase);
        double wantX = cx + (camX - cx) * e;
        double wantY = cy + (camY - cy) * e;
        double wantZ = cz + (camZ - cz) * e;

        // terrain, applied after the blend so the glide in, the fade out and shot changes are covered too: pull the
        // camera in along its line to the player. The line starts at the eyes while blended out (that is where vanilla
        // clips from) and slides to the middle of the body. Yaw and pitch are untouched, so the framing holds.
        double ay = fy + (p.getStandingEyeHeight() - 1.0) * (1f - e);
        float free = freeFraction(mc, p, fx, ay, fz, wantX, wantY, wantZ);
        clip = free < clip ? free : clip + (free - clip) * (1f - (float) Math.exp(-4f * dt));
        outX = fx + (wantX - fx) * clip;
        outY = ay + (wantY - ay) * clip;
        outZ = fz + (wantZ - fz) * clip;
        outYaw = lerpAngle(cyaw, yaw, e);
        outPitch = cpitch + (pitch - cpitch) * e;
        return true;
    }

    /** How much of the line from the player (fx..) to the camera (cx..) is open air; 1 = all of it. */
    private static float freeFraction(MinecraftClient mc, Entity p, double fx, double fy, double fz, double cx,
                                      double cy, double cz) {
        if (mc.world == null) {
            return 1f;
        }
        // shortcut: eight short raycasts per frame while a shot runs (vanilla's third person does the same);
        // nothing at all when the camera is off
        double total = Math.sqrt((cx - fx) * (cx - fx) + (cy - fy) * (cy - fy) + (cz - fz) * (cz - fz));
        if (total < 1.0e-3) {
            return 1f;
        }
        double open = total;
        // eight lines around the middle one, so the view cannot clip through a corner or an edge
        for (int i = 0; i < 8; i++) {
            double ox = (i & 1) * 0.2 - 0.1;
            double oy = (i >> 1 & 1) * 0.2 - 0.1;
            double oz = (i >> 2 & 1) * 0.2 - 0.1;
            Vec3d from = new Vec3d(fx + ox, fy + oy, fz + oz);
            var hit = mc.world.raycast(new RaycastContext(from, new Vec3d(cx + ox, cy + oy, cz + oz),
                    RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, p));
            if (hit.getType() != HitResult.Type.MISS) {
                open = Math.min(open, from.distanceTo(hit.getPos()));
            }
        }
        return open >= total ? 1f : (float) Math.max(0.02, (open - 0.25) / total);
    }
}
