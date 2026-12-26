package com.tempestwings;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
import net.minecraft.registry.RegistryWrapper;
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

    static boolean isWeapon(ItemStack stack) {
        String id = id(stack);
        return id.equals("mace") || id.equals("trident") || id.endsWith("_sword") || id.endsWith("_axe")
                || id.endsWith("_spear");
    }

    /** What to fight with on the ground: an axe or spear for those styles, else a sword, else any weapon. */
    ItemStack weapon(int behaviour) {
        String want = behaviour == BotCommand.AXE ? "_axe" : behaviour == BotCommand.SPEAR ? "_spear" : "_sword";
        ItemStack found = find(s -> id(s).endsWith(want));
        return found.isEmpty() ? find(Loadout::isWeapon) : found;
    }

    /** For a copied loadout: what you held if it fights, else a weapon you carry, else nothing. Never an invented one. */
    ItemStack copiedWeapon(ItemStack held, int behaviour) {
        return isWeapon(held) ? held.copy() : weapon(behaviour);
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

    /** The practice mode these items are for; a weapon in {@code held} outranks the leftmost one. */
    int detect(ItemStack held) {
        String first = isWeapon(held) ? id(held)
                : stacks.values().stream().filter(Loadout::isWeapon).map(Loadout::id).findFirst().orElse("");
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

    static Path file(ServerPlayerEntity player, int slot) {
        return FabricLoader.getInstance().getConfigDir().resolve("tempestclient-kits")
                .resolve(player.getUuid() + "-" + (slot + 1) + ".nbt");
    }

    int size() {
        return stacks.size();
    }

    /** Every stack through the game's own codec (components, enchantments, damage, contents). All or nothing. */
    NbtCompound toNbt(RegistryWrapper.WrapperLookup registries) throws IOException {
        var ops = registries.getOps(NbtOps.INSTANCE);
        NbtCompound root = new NbtCompound();
        for (var e : stacks.entrySet()) {
            var encoded = ItemStack.CODEC.encodeStart(ops, e.getValue());
            NbtElement nbt = encoded.result().orElseThrow(() -> new IOException("cannot store " + id(e.getValue())));
            root.put(e.getKey(), nbt);
        }
        return root;
    }

    /** The reverse of {@link #toNbt}. An entry that cannot be read fails the whole kit: nothing is dropped quietly. */
    static Loadout fromNbt(NbtCompound root, RegistryWrapper.WrapperLookup registries) throws IOException {
        var ops = registries.getOps(NbtOps.INSTANCE);
        Loadout l = new Loadout();
        for (String slot : root.getKeys()) {
            if (!WORN.contains(slot) && !slot.matches("[0-9]|[12][0-9]|3[0-5]")) {
                throw new IOException("unknown slot " + slot);
            }
            ItemStack stack = ItemStack.CODEC.parse(ops, root.get(slot)).result()
                    .orElseThrow(() -> new IOException("the item in slot " + slot + " cannot be read"));
            l.put(slot, stack);
        }
        if (l.isEmpty()) {
            throw new IOException("the kit holds nothing");
        }
        return l;
    }

    void save(ServerPlayerEntity player, int slot) throws IOException {
        NbtCompound root = toNbt(player.getRegistryManager());
        Path file = file(player, slot);
        Files.createDirectories(file.getParent());
        // written beside, then swapped in: a failed or interrupted save leaves the old kit
        writeAtomically(root, file);
    }

    static void writeAtomically(NbtCompound root, Path file) throws IOException {
        Path part = file.resolveSibling(file.getFileName() + ".part");
        NbtIo.writeCompressed(root, part);
        try {
            Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** The saved kit, or null when the slot is empty. Throws when a file is there but cannot be read in full. */
    static Loadout read(ServerPlayerEntity player, int slot) throws IOException {
        Path file = file(player, slot);
        if (!Files.exists(file)) {
            return null;
        }
        try {
            return fromNbt(NbtIo.readCompressed(file, NbtSizeTracker.of(16L << 20)), player.getRegistryManager());
        } catch (RuntimeException e) { // damaged NBT is reported unchecked
            throw new IOException("the file is damaged", e);
        }
    }
}
