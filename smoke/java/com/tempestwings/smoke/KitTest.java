package com.tempestwings.smoke;

import static com.tempestwings.smoke.SmokeTest.bot;
import static com.tempestwings.smoke.SmokeTest.check;
import static com.tempestwings.smoke.SmokeTest.player;
import static com.tempestwings.smoke.SmokeTest.say;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import com.tempestwings.BotCommand;
import com.tempestwings.PvpBot;
import com.tempestwings.WingConfig;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtOps;
import net.minecraft.potion.Potions;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;

/** Saved kits and "Copy my gear", end to end: client request, server, disk, and back. */
final class KitTest {
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.OFFHAND};
    private static final Item[] FILL = {Items.COBBLESTONE, Items.OAK_LOG, Items.ARROW, Items.BREAD, Items.TORCH,
            Items.SAND, Items.GLASS, Items.STONE, Items.DIRT};

    private KitTest() {}

    // ---- what a player carries ----

    /** Slots 0..35, then head, chest, legs, feet, off hand, as copies. */
    private static List<ItemStack> carried(MinecraftServer s) {
        ServerPlayerEntity p = player(s);
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            out.add(p.getInventory().getStack(i).copy());
        }
        for (EquipmentSlot slot : WORN) {
            out.add(p.getEquippedStack(slot).copy());
        }
        return out;
    }

    private static List<ItemStack> carried(TestServerContext server) {
        return server.computeOnServer(KitTest::carried);
    }

    /** Empty when both hold exactly the same items with the same components, else the first few differences. */
    private static String diff(List<ItemStack> want, List<ItemStack> got) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < want.size() && out.length() < 300; i++) {
            if (!ItemStack.areEqual(want.get(i), got.get(i))) {
                out.append(" [slot ").append(i).append(": want ").append(want.get(i)).append(", got ").append(got.get(i))
                        .append(']');
            }
        }
        return out.toString();
    }

    /** The stacks as stored NBT: enchantment entries differ between server instances, their encoding does not. */
    private static List<String> encoded(MinecraftServer s) {
        var ops = s.getRegistryManager().getOps(NbtOps.INSTANCE);
        return carried(s).stream()
                .map(st -> st.isEmpty() ? "" : ItemStack.CODEC.encodeStart(ops, st).getOrThrow().toString()).toList();
    }

    private static void enchant(MinecraftServer s, ItemStack stack, RegistryKey<Enchantment> key, int level) {
        stack.addEnchantment(s.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(key), level);
    }

    /** All 41 slots, with the things a plain item id would lose. {@code variant} makes each kit its own. */
    private static void fillEverything(MinecraftServer s, int variant) {
        ServerPlayerEntity p = player(s);
        p.getInventory().clear();
        for (int i = 0; i < 36; i++) {
            p.getInventory().setStack(i, new ItemStack(FILL[(i + variant) % FILL.length], 1 + (i + variant * 7) % 64));
        }
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        enchant(s, sword, Enchantments.SHARPNESS, 3 + variant);
        sword.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Edge " + variant));
        sword.setDamage(17 + variant);
        p.getInventory().setStack(0, sword);
        ItemStack potion = new ItemStack(Items.SPLASH_POTION);
        potion.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(Potions.STRONG_HEALING));
        p.getInventory().setStack(1, potion);
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponentTypes.CONTAINER,
                ContainerComponent.fromStacks(List.of(new ItemStack(Items.DIAMOND, 3 + variant))));
        p.getInventory().setStack(20, box);
        ItemStack helmet = new ItemStack(Items.NETHERITE_HELMET);
        enchant(s, helmet, Enchantments.PROTECTION, 4);
        p.equipStack(EquipmentSlot.HEAD, helmet);
        ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
        chest.setDamage(100 + variant);
        p.equipStack(EquipmentSlot.CHEST, chest);
        p.equipStack(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        p.equipStack(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
        p.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
    }

    private static void fill(TestServerContext server, int variant) {
        server.runOnServer(s -> fillEverything(s, variant));
    }

    private static void wipe(TestServerContext server) {
        server.runOnServer(s -> player(s).getInventory().clear());
    }

    // ---- asking through the client, as the menu does ----

    private static String state(ClientGameTestContext ctx, int slot) {
        return ctx.computeOnClient(mc -> PvpBot.kitState(slot));
    }

    private static String notice(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> PvpBot.kitNotice());
    }

    private static void save(ClientGameTestContext ctx, int slot) {
        ctx.runOnClient(mc -> PvpBot.saveKit(mc, slot));
        ctx.waitTicks(10);
    }

    private static void give(ClientGameTestContext ctx, int slot) {
        ctx.runOnClient(mc -> {
            WingConfig.myKit = BotCommand.MODES.size() + 1 + slot;
            PvpBot.giveKit(mc);
        });
        ctx.waitTicks(10);
    }

    private static Path kitFile(TestServerContext server, int slot) {
        return server.computeOnServer(s -> FabricLoader.getInstance().getConfigDir().resolve("tempestclient-kits")
                .resolve(player(s).getUuid() + "-" + (slot + 1) + ".nbt"));
    }

    private static void operator(TestServerContext server, boolean on) {
        server.runOnServer(s -> {
            if (on) {
                s.getPlayerManager().addToOperators(player(s).getPlayerConfigEntry());
            } else {
                s.getPlayerManager().removeFromOperators(player(s).getPlayerConfigEntry());
            }
        });
    }

    // ---- singleplayer ----

    static void singleplayer(ClientGameTestContext ctx, TestServerContext server) {
        ctx.runOnClient(PvpBot::remove);
        operator(server, true);
        ctx.waitTicks(5);
        List<List<ItemStack>> kits = savedKits(ctx, server);
        failures(ctx, server, kits.get(0));
        files(ctx, server, kits.get(0));
        withoutOperator(ctx, server);
        copyGear(ctx, server);
        operator(server, false);
        ctx.runOnClient(mc -> {
            WingConfig.myKit = 0;
            WingConfig.botGear = 0;
            WingConfig.botMode = BotCommand.SWORD;
            PvpBot.remove(mc);
        });
        wipe(server);
        ctx.waitTicks(5);
    }

    private static List<List<ItemStack>> savedKits(ClientGameTestContext ctx, TestServerContext server) {
        List<List<ItemStack>> kits = new ArrayList<>();
        // kit 1 and kit 3 are complete, kit 2 is a single item
        fill(server, 0);
        ctx.waitTicks(3);
        kits.add(carried(server));
        save(ctx, 0);
        check(state(ctx, 0).equals("Saved (41 stacks)"), "a full inventory saves (" + state(ctx, 0) + ")");
        wipe(server);
        server.runOnServer(s -> player(s).getInventory().setStack(3, new ItemStack(Items.ENDER_PEARL, 5)));
        kits.add(carried(server));
        save(ctx, 1);
        check(state(ctx, 1).equals("Saved (1 stacks)"), "an almost empty inventory saves (" + state(ctx, 1) + ")");
        fill(server, 2);
        ctx.waitTicks(3);
        kits.add(carried(server));
        save(ctx, 2);

        for (int round = 0; round < 2; round++) {
            for (int k = 0; k < 3; k++) {
                give(ctx, k);
                String bad = diff(kits.get(k), carried(server));
                check(bad.isEmpty(), "round " + (round + 1) + ": saved kit " + (k + 1)
                        + " comes back exactly, nothing left over" + bad);
                check(state(ctx, k).startsWith("Restored"), "kit " + (k + 1) + " reports Restored (" + state(ctx, k) + ")");
            }
        }
        // the client sees the same inventory the server gave
        give(ctx, 0);
        String seen = ctx.computeOnClient(mc -> {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 36; i++) {
                ItemStack st = mc.player.getInventory().getStack(i);
                ItemStack want = kits.get(0).get(i);
                if (!st.isOf(want.getItem()) || st.getCount() != want.getCount()) {
                    b.append(" [").append(i).append(' ').append(st).append(']');
                }
            }
            return b.toString();
        });
        check(seen.isEmpty(), "your screen shows the restored kit" + seen);
        return kits;
    }

    private static void failures(ClientGameTestContext ctx, TestServerContext server, List<ItemStack> first) {
        Path file = kitFile(server, 0);
        Path part = file.resolveSibling(file.getFileName() + ".part");
        try {
            Files.createDirectory(part); // the save cannot write its temporary file
            fill(server, 1);
            save(ctx, 0);
            check(state(ctx, 0).startsWith("Error"), "a failed save says so (" + state(ctx, 0) + " / " + notice(ctx) + ")");
            Files.delete(part);
            give(ctx, 0);
            String bad = diff(first, carried(server));
            check(bad.isEmpty(), "a failed save keeps the previous kit" + bad);

            Path third = kitFile(server, 2);
            byte[] good = Files.readAllBytes(third);
            Files.write(third, new byte[] {1, 2, 3, 4});
            List<ItemStack> before = carried(server);
            give(ctx, 2);
            check(state(ctx, 2).startsWith("Error"), "a damaged kit reports an error (" + state(ctx, 2) + ")");
            check(diff(before, carried(server)).isEmpty(), "a damaged kit leaves your inventory alone");
            Files.write(third, good);
        } catch (IOException e) {
            check(false, "failure test could not touch the kit files: " + e);
        }
    }

    private static void files(ClientGameTestContext ctx, TestServerContext server, List<ItemStack> first) {
        ctx.runOnClient(mc -> PvpBot.exportKit(mc, 0));
        ctx.waitTicks(10);
        Path one = PvpBot.kitFile(0);
        Path three = PvpBot.kitFile(2);
        check(Files.exists(one), "export writes a kit file (" + notice(ctx) + ")");
        try {
            Files.copy(one, three, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            check(false, "could not copy the exported kit: " + e);
            return;
        }
        ctx.runOnClient(mc -> PvpBot.importKit(mc, 2));
        ctx.waitTicks(10);
        wipe(server);
        give(ctx, 2);
        String bad = diff(first, carried(server));
        check(bad.isEmpty(), "an imported kit file restores exactly (" + notice(ctx) + ")" + bad);
    }

    private static void withoutOperator(ClientGameTestContext ctx, TestServerContext server) {
        operator(server, false);
        ctx.waitTicks(5);
        if (server.computeOnServer(s -> s.getPlayerManager().isOperator(player(s).getPlayerConfigEntry()))) {
            say("INFO this world allows commands, so the no-cheats refusal cannot be checked here");
        } else {
            wipe(server);
            give(ctx, 0);
            check(carried(server).stream().allMatch(ItemStack::isEmpty) && notice(ctx).contains("cheats"),
                    "without cheats Give kit refuses and says why (" + notice(ctx) + ")");
            fill(server, 1);
            save(ctx, 1);
            check(state(ctx, 1).startsWith("Saved"), "saving works without cheats (" + state(ctx, 1) + ")");
        }
        operator(server, true);
        ctx.waitTicks(5);
    }

    // ---- Copy my gear ----

    private static List<ItemStack> wornByBot(TestServerContext server) {
        return server.computeOnServer(s -> {
            List<ItemStack> out = new ArrayList<>();
            var b = bot(s);
            if (b != null) {
                for (EquipmentSlot slot : WORN) {
                    out.add(b.getEquippedStack(slot).copy());
                }
                out.add(b.getMainHandStack().copy());
            }
            return out;
        });
    }

    private static void summonCopy(ClientGameTestContext ctx) {
        // the server has to hear about the selected slot before the summon
        ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            WingConfig.botGear = BotCommand.COPY_GEAR;
            WingConfig.botMoves = false;
            WingConfig.botNobodyDies = false;
            WingConfig.botResetOnDeath = false;
            PvpBot.summon(mc);
        });
        ctx.waitTicks(10);
    }

    private static void copyGear(ClientGameTestContext ctx, TestServerContext server) {
        // shield and totem, a weapon in the bag, nothing in the main hand, no leggings or boots
        server.runOnServer(s -> {
            ServerPlayerEntity p = player(s);
            p.getInventory().clear();
            ItemStack helmet = new ItemStack(Items.IRON_HELMET);
            enchant(s, helmet, Enchantments.PROTECTION, 2);
            helmet.setDamage(9);
            helmet.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Old faithful"));
            p.equipStack(EquipmentSlot.HEAD, helmet);
            p.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            p.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            p.getInventory().setStack(9, new ItemStack(Items.TOTEM_OF_UNDYING));
            ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
            enchant(s, sword, Enchantments.SHARPNESS, 4);
            p.getInventory().setStack(14, sword);
        });
        ctx.waitTicks(5);
        List<ItemStack> before = carried(server);
        summonCopy(ctx);
        check(diff(before, carried(server)).isEmpty(), "Copy my gear never changes your inventory");
        List<ItemStack> expect = List.of(before.get(36), before.get(37), before.get(38), before.get(39), before.get(40),
                before.get(14));
        List<ItemStack> worn = wornByBot(server);
        check(worn.size() == 6 && diff(expect, worn).isEmpty(),
                "bot wears your armour and shield and takes your carried sword" + (worn.size() == 6
                        ? diff(expect, worn) : " (no bot)"));

        // a later round keeps what was captured, even though you carry nothing by then
        wipe(server);
        ctx.runOnClient(PvpBot::resetRound);
        ctx.waitTicks(10);
        worn = wornByBot(server);
        check(worn.size() == 6 && diff(expect, worn).isEmpty(), "the next round keeps the copied gear"
                + (worn.size() == 6 ? diff(expect, worn) : " (no bot)"));

        // killing the copy drops nothing you could pick up
        int drops = server.computeOnServer(s -> player(s).getEntityWorld()
                .getEntitiesByClass(ItemEntity.class, new Box(player(s).getBlockPos()).expand(16), e -> true).size());
        server.runOnServer(s -> {
            var b = bot(s);
            if (b != null) {
                b.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                b.damage(player(s).getEntityWorld(), b.getDamageSources().generic(), 1000f);
            }
        });
        ctx.waitTicks(30);
        check(server.computeOnServer(s -> player(s).getEntityWorld()
                .getEntitiesByClass(ItemEntity.class, new Box(player(s).getBlockPos()).expand(16), e -> true).size())
                == drops, "a killed copy drops no items");

        // nothing that fights: the bot's hand stays empty, and bread is not a weapon
        server.runOnServer(s -> {
            player(s).getInventory().clear();
            player(s).getInventory().setStack(0, new ItemStack(Items.BREAD, 3));
        });
        ctx.waitTicks(3);
        summonCopy(ctx);
        worn = wornByBot(server);
        check(worn.size() == 6 && worn.stream().allMatch(ItemStack::isEmpty),
                "with no gear the copy is bare: " + worn);
    }

    // ---- a real dedicated server, reconnected and restarted ----

    static void dedicated(ClientGameTestContext ctx) {
        List<ItemStack> saved;
        List<String> stored;
        try (TestDedicatedServerContext server = ctx.worldBuilder().createServer()) {
            try (TestServerConnection connection = server.connect()) {
                connection.getClientWorld().waitForChunksRender();
                ctx.waitTicks(10);
                operator(server, false);
                ctx.waitTicks(5);
                save(ctx, 0);
                check(notice(ctx).contains("operator"), "a server refuses kits without operator rights, and says so ("
                        + notice(ctx) + ")");
                operator(server, true);
                server.runCommand("gamemode survival @a");
                fill(server, 1);
                ctx.waitTicks(5);
                saved = carried(server);
                stored = server.computeOnServer(KitTest::encoded);
                save(ctx, 0);
                check(state(ctx, 0).equals("Saved (41 stacks)"), "server: kit saves (" + state(ctx, 0) + ")");
                wipe(server);
                give(ctx, 0);
                String bad = diff(saved, carried(server));
                check(bad.isEmpty(), "server: kit restores exactly" + bad);
                wipe(server);
            }
            ctx.waitTicks(20);
            try (TestServerConnection connection = server.connect()) {
                connection.getClientWorld().waitForChunksRender();
                operator(server, true);
                wipe(server);
                ctx.runOnClient(mc -> PvpBot.refreshKits());
                ctx.waitTicks(10);
                check(state(ctx, 0).startsWith("Saved"), "after reconnecting the kit is listed (" + state(ctx, 0) + ")");
                give(ctx, 0);
                String bad = diff(saved, carried(server));
                check(bad.isEmpty(), "after reconnecting the kit restores" + bad);
                wipe(server);
            }
        }
        ctx.waitTicks(20);
        try (TestDedicatedServerContext server = ctx.worldBuilder().createServer()) {
            try (TestServerConnection connection = server.connect()) {
                connection.getClientWorld().waitForChunksRender();
                operator(server, true);
                wipe(server);
                ctx.waitTicks(5);
                give(ctx, 0);
                List<String> now = server.computeOnServer(KitTest::encoded);
                check(now.equals(stored), "after a server restart the kit restores " + now);
                ctx.runOnClient(mc -> WingConfig.myKit = 0);
            }
        }
    }
}
