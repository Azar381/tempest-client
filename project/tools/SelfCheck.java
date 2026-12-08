/*
 * Self-check of the Minecraft-free classes (no Gradle needed). From the project root:
 *   javac -d build/selfcheck -sourcepath src/main/java tools/SelfCheck.java
 *   java -cp build/selfcheck SelfCheck
 */
import com.tempestwings.*;

public class SelfCheck {
    static void must(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        // camera presets
        must(CameraPath.PRESETS.length == CameraPath.PRESET_NAMES.length, "preset names");
        for (String p : CameraPath.PRESETS) must(CameraPath.valid(p), "preset " + p);

        // practice bot data
        for (int l = 0; l < BotCommand.LEVELS.size(); l++) {
            BotCommand.Level t = BotCommand.level(l);
            must(t.speed() > 0 && t.hitChance() < 1f, "level " + l);
            if (l > 0) {
                BotCommand.Level e = BotCommand.level(l - 1);
                must(t.attackTicks() < e.attackTicks() && t.speed() > e.speed() && t.stagger() < e.stagger(),
                        "harder than " + (l - 1));
            }
        }
        for (int m = 0; m < BotCommand.MODES.size(); m++) must(!BotCommand.kit(m).isEmpty(), "kit " + m);
        must(BotCommand.MY_KITS.size() == BotCommand.MODES.size() + 1, "player kits");
        must(BotCommand.level(99) == BotCommand.level(3), "clamped");
        must(BotCommand.material(0, 0).equals("iron") && BotCommand.material(3, 0).equals("netherite"), "gear");
        must(BotCommand.smashDamage(1) == 6f && BotCommand.smashDamage(3) == 18f
                && BotCommand.smashDamage(8) == 28f && BotCommand.smashDamage(10) == 30f, "smash");

        // motion blur: off at zero, less kept per frame at low FPS, never above the last level
        must(BlurMath.level(0f, 1f / 60f) == 0, "blur off");
        must(BlurMath.level(0.7f, 1f / 15f) < BlurMath.level(0.7f, 1f / 60f), "blur fps");
        must(BlurMath.level(1f, 1f / 500f) == BlurMath.LEVELS, "blur cap");
        must(BlurMath.level(0.4f, 1f / 60f, 5) == 5, "blur level remains stable near boundary");
        must(BlurMath.level(0.4f, 1f / 60f, 4) == 5, "blur level changes after leaving hysteresis band");
        must(BlurMath.level(0.4f, 1f / 60f, 6) == 5, "blur level falls after leaving hysteresis band");
        must(BlurMath.level(0.4f, Float.NaN, 5) == 5, "blur handles invalid frame time");

        // the two wings mirror each other exactly through a flap
        for (WingModels.Def d : WingModels.all()) {
            for (float phase = 0f; phase < 6.3f; phase += 0.7f) {
                WingGeometry.Pose pose = new WingGeometry.Pose(1f, 0f, phase, 0.35f);
                java.util.List<float[]> left = new java.util.ArrayList<>();
                java.util.List<float[]> right = new java.util.ArrayList<>();
                d.model().build(pose, WingGeometry.Layer.MAIN, -1, 1f, 1f, WingModel.Part.MAIN,
                        (p, uv, sd) -> left.add(p.clone()));
                d.model().build(pose, WingGeometry.Layer.MAIN, 1, 1f, 1f, WingModel.Part.MAIN,
                        (p, uv, sd) -> right.add(p.clone()));
                must(left.size() == right.size() && !left.isEmpty(), d.id() + " quad count");
                for (int q = 0; q < left.size(); q++)
                    for (int i = 0; i < 12; i++) {
                        float mirrored = i % 3 == 0 ? -right.get(q)[i] : right.get(q)[i];
                        must(Math.abs(left.get(q)[i] - mirrored) < 1e-4f, d.id() + " symmetric");
                    }
            }
        }

        // F10 chord
        MenuChord c = new MenuChord();
        must(c.step(true, true, false, false) == MenuChord.Action.NONE && c.armed(), "armed");
        must(c.step(false, false, false, false) == MenuChord.Action.PRIMARY, "tap opens on release");
        must(c.step(false, false, false, false) == MenuChord.Action.NONE, "only once");
        must(c.step(true, false, false, false) == MenuChord.Action.PRIMARY, "press+release in one tick");
        c.step(true, true, false, false);
        must(c.step(false, true, true, false) == MenuChord.Action.ALTERNATE, "chord");
        must(c.step(false, false, false, false) == MenuChord.Action.NONE && !c.armed(), "no primary after chord");
        c.step(true, true, false, false);
        must(c.step(false, true, false, true) == MenuChord.Action.NONE, "screen cancels");
        must(c.step(false, false, false, false) == MenuChord.Action.NONE, "stays cancelled");

        // takeoff when gliding starts
        for (boolean auto : new boolean[]{true, false})
            for (boolean wearing : new boolean[]{true, false}) {
                WingAnimator a = WingAnimator.INSTANCE;
                a.remove(1);
                a.update(1, 0f, in(wearing, false, auto));
                WingAnimator.State s = a.update(1, 1f, in(wearing, true, auto));
                must((s.stage == WingAnimator.STAGE_TAKEOFF) == (auto && wearing), "takeoff " + auto + " " + wearing);
            }

        for (WingModels.Def d : WingModels.all()) {
            for (float glide : new float[]{0f, 1f}) {
                for (int side : new int[]{-1, 1}) {
                    for (WingModel.Part part : WingModel.Part.values()) {
                        d.model().build(new WingGeometry.Pose(1f, glide, 0.7f, 0.2f), WingGeometry.Layer.MAIN, side,
                                1f, 1f, part, (p, uv, sd) -> {
                                    for (float v : p) must(Float.isFinite(v), d.id() + " finite");
                                });
                    }
                }
            }
        }
        // gliding wings stay on the back (torso back face: |x| <= .25, y 0..0.75, z .125) through the whole beat
        for (WingModels.Def d : WingModels.all()) {
            for (int p = 0; p < 24; p++) {
                float[] gap = {99f};
                WingGeometry.Pose pose = new WingGeometry.Pose(1f, 1f, p * 0.2618f, 0.1f, 1f, 0.52f);
                for (WingModel.Part part : WingModel.Part.values()) {
                    d.model().build(pose, WingGeometry.Layer.MAIN, 1, 1f, 1f, part, (q, uv, sd) -> {
                        for (int k = 0; k < 4; k++) {
                            float dx = Math.max(0, Math.abs(q[k * 3]) - 0.25f);
                            float dy = Math.max(0, Math.max(-q[k * 3 + 1], q[k * 3 + 1] - 0.75f));
                            float dz = Math.max(0, q[k * 3 + 2] - 0.125f);
                            gap[0] = Math.min(gap[0], (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
                        }
                    });
                }
                must(gap[0] < 0.1f, d.id() + " floats " + gap[0] + " off the back at beat " + p);
            }
        }

        // the manual flap (also used on summon and style switch) only plays with the wings out
        for (boolean wearing : new boolean[]{true, false}) {
            WingAnimator a = WingAnimator.INSTANCE;
            a.remove(1);
            a.update(1, 0f, in(wearing, false, true));
            a.takeoff(1);
            WingAnimator.State s = a.update(1, 1f, in(wearing, false, true));
            must((s.stage == WingAnimator.STAGE_TAKEOFF) == wearing, "manual flap " + wearing);
        }
        System.out.println("SELF-CHECK OK");
    }

    static WingAnimator.Input in(boolean wearing, boolean gliding, boolean autoTakeoff) {
        return new WingAnimator.Input(wearing, gliding, false, false, 0f, !gliding, false, 0f, 1f, 0f, autoTakeoff);
    }
}
