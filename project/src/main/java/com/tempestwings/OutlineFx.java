package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.state.OutlineRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.shape.VoxelShape;

/**
 * Your own colours on the box around the block you are looking at. It draws the same shape on the same
 * depth-tested layers as the game, so it can never be seen through a wall.
 */
public final class OutlineFx {
    private OutlineFx() {}

    private static OutlineRenderState filled;
    private static MatrixStack filledIn;
    private static double filledX;
    private static double filledY;
    private static double filledZ;

    /** Replaces the game's outline; false leaves it to the game (off, or the high contrast setting). */
    public static boolean draw(MatrixStack matrices, VertexConsumer lines, double cameraX, double cameraY,
            double cameraZ, OutlineRenderState state, float lineWidth) {
        if (!WingConfig.outlineOn || state.highContrast()) {
            return false;
        }
        MixinProof.hit(MixinProof.BLOCK_OUTLINE);
        VoxelShape shape = state.shape();
        if (shape.isEmpty()) {
            return true;
        }
        double x = state.pos().getX() - cameraX;
        double y = state.pos().getY() - cameraY;
        double z = state.pos().getZ() - cameraZ;
        MatrixStack.Entry entry = matrices.peek();
        float width = lineWidth * WingConfig.outlineWidth / 100f;
        double low = shape.getBoundingBox().minY;
        double tall = Math.max(0.001, shape.getBoundingBox().maxY - low);
        float seconds = seconds();
        shape.forEachEdge((x1, y1, z1, x2, y2, z2) -> {
            float nx = (float) (x2 - x1);
            float ny = (float) (y2 - y1);
            float nz = (float) (z2 - z1);
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            lines.vertex(entry, (float) (x1 + x), (float) (y1 + y), (float) (z1 + z))
                    .color(colour((float) ((y1 - low) / tall), seconds))
                    .normal(entry, nx / length, ny / length, nz / length).lineWidth(width);
            lines.vertex(entry, (float) (x2 + x), (float) (y2 + y), (float) (z2 + z))
                    .color(colour((float) ((y2 - low) / tall), seconds))
                    .normal(entry, nx / length, ny / length, nz / length).lineWidth(width);
        });
        filled = WingConfig.outlineFill > 0 ? state : null;
        filledIn = matrices;
        filledX = x;
        filledY = y;
        filledZ = z;
        return true;
    }

    /** Tints the faces of the block whose outline was just drawn. */
    public static void fill(VertexConsumerProvider.Immediate immediate) {
        OutlineRenderState state = filled;
        if (state == null) {
            return;
        }
        filled = null;
        MatrixStack.Entry entry = filledIn.peek();
        VertexConsumer quads = immediate.getBuffer(RenderLayers.debugQuads());
        float seconds = seconds();
        double low = state.shape().getBoundingBox().minY;
        double tall = Math.max(0.001, state.shape().getBoundingBox().maxY - low);
        state.shape().forEachBox((x1, y1, z1, x2, y2, z2) -> {
            float e = 0.002f; // just outside the block, so the two do not flicker
            float ax = (float) (x1 + filledX) - e;
            float ay = (float) (y1 + filledY) - e;
            float az = (float) (z1 + filledZ) - e;
            float bx = (float) (x2 + filledX) + e;
            float by = (float) (y2 + filledY) + e;
            float bz = (float) (z2 + filledZ) + e;
            int under = faded(colour((float) ((y1 - low) / tall), seconds));
            int over = faded(colour((float) ((y2 - low) / tall), seconds));
            quad(quads, entry, under, ax, ay, az, bx, ay, az, bx, ay, bz, ax, ay, bz);
            quad(quads, entry, over, ax, by, az, ax, by, bz, bx, by, bz, bx, by, az);
            side(quads, entry, under, over, ax, az, bx, az, ay, by);
            side(quads, entry, under, over, bx, az, bx, bz, ay, by);
            side(quads, entry, under, over, bx, bz, ax, bz, ay, by);
            side(quads, entry, under, over, ax, bz, ax, az, ay, by);
        });
        immediate.draw(RenderLayers.debugQuads());
    }

    private static void quad(VertexConsumer out, MatrixStack.Entry entry, int argb, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3, float x4, float y4, float z4) {
        out.vertex(entry, x1, y1, z1).color(argb);
        out.vertex(entry, x2, y2, z2).color(argb);
        out.vertex(entry, x3, y3, z3).color(argb);
        out.vertex(entry, x4, y4, z4).color(argb);
    }

    private static void side(VertexConsumer out, MatrixStack.Entry entry, int under, int over, float x1, float z1,
            float x2, float z2, float low, float high) {
        out.vertex(entry, x1, low, z1).color(under);
        out.vertex(entry, x2, low, z2).color(under);
        out.vertex(entry, x2, high, z2).color(over);
        out.vertex(entry, x1, high, z1).color(over);
    }

    private static float seconds() {
        return MinecraftClient.getInstance().inGameHud.getTicks() / 20f;
    }

    private static int colour(float height, float seconds) {
        return UiMath.outline(WingConfig.outlineRgb, WingConfig.outlineRgb2, WingConfig.outlineTwo,
                WingConfig.outlineAlpha, height, WingConfig.outlineAnimate && !WingConfig.lowLag, seconds);
    }

    private static int faded(int argb) {
        return (argb >>> 24) * WingConfig.outlineFill / 100 << 24 | (argb & 0xFFFFFF);
    }
}
