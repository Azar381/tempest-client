package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/**
 * Single place that decides whether the wings are on screen. The wings only ever belong to the
 * local player, only while an elytra is worn: they appear after the wings key is pressed (or while
 * the menu previews them), and while they are shown the vanilla elytra layer is skipped
 * (see ElytraFeatureRendererMixin).
 */
public final class WingVisibility {
    private WingVisibility() {}

    /** An elytra, or a modded item that glides like one. */
    public static boolean isElytra(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.isOf(Items.ELYTRA) || stack.contains(DataComponentTypes.GLIDER));
    }

    public static boolean localHasElytra() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null && isElytra(mc.player.getEquippedStack(EquipmentSlot.CHEST));
    }

    public static boolean isLocal(int entityId) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null && mc.player.getId() == entityId;
    }

    /** The menu is open and previewing the wings on the local player. */
    public static boolean previewing(int entityId) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return WingConfig.previewInMenu && mc.currentScreen instanceof WingsScreen && isLocal(entityId);
    }

    /** The wings are supposed to be out right now. */
    public static boolean wanted(int entityId) {
        return WingConfig.enabled && isLocal(entityId) && localHasElytra()
                && (WingConfig.wingsActive || previewing(entityId));
    }

    /** Wings are out, or still unfurling / folding / glowing - the vanilla elytra stays hidden meanwhile. */
    public static boolean showing(int entityId) {
        if (!WingConfig.enabled || !isLocal(entityId) || !localHasElytra()) {
            return false;
        }
        return wanted(entityId) || lingering(entityId);
    }

    /** Wings are being folded away (or the reveal effect is still running) after they were switched off. */
    public static boolean lingering(int entityId) {
        WingAnimator.State s = WingAnimator.INSTANCE.peek(entityId);
        return s != null && (s.open >= 0.02f || s.revealing() || s.aura > 0.02f || s.ring > 0.02f);
    }
}
