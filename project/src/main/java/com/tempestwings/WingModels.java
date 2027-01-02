package com.tempestwings;

import java.util.LinkedHashMap;
import java.util.Map;

/** Which rig each wing style uses, plus the size of its smaller lower pair (0 = none). No Minecraft imports. */
public final class WingModels {
    private WingModels() {}

    public record Def(String id, WingModel model, float lowerScale) {}

    private static final Map<String, Def> DEFS = new LinkedHashMap<>();

    private static void add(String id, WingModel model, float lowerScale) {
        DEFS.put(id, new Def(id, model, lowerScale));
    }

    static {
        add("void", new FeatherWing(FeatherWing.CLASSIC), 0.62f);
        add("storm", new FeatherWing(FeatherWing.SWEPT), 0.50f);
        add("nature", new FeatherWing(FeatherWing.CLASSIC), 0.55f);
        add("frost", new FeatherWing(FeatherWing.SWEPT), 0.55f);
        add("flame", new FeatherWing(FeatherWing.FLAME), 0.60f);
        add("devil", new MembraneWing(MembraneWing.BAT), 0.50f);
        add("dragon", new MembraneWing(MembraneWing.DRAGON), 0f);
        add("ender", new MembraneWing(MembraneWing.ENDER), 0.50f);
        add("wither", new MembraneWing(MembraneWing.WITHER), 0f);
        add("angel", new FeatherWing(FeatherWing.ANGEL), 0.65f);
        add("phoenix", new FeatherWing(FeatherWing.PHOENIX), 0.60f);
        add("crystal", new FeatherWing(FeatherWing.SWEPT), 0.55f);
        add("galaxy", new FeatherWing(FeatherWing.CLASSIC), 0.60f);
        add("fairy", new StripWing(WingGeometry.INSECT), 0.55f);
        add("custom", new StripWing(WingGeometry.INSECT), 0.55f);
    }

    /** The rig for a style id (falls back to the first style if the id is unknown). */
    public static WingModel get(String id) {
        Def d = DEFS.get(id);
        return (d != null ? d : DEFS.values().iterator().next()).model();
    }

    public static Def def(String id) {
        return DEFS.get(id);
    }

    public static Iterable<Def> all() {
        return DEFS.values();
    }
}
