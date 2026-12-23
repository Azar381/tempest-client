package com.tempestwings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.potion.Potions;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * What a fighter carries, by slot: "0".."35" (0 to 8 are the hotbar), "head", "chest", "legs", "feet", "offhand".
 * A built-in kit, your own inventory, or one of your saved kits.
 */
final class Loadout {
    static final List<String> WORN = List.of("head", "chest", "legs", "feet", "offhand");
    private static final EquipmentSlot[] WORN_SLOTS =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    private final Map<String, ItemStack> stacks = new LinkedHashMap<>();

    void put(String slot, ItemStack stack) {
        if (!stack.isEmpty()) {
            stacks.put(slot, stack);
        }
    }

    ItemStack get(String slot) {
        return stacks.getOrDefault(slot, ItemStack.EMPTY).copy();
    }

    boolean isEmpty() {
        return stacks.isEmpty();
    }

    static String id(ItemStack stack) {
        return Registries.ITEM.getId(stack.getItem()).getPath();
    }

    static Map<String, Integer> enchants(ItemStack stack) {
        Map<String, Integer> found = new java.util.HashMap<>();
        for (var e : stack.getEnchantments().getEnchantmentEntries()) {
            e.getKey().getKey().ifPresent(k -> found.put(k.getValue().getPath(), e.getIntValue()));
        }
        return found;
    }

    /** A copy of the first matching stack, or an empty one. */
    ItemStack find(Predicate<ItemStack> wanted) {
        for (ItemStack stack : stacks.values()) {
            if (wanted.test(stack)) {
                return stack.copy();
            }
        }
        return ItemStack.EMPTY;
    }

    boolean has(String item) {
        return !find(s -> id(s).equals(item)).isEmpty();
    }

    private static boolean isWeapon(ItemStack stack) {
        String id = id(stack);
        return id.equals("mace") || id.endsWith("_sword") || id.endsWith("_axe") || id.endsWith("_spear");
    }

    /** What to fight with on the ground: an axe or spear for those styles, else a sword, else any weapon. */
    ItemStack weapon(int behaviour) {
        String want = behaviour == BotCommand.AXE ? "_axe" : behaviour == BotCommand.SPEAR ? "_spear" : "_sword";
        ItemStack found = find(s -> id(s).endsWith(want));
        return found.isEmpty() ? find(Loadout::isWeapon) : found;
    }

    /** The Density mace if there is one, else any mace. */
    ItemStack mace() {
        ItemStack dense = find(s -> s.isOf(Items.MACE) && enchants(s).containsKey("density"));
        return dense.isEmpty() ? find(s -> s.isOf(Items.MACE)) : dense;
    }

    boolean hasHealingSplash() {
        return !find(s -> {
            PotionContentsComponent potion = s.get(DataComponentTypes.POTION_CONTENTS);
            return s.isOf(Items.SPLASH_POTION) && potion != null
                    && (potion.matches(Potions.STRONG_HEALING) || potion.matches(Potions.HEALING));
        }).isEmpty();
    }

    /** The practice mode these items are for. */
    int detect() {
        String first = stacks.values().stream().filter(Loadout::isWeapon).map(Loadout::id).findFirst().orElse("");
        return BotCommand.detect(stacks.values().stream().map(Loadout::id).collect(Collectors.toSet()), first,
                hasHealingSplash());
    }

    static Loadout of(ServerPlayerEntity player) {
        Loadout l = new Loadout();
        for (int i = 0; i < 36; i++) {
            l.put(Integer.toString(i), player.getInventory().getStack(i).copy());
        }
        for (int i = 0; i < WORN_SLOTS.length; i++) {
            l.put(WORN.get(i), player.getEquippedStack(WORN_SLOTS[i]).copy());
        }
        return l;
    }

    /** Replaces the whole inventory with this loadout. */
    void give(ServerPlayerEntity player) {
        player.getInventory().clear();
        stacks.forEach((slot, stack) -> {
            int worn = WORN.indexOf(slot);
            if (worn >= 0) {
                player.equipStack(WORN_SLOTS[worn], stack.copy());
            } else {
                player.getInventory().setStack(Integer.parseInt(slot), stack.copy());
            }
        });
    }

    private static Path file(ServerPlayerEntity player, int slot) {
        return FabricLoader.getInstance().getConfigDir().resolve("tempestclient-kits")
                .resolve(player.getUuid() + "-" + (slot + 1) + ".nbt");
    }

    void save(ServerPlayerEntity player, int slot) throws IOException {
        var ops = player.getRegistryManager().getOps(NbtOps.INSTANCE);
        NbtCompound root = new NbtCompound();
        for (var e : stacks.entrySet()) {
            NbtElement nbt = ItemStack.CODEC.encodeStart(ops, e.getValue()).result()
                    .orElseThrow(() -> new IOException("cannot store " + id(e.getValue())));
            root.put(e.getKey(), nbt);
        }
        Path file = file(player, slot);
        Files.createDirectories(file.getParent());
        // written beside, then swapped in: a failed save leaves the old kit
        Path part = file.resolveSibling(file.getFileName() + ".part");
        NbtIo.writeCompressed(root, part);
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** The saved kit, or null when the slot is empty or unreadable. */
    static Loadout read(ServerPlayerEntity player, int slot) {
        Path file = file(player, slot);
        if (!Files.exists(file)) {
            return null;
        }
        try {
            NbtCompound root = NbtIo.readCompressed(file, NbtSizeTracker.ofUnlimitedBytes());
            var ops = player.getRegistryManager().getOps(NbtOps.INSTANCE);
            Loadout l = new Loadout();
            List<String> slots = new ArrayList<>();
            for (int i = 0; i < 36; i++) {
                slots.add(Integer.toString(i));
            }
            slots.addAll(WORN);
            for (String s : slots) {
                NbtElement nbt = root.get(s);
                if (nbt != null) {
                    ItemStack.CODEC.parse(ops, nbt).result().ifPresent(stack -> l.put(s, stack));
                }
            }
            return l.isEmpty() ? null : l;
        } catch (IOException e) {
            return null;
        }
    }
}
