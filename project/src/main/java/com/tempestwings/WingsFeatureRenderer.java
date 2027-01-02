package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;

/**
 * Draws the big animated wings, the reveal aura and the rune circle on your own character after the
 * wings key was pressed, only while an elytra is worn. The vanilla elytra layer is skipped meanwhile
 * (ElytraFeatureRendererMixin), and is back to its normal vanilla look as soon as the wings are folded away.
 *
 * <p><b>Colour and water.</b> The wing surfaces use {@link RenderLayers#text}: unlit (texture x tint, so a face looks
 * the same whichever way it turns) and depth-writing. The lit entity layers shade by the normal and the face
 * direction, which turned flapping feathers into dark patches. Entities are drawn before the translucent water pass,
 * so writing depth also keeps water behind the wings from painting over them. Only the additive halo, the reveal
 * aura and the ground ring stay on non-depth-writing layers.
 */
public class WingsFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final int FULL_BRIGHT = 0xF000F0;
    /** The ring and aura are two-sided: the second face sits this far (in blocks) behind the first. */
    private static final float EPS = 0.003f;
    /** The halo is only slightly larger than the wing: a bigger copy reads as a duplicate outline. */
    private static final float HALO_SCALE = 1.015f;

    public WingsFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        if (!WingConfig.enabled || state.invisible) {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        // the wings are only ever yours: nobody else sees them, and they stay hidden until the wings key
        if (mc.player == null || state.id != mc.player.getId()) {
            return;
        }
        // while the menu is open the wings are forced out (live preview, see them in third person)
        boolean preview = WingVisibility.previewing(state.id);

        // no elytra, no wings: not even the fold-away or the preview. Forgetting the state also stops particles.
        if (!WingVisibility.isElytra(state.equippedChestStack)) {
            WingAnimator.INSTANCE.remove(state.id);
            return;
        }
        boolean wearing = preview || WingConfig.wingsActive;
        if (!wearing && !WingVisibility.lingering(state.id)) {
            return;
        }

        boolean onGround = preview || mc.player.isOnGround();
        float speed = preview ? 0f : (float) mc.player.getVelocity().length();

        // the reveal is started by the wings key / Reveal button (WingAnimator.trigger), never automatically
        WingAnimator.State anim = WingAnimator.INSTANCE.update(state.id, state.age,
                new WingAnimator.Input(wearing, state.isGliding, state.isInSneakingPose, state.isSwimming,
                        state.limbSwingAmplitude, onGround, false, speed, WingConfig.flapSpeed,
                        mc.player.getBodyYaw(), WingConfig.autoTakeoff && !preview));

        boolean showWings = anim.open >= 0.02f;
        boolean showRing = WingConfig.ring && anim.ring > 0.02f;
        boolean showAura = anim.aura > 0.02f;
        if (!showWings && !showRing && !showAura) {
            return;
        }

        WingStyle style = preview && WingConfig.previewStyle != null ? WingConfig.previewStyle : WingConfig.style;
        if (style == WingStyle.CUSTOM) {
            CustomWings.ensure();
        }
        WingModel model = style.model;
        float scale = WingConfig.scale * anim.grow;

        // aura and wings hang off the torso (it leans when sneaking, twists when swinging); the ring stays on the ground
        matrices.push();
        getContextModel().body.applyTransform(matrices);

        if (showAura) {
            float half = model.reach() * WingConfig.scale * (0.30f + 0.95f * anim.aura);
            float angle = state.age * 0.03f;
            int a = Math.round(255f * Math.min(1f, anim.aura) * 0.85f);
            int color = (a << 24) | style.accent;
            queue.submitCustom(matrices, RenderLayers.eyes(WingStyle.AURA_TEXTURE),
                    (entry, vc) -> emitAura(vc, entry, half, angle, color));
        }

        if (showWings) {
            WingGeometry.Pose pose = anim.pose();
            int alpha = Math.round(255f * Math.min(1f, anim.open * 2f));
            // the smaller lower pair goes first so the main pair is drawn over it
            if (WingConfig.secondPair && style.lowerScale > 0f) {
                drawPair(queue, matrices, style, model, WingGeometry.Layer.lower(style.lowerScale), pose, scale,
                        (alpha << 24) | 0xC4C4C4, anim.phase);
            }
            drawPair(queue, matrices, style, model, WingGeometry.Layer.MAIN, pose, scale,
                    (alpha << 24) | 0xFFFFFF, anim.phase);
        }

        matrices.pop();

        // rune circle on the ground while standing still
        if (showRing) {
            float ring = anim.ring;
            float radius = 0.58f * model.reach() * scale * (0.55f + 0.45f * ring);
            float angle = state.age * 0.0175f;
            int ringColor = (Math.round(240f * ring) << 24) | 0xFFFFFF;
            queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(style.ringTexture),
                    (entry, vc) -> emitRing(vc, entry, radius, angle, ringColor));
        }
    }

    /**
     * One pair of wings: the solid self-lit wing (plus its bones, for bone-and-skin wings), and a
     * slightly bigger pulsing additive halo.
     */
    private static void drawPair(OrderedRenderCommandQueue queue, MatrixStack matrices, WingStyle style,
                                 WingModel model, WingGeometry.Layer layer, WingGeometry.Pose pose,
                                 float scale, int argb, float phase) {
        // unlit, depth-writing layer: see the class comment
        drawPart(queue, matrices, RenderLayers.text(style.wingTexture), model,
                WingModel.Part.MAIN, layer, pose, scale, 1.0f, argb);
        if (model.hasBones()) {
            drawPart(queue, matrices, RenderLayers.text(style.armTexture), model,
                    WingModel.Part.BONE, layer, pose, scale, 1.0f, argb);
        }

        float glow = WingConfig.glow;
        if (glow > 0.02f) {
            float pulse = 0.75f + 0.25f * (float) Math.sin(phase * 1.7f + layer.phaseOffset());
            int baseAlpha = argb >>> 24;
            // feathers overlap a lot, so their additive halo has to be much fainter than a bat wing's
            float haloK = model instanceof FeatherWing ? 0.12f : 0.30f;
            int haloAlpha = Math.round(baseAlpha * haloK * glow * pulse);
            int haloColor = (haloAlpha << 24) | (argb & 0xFFFFFF);
            drawPart(queue, matrices, RenderLayers.eyes(style.wingTexture), model, WingModel.Part.MAIN, layer, pose,
                    scale, HALO_SCALE, haloColor);
        }
    }

    private static void drawPart(OrderedRenderCommandQueue queue, MatrixStack matrices,
                                 net.minecraft.client.render.RenderLayer layer, WingModel model, WingModel.Part part,
                                 WingGeometry.Layer wingLayer, WingGeometry.Pose pose, float scale, float inflate,
                                 int argb) {
        queue.submitCustom(matrices, layer, (entry, vc) -> {
            WingGeometry.QuadSink sink = (p, uv, side) -> emitQuad(vc, entry, p, uv, argb);
            model.build(pose, wingLayer, -1, scale, inflate, part, sink);
            model.build(pose, wingLayer, 1, scale, inflate, part, sink);
        });
    }

    /**
     * Emits one wing quad with both windings at the same position, so it is visible from both sides. Both are unlit and
     * identical, so there is nothing for them to z-fight over.
     */
    private static void emitQuad(VertexConsumer vc, MatrixStack.Entry entry, float[] p, float[] uv, int argb) {
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k;
                vc.vertex(entry, p[i * 3], p[i * 3 + 1], p[i * 3 + 2])
                        .color(argb)
                        .texture(uv[i * 2], uv[i * 2 + 1])
                        .overlay(OverlayTexture.DEFAULT_UV)
                        .light(FULL_BRIGHT)
                        .normal(entry, 0f, -1f, 0f);
            }
        }
    }

    /** A flat, slowly turning square just above the feet (y = +1.5 is ground level in model space). */
    private static void emitRing(VertexConsumer vc, MatrixStack.Entry entry, float radius, float angle, int argb) {
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        float[] cx = {-1f, 1f, 1f, -1f};
        float[] cz = {-1f, -1f, 1f, 1f};
        float[] us = {0f, 1f, 1f, 0f};
        float[] vs = {0f, 0f, 1f, 1f};
        for (int pass = 0; pass < 2; pass++) {
            float y = 1.48f + (pass == 0 ? -EPS : EPS);
            float ny = pass == 0 ? -1f : 1f;
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k;
                float x = cx[i] * radius;
                float z = cz[i] * radius;
                vc.vertex(entry, x * c - z * s, y, x * s + z * c)
                        .color(argb)
                        .texture(us[i], vs[i])
                        .overlay(OverlayTexture.DEFAULT_UV)
                        .light(FULL_BRIGHT)
                        .normal(entry, 0f, ny, 0f);
            }
        }
    }

    /** The glow / ray sprite standing upright behind the back, slowly turning. */
    private static void emitAura(VertexConsumer vc, MatrixStack.Entry entry, float half, float angle, int argb) {
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        float[] cx = {-1f, 1f, 1f, -1f};
        float[] cy = {-1f, -1f, 1f, 1f};
        float[] us = {0f, 1f, 1f, 0f};
        float[] vs = {0f, 0f, 1f, 1f};
        for (int pass = 0; pass < 2; pass++) {
            float z = 0.10f + (pass == 0 ? -EPS : EPS);
            float nz = pass == 0 ? -1f : 1f;
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k;
                float x = cx[i] * half;
                float y = cy[i] * half;
                vc.vertex(entry, x * c - y * s, 0.45f + x * s + y * c, z)
                        .color(argb)
                        .texture(us[i], vs[i])
                        .overlay(OverlayTexture.DEFAULT_UV)
                        .light(FULL_BRIGHT)
                        .normal(entry, 0f, 0f, nz);
            }
        }
    }
}
