package com.tempestwings;

/**
 * One kind of wing mesh. Implementations are pure math (no Minecraft imports) so they can be tested
 * and previewed outside the game.
 *
 * <p>Model space: 1 unit = 1 block, origin at the shoulder line, +y points DOWN, +z points behind the
 * player. A rig may produce two textured parts: the {@link Part#MAIN} surface (feathers / skin) and
 * the {@link Part#BONE} skeleton, which uses its own texture.
 */
public interface WingModel {
    enum Part { MAIN, BONE }

    /** True if {@link Part#BONE} produces geometry. */
    default boolean hasBones() {
        return false;
    }

    /** Roughly how far one wing reaches sideways from the shoulder, in blocks at scale 1. */
    float reach();

    /** Emits every quad of one wing (one side) of one layer. */
    void build(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float scale, float inflate,
               Part part, WingGeometry.QuadSink sink);

    /**
     * A point on the wing surface in model space, for spawning particles. u = 0..1 from the root to
     * the outer edge, r = 0..1 across the wing. Writes x, y, z into out[0..2].
     */
    void point(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float scale, float u, float r,
               float[] out);
}
