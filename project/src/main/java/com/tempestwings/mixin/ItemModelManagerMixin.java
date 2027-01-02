package com.tempestwings.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.tempestwings.MixinProof;
import com.tempestwings.Totems;
import com.tempestwings.WingConfig;

import net.minecraft.client.item.ItemModelManager;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/**
 * The chosen custom totem: every Totem of Undying drawn on this client (hand, inventory, dropped, worn, the pop in
 * front of the screen) is shown with the model data of the design. Only a copy used for drawing is changed, so the
 * real stack, the server and the totem's effect are untouched. A totem that already carries model data (given
 * by a server) keeps it.
 */
@Mixin(ItemModelManager.class)
public abstract class ItemModelManagerMixin {
    // clearAndUpdate is the public entry and calls update; both are named so either way the stack is replaced once
    @ModifyVariable(method = {"clearAndUpdate", "update"}, at = @At("HEAD"), argsOnly = true)
    private ItemStack tempest$totem(ItemStack stack) {
        MixinProof.hit(MixinProof.TOTEM_MODEL);
        Totems.Totem pick = Totems.at(WingConfig.customTotem);
        if (pick == null || !stack.isOf(Items.TOTEM_OF_UNDYING) || stack.contains(DataComponentTypes.CUSTOM_MODEL_DATA)) {
            return stack;
        }
        ItemStack styled = stack.copy();
        styled.set(DataComponentTypes.CUSTOM_MODEL_DATA,
                new CustomModelDataComponent(List.of((float) pick.modelData()), List.of(), List.of(), List.of()));
        return styled;
    }
}
