package com.tempestwings;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-player wing animation state machine (no Minecraft imports).
 *
 * <p>Normal life: the wings unfurl with a slightly bouncy spring, fold up when sneaking, half-open
 * while walking, and spread flat when gliding. All timing is driven by the entity's age (in ticks), so
 * it freezes when the game is paused.
 *
 * <p>The anime <b>reveal</b>: a short charge (aura swells, the wings are still hidden), then a burst -
 * the wings shoot out of the back, grow far bigger than normal, flap hard and fan open feather by
 * feather, then settle to their normal size. It plays when the wings are put on (equipping an elytra)
 * and whenever {@link #trigger(int)} is called (the Reveal key / button).
 */
public final class WingAnimator {
    public static final WingAnimator INSTANCE = new WingAnimator();

    /** One-shot events for sound and particles (see {@link State#takeEvents()}). */
    public static final int EV_CHARGE = 1;
    public static final int EV_BURST = 2;
    public static final int EV_FLAP = 4;

    public static final float CHARGE_TIME = 0.55f;
    public static final float UNFURL_TIME = 0.95f;
    /** The largest the wings get during the reveal, relative to their normal size. */
    public static final float PEAK_GROW = 1.5f;

    public static final int STAGE_IDLE = 0;
    public static final int STAGE_CHARGE = 1;
    public static final int STAGE_BURST = 2;
    public static final int STAGE_TAKEOFF = 3;
    /** Length of the takeoff spread-and-flap, in seconds. */
    public static final float TAKEOFF_TIME = 1.3f;

    /** What the player is doing this frame. */
    public record Input(boolean wearing, boolean gliding, boolean sneaking, boolean swimming,
                        float walkAmp, boolean onGround, boolean autoReveal, float speed,
                        float flapSpeed, float yaw, boolean autoTakeoff) {}

    /**
     * Anime wing-beat timing: the up-stroke is slow and floaty (64% of the cycle) and the down-stroke
     * is a hard, quick snap (36%), instead of an even sine wave. The warp is monotonic (speed never
     * drops below 40% of normal), so the wings never jitter backwards. The wing is highest at phase
     * pi and lowest at phase 0 / 2pi (see the rig), which is where the two strokes meet.
     */
    public static float shape(float p) {
        return p + 0.6f * ((float) Math.sin(p - 4.5256f) + SHAPE_BIAS);
    }

    private static final float SHAPE_BIAS = (float) Math.sin(4.5256f);

    public static final class State {
        /** 0 = folded away, 1 = fully unfurled (can overshoot a little while springing open). */
        public float open;
        float openVel;
        /** 0 = standing "V" pose, 1 = flat glide pose. */
        public float glide;
        /** 0..1 fade/size of the rune circle on the ground. */
        public float ring;
        /** Flap amplitude (radians) and speed (radians per second). */
        public float amp;
        /** Up-and-down wing-beat strength (radians) while gliding; 0 otherwise. */
        public float dihedral;
        float speed;
        public float phase;
        /** Size multiplier of the wings (1 normally, up to {@link #PEAK_GROW} during the reveal). */
        public float grow = 1f;
        /** 0 = wing roots hidden inside the torso, 1 = fully out. */
        public float emerge = 1f;
        /** 0..1 strength of the glowing aura behind the back. */
        public float aura;
        /** STAGE_IDLE, STAGE_CHARGE or STAGE_BURST. */
        public int stage;
        /** Seconds spent in the current stage. */
        public float stageT;
        /** 0..1: how hard the player is turning (the wings flare out a little, like they have weight). */
        float turn;
        float lastYaw = Float.NaN;
        int events;
        boolean pending;
        boolean takeoffPending;
        boolean init;
        boolean wasWearing;
        boolean wasGliding;
        float lastAge = Float.NaN;
        long lastSeenNanos;

        public WingGeometry.Pose pose() {
            return new WingGeometry.Pose(open, glide, shape(phase), amp, emerge, dihedral);
        }

        /** Returns the events (EV_*) that happened since the last call and clears them. */
        public int takeEvents() {
            int e = events;
            events = 0;
            return e;
        }

        public boolean revealing() {
            return stage != STAGE_IDLE;
        }
    }

    private final Map<Integer, State> states = new HashMap<>();

    /** Plays the reveal for this player the next time the wings are drawn. */
    public void trigger(int id) {
        states.computeIfAbsent(id, k -> new State()).pending = true;
    }

    /** Plays the takeoff (spread, hard flaps, settle) the next time the wings are drawn; needs the wings out. */
    public void takeoff(int id) {
        states.computeIfAbsent(id, k -> new State()).takeoffPending = true;
    }

    public State update(int id, float age, Input in) {
        State s = states.computeIfAbsent(id, k -> new State());
        long now = System.nanoTime();
        s.lastSeenNanos = now;

        float dt = 0f;
        if (!Float.isNaN(s.lastAge)) {
            dt = (age - s.lastAge) / 20f;
            dt = Math.max(0f, Math.min(dt, 0.1f));
        }
        s.lastAge = age;

        // ---- turning: how fast the body yaw changes (degrees per tick) ----
        float turnT = 0f;
        if (!Float.isNaN(s.lastYaw) && dt > 0f) {
            float d = in.yaw() - s.lastYaw;
            while (d > 180f) {
                d -= 360f;
            }
            while (d < -180f) {
                d += 360f;
            }
            turnT = WingGeometry.clamp01(Math.abs(d) / (dt * 20f) / 10f);
        }
        s.lastYaw = in.yaw();
        s.turn += (turnT - s.turn) * (dt > 0f ? 1f - (float) Math.exp(-8f * dt) : 0f);
        // two slow, unrelated waves: a living "breathing" ruffle while the wings are out
        float ruffle = 0.5f * (float) Math.sin(age * 0.11f) + 0.5f * (float) Math.sin(age * 0.047f + 1.3f);
        float flap = Math.max(0.1f, Math.min(4f, in.flapSpeed()));

        // ---- reveal triggers ----
        boolean start = s.pending;
        if (s.init && in.wearing() && !s.wasWearing && in.autoReveal()) {
            start = true;
        }
        // leaving the ground on the elytra plays the takeoff by itself (not on the very first frame we see)
        if (s.init && in.autoTakeoff() && in.gliding() && !s.wasGliding) {
            s.takeoffPending = true;
        }
        s.init = true;
        s.wasWearing = in.wearing();
        s.wasGliding = in.gliding();
        s.pending = false;
        if (start && in.wearing()) {
            s.stage = STAGE_CHARGE;
            s.stageT = 0f;
            s.open = 0f;
            s.openVel = 0f;
            s.events |= EV_CHARGE;
        }
        if (s.takeoffPending) {
            s.takeoffPending = false;
            if (in.wearing() && s.stage == STAGE_IDLE) {
                s.stage = STAGE_TAKEOFF;
                s.stageT = 0f;
                s.events |= EV_FLAP;
            }
        }
        if (s.stage != STAGE_IDLE && !in.wearing()) {
            s.stage = STAGE_IDLE;
            s.grow = 1f;
            s.emerge = 1f;
        }
        if (s.stage != STAGE_IDLE) {
            s.stageT += dt;
            if (s.stage == STAGE_CHARGE && s.stageT >= CHARGE_TIME) {
                s.stage = STAGE_BURST;
                s.stageT -= CHARGE_TIME;
                s.events |= EV_BURST;
            }
            if (s.stage == STAGE_TAKEOFF && s.stageT >= TAKEOFF_TIME) {
                s.stage = STAGE_IDLE;
                s.stageT = 0f;
                s.grow = 1f;
            }
            if (s.stage == STAGE_BURST && s.stageT >= UNFURL_TIME) {
                s.stage = STAGE_IDLE;
                s.stageT = 0f;
                s.grow = 1f;
                s.emerge = 1f;
            }
        }

        // ---- normal targets ----
        float openT;
        float glideT = 0f;
        float ringT = 0f;
        float dihT = 0f;
        float ampT;
        float speedT;
        if (!in.wearing() || in.sneaking() || in.swimming()) {
            openT = 0f;
            ampT = WingGeometry.rad(4f);
            speedT = 2.0f;
        } else if (in.gliding()) {
            openT = 1f;
            glideT = 1f;
            // a real wing-beat: strong and slow when drifting, tighter and quicker when diving
            float sn = WingGeometry.clamp01(in.speed() / 1.6f);
            ampT = WingGeometry.rad(6f);
            speedT = WingGeometry.lerp(6.0f, 9.0f, sn);
            dihT = WingGeometry.lerp(0.52f, 0.30f, sn);
        } else if (in.walkAmp() > 0.08f) {
            // running: the faster you go, the more the wings sweep out behind you
            openT = WingGeometry.lerp(0.45f, 0.80f, WingGeometry.clamp01((in.speed() - 0.10f) / 0.20f))
                    + 0.10f * s.turn;
            ampT = WingGeometry.rad(11f) * (1f + 0.6f * s.turn);
            speedT = 5.5f;
        } else {
            openT = 1f + 0.035f * ruffle + 0.10f * s.turn;
            if (in.onGround()) {
                ampT = WingGeometry.rad(14f) * (1f + 0.6f * s.turn);
                speedT = 2.2f;
                ringT = 1f;
            } else {
                // in the air (jumping, falling, creative flight): flap hard
                ampT = WingGeometry.rad(16f);
                speedT = 6.5f;
            }
        }

        if (dt > 0f) {
            if (s.stage == STAGE_IDLE) {
                // spring (zeta ~ 0.57): overshoots ~10% on the way open, which sells the "unfurl"
                final float k = 70f;
                final float c = 9.5f;
                s.openVel += (openT - s.open) * k * dt - s.openVel * c * dt;
                s.open = Math.max(0f, s.open + s.openVel * dt);
            }
            s.glide += (glideT - s.glide) * (1f - (float) Math.exp(-4f * dt));
            s.ring += (ringT - s.ring) * (1f - (float) Math.exp(-3f * dt));
            float f = 1f - (float) Math.exp(-4f * dt);
            s.amp += (ampT - s.amp) * f;
            s.speed += (speedT - s.speed) * f;
            s.dihedral += (dihT - s.dihedral) * f;
            s.aura += (0f - s.aura) * (1f - (float) Math.exp(-3f * dt));
        }

        // ---- reveal overrides ----
        if (s.stage == STAGE_CHARGE) {
            float c = Math.min(1f, s.stageT / CHARGE_TIME);
            s.open = 0f;
            s.openVel = 0f;
            s.grow = 1f;
            s.emerge = 0f;
            s.aura = 0.60f * WingGeometry.smooth(c);
            s.ring = Math.max(s.ring, 0.9f * WingGeometry.smooth(c * 1.4f));
            s.amp = WingGeometry.rad(8f);
            s.speed = 4f;
        } else if (s.stage == STAGE_BURST) {
            float p = Math.min(1f, s.stageT / UNFURL_TIME);
            // fans open by p ~ 0.8, then a small overshoot hump settles back to exactly 1 at p = 1
            s.open = WingGeometry.smooth(p / 0.8f)
                    + 0.14f * (float) Math.sin(Math.PI * WingGeometry.clamp01((p - 0.5f) / 0.5f));
            s.openVel = 0f;
            s.emerge = WingGeometry.smooth(p / 0.35f);
            float bump = WingGeometry.smooth(p / 0.45f) * (1f - WingGeometry.smooth((p - 0.45f) / 0.55f));
            s.grow = 1f + (PEAK_GROW - 1f) * bump;
            s.aura = Math.max(s.aura, 1f - WingGeometry.smooth(p));
            s.ring = Math.max(s.ring, 1f - 0.5f * p);
            float calm = WingGeometry.smooth(p);
            s.amp = WingGeometry.lerp(WingGeometry.rad(18f), ampT, calm);
            s.speed = WingGeometry.lerp(11f, speedT, calm);
        }

        if (s.stage == STAGE_TAKEOFF) {
            // wings sweep wide, beat hard with a strong up/down sweep, then ease back into the normal pose
            float p = Math.min(1f, s.stageT / TAKEOFF_TIME);
            float calm = WingGeometry.smooth((p - 0.6f) / 0.4f);
            s.open = Math.max(s.open, WingGeometry.smooth(p / 0.25f));
            s.openVel = 0f;
            s.grow = 1f + 0.25f * (float) Math.sin(Math.PI * p);
            s.amp = WingGeometry.lerp(WingGeometry.rad(20f), ampT, calm);
            s.speed = WingGeometry.lerp(12f, speedT, calm);
            s.dihedral = Math.max(s.dihedral, 0.5f * (float) Math.sin(Math.PI * p));
        }

        if (dt > 0f) {
            s.phase += s.speed * dt * flap;
            if (s.phase > 6.2831855f) {
                s.phase -= 6.2831855f;
                if (s.stage == STAGE_BURST || s.stage == STAGE_TAKEOFF) {
                    s.events |= EV_FLAP;
                }
            }
        }

        if (states.size() > 48) {
            states.values().removeIf(st -> now - st.lastSeenNanos > 15_000_000_000L);
        }
        return s;
    }

    /** Forgets a player (elytra taken off): no wings, no particles, and they unfurl afresh next time. */
    public void remove(int id) {
        states.remove(id);
    }

    /** Forgets everyone: a new world or dimension starts with no wings out and no queued triggers. */
    public void clear() {
        states.clear();
    }

    /** The last known state for a player id, or null if they were never rendered. */
    public State peek(int id) {
        return states.get(id);
    }
}
