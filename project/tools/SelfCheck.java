/*
 * Self-check of the Minecraft-free classes (no Gradle needed). From the project root:
 *   javac -d build/selfcheck -sourcepath src/main/java tools/SelfCheck.java
 *   java -cp build/selfcheck SelfCheck
 */
import com.tempestwings.*;
import com.tempestwings.update.*;

public class SelfCheck {
    static void must(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    static final java.util.Map<String, Integer> MAX = java.util.Map.ofEntries(
            java.util.Map.entry("protection", 4), java.util.Map.entry("blast_protection", 4),
            java.util.Map.entry("feather_falling", 4), java.util.Map.entry("respiration", 3),
            java.util.Map.entry("aqua_affinity", 1), java.util.Map.entry("depth_strider", 3),
            java.util.Map.entry("unbreaking", 3), java.util.Map.entry("mending", 1),
            java.util.Map.entry("sharpness", 5), java.util.Map.entry("sweeping_edge", 3),
            java.util.Map.entry("fire_aspect", 2), java.util.Map.entry("knockback", 2),
            java.util.Map.entry("density", 5), java.util.Map.entry("breach", 4), java.util.Map.entry("wind_burst", 3),
            java.util.Map.entry("lunge", 3), java.util.Map.entry("power", 5), java.util.Map.entry("flame", 1),
            java.util.Map.entry("quick_charge", 3), java.util.Map.entry("multishot", 1),
            java.util.Map.entry("efficiency", 5));

    /** Which items an enchantment may go on (a regex on the item id); unlisted ones go on any durable item. */
    static final java.util.Map<String, String> WHERE = java.util.Map.ofEntries(
            java.util.Map.entry("protection", ".*_(helmet|chestplate|leggings|boots)"),
            java.util.Map.entry("blast_protection", ".*_(helmet|chestplate|leggings|boots)"),
            java.util.Map.entry("feather_falling", ".*_boots"), java.util.Map.entry("depth_strider", ".*_boots"),
            java.util.Map.entry("respiration", ".*_helmet"), java.util.Map.entry("aqua_affinity", ".*_helmet"),
            java.util.Map.entry("sharpness", ".*_(sword|axe)"), java.util.Map.entry("sweeping_edge", ".*_sword"),
            java.util.Map.entry("fire_aspect", ".*_sword"), java.util.Map.entry("knockback", ".*_sword"),
            java.util.Map.entry("density", "mace"), java.util.Map.entry("breach", "mace"),
            java.util.Map.entry("wind_burst", "mace"), java.util.Map.entry("lunge", ".*_spear"),
            java.util.Map.entry("power", "bow"), java.util.Map.entry("flame", "bow"),
            java.util.Map.entry("quick_charge", "crossbow"), java.util.Map.entry("multishot", "crossbow"),
            java.util.Map.entry("efficiency", ".*_(pickaxe|axe)"));

    static final java.util.List<java.util.Set<String>> EXCLUSIVE = java.util.List.of(
            java.util.Set.of("protection", "blast_protection"), java.util.Set.of("sharpness", "density", "breach"));

    static int maxStack(String item) {
        if (item.matches(".*_(helmet|chestplate|leggings|boots|sword|axe|pickaxe|spear)|mace|bow|crossbow|shield|elytra"
                + "|totem_of_undying|flint_and_steel|tnt_minecart|potion|splash_potion")) return 1;
        return item.equals("ender_pearl") ? 16 : 64;
    }

    /** Every kit: legal slots, stack sizes, enchantments, and the items a player of that style needs. */
    static void kits() {
        must(BotCommand.MODES.size() == 8 && BotCommand.MY_KITS.size() == 12, "eight kits, three saved, match-mode");
        for (int m = 0; m < BotCommand.MODES.size(); m++) {
            String name = BotCommand.MODES.get(m);
            java.util.Set<String> slots = new java.util.HashSet<>();
            java.util.Map<String, Integer> have = new java.util.HashMap<>();
            for (Kits.Piece p : Kits.kit(m)) {
                must(slots.add(p.slot()), name + " slot used twice: " + p.slot());
                must(p.slot().matches("hotbar\\.[0-8]|inventory\\.([0-9]|1[0-9]|2[0-6])|armor\\.(head|chest|legs|feet)"
                        + "|weapon\\.offhand"), name + " bad slot " + p.slot());
                must(p.count() >= 1 && p.count() <= maxStack(p.item()), name + " bad count " + p.item() + " x" + p.count());
                have.merge(p.item(), p.count(), Integer::sum);
                must(java.util.regex.Pattern.matches("[a-z_]+", p.item()), name + " bad item " + p.item());
                for (var e : p.enchants().entrySet()) {
                    Integer max = MAX.get(e.getKey());
                    must(max != null && e.getValue() >= 1 && e.getValue() <= max, name + " bad enchant " + e);
                    String where = WHERE.get(e.getKey());
                    must(where == null || p.item().matches(where), name + ": " + e.getKey() + " on " + p.item());
                    must(maxStack(p.item()) == 1, name + ": enchanted stack " + p.item());
                }
                for (var group : EXCLUSIVE) {
                    must(p.enchants().keySet().stream().filter(group::contains).count() <= 1,
                            name + ": exclusive enchantments on " + p.item());
                }
                must(!p.enchants().containsKey("mending") || !p.enchants().containsKey("infinity"), "mending+infinity");
                // a durable item the kit relies on is enchanted: weapons, armour, shield, bow, tools
                if (p.item().matches(".*_(helmet|chestplate|leggings|boots|sword|axe|pickaxe|spear)|mace|bow|crossbow"
                        + "|shield|elytra")) {
                    must(!p.enchants().isEmpty(), name + ": unenchanted " + p.item());
                }
            }
            for (String slot : Kits.ARMOUR_SLOTS) must(slots.contains(slot), name + " has no " + slot);
            must(Kits.weapon(m) != null && Kits.weapon(m).slot().equals("hotbar.0"), name + " weapon in slot 1");
            must(Kits.piece(m, Kits.OFFHAND) != null, name + " off hand");
            // what the bot dresses must match what BotCommand says it fights with
            String material = BotCommand.material(0, m);
            must(Kits.weapon(m).itemIn(material).equals(BotCommand.weapon(m, material)),
                    name + " bot weapon " + Kits.weapon(m).itemIn(material) + " vs " + BotCommand.weapon(m, material));
            // no old-kit leftovers: the command list clears first, then fills slots only
            var cmds = Kits.commands(m, "@s");
            must(cmds.get(0).equals("clear @s") && cmds.size() == Kits.kit(m).size() + 1, name + " commands");
            for (String c : cmds.subList(1, cmds.size())) {
                must(c.matches("item replace entity @s [a-z.0-9]+ with minecraft:[a-z_]+(\\[.*\\])? [0-9]+"), "command " + c);
                must(c.chars().filter(ch -> ch == '[').count() == c.chars().filter(ch -> ch == ']').count()
                        && c.chars().filter(ch -> ch == '{').count() == c.chars().filter(ch -> ch == '}').count(),
                        "unbalanced " + c);
            }
            // totems: the five totem styles carry at least two spare
            if (m != BotCommand.SWORD && m != BotCommand.AXE) {
                must(Kits.piece(m, Kits.OFFHAND).item().equals("totem_of_undying") && have.get("totem_of_undying") >= 3,
                        name + " totems");
            }
            must(have.containsKey("golden_apple") || have.containsKey("enchanted_golden_apple"), name + " healing");
        }
        java.util.Map<String, Integer> crystal = new java.util.HashMap<>();
        for (Kits.Piece p : Kits.kit(BotCommand.CRYSTAL)) crystal.merge(p.item(), p.count(), Integer::sum);
        for (String need : new String[] {"respawn_anchor", "glowstone", "obsidian", "end_crystal", "netherite_sword",
                "totem_of_undying", "golden_apple", "ender_pearl"}) {
            must(crystal.containsKey(need), "crystal kit has " + need);
        }
        must(crystal.get("respawn_anchor") >= 128 && crystal.get("glowstone") >= 128 && crystal.get("end_crystal") >= 128
                && crystal.get("totem_of_undying") == 8, "crystal kit quantities " + crystal);
        must(Kits.piece(BotCommand.ELYTRA_MACE, "armor.chest").item().equals("elytra"), "elytra in the chest slot");
        must(Kits.kit(BotCommand.NETHPOT).stream().filter(p -> p.item().equals("splash_potion")).count() == 21,
                "21 healing potions");
        // the mace kits carry both a Density and a Breach mace: they cannot share one
        must(Kits.kit(BotCommand.MACE).stream().filter(p -> p.item().equals("mace")).count() == 2, "two maces");
        must(Kits.stackText(Kits.weapon(BotCommand.MACE)).equals("minecraft:mace[minecraft:enchantments={"
                + "\"minecraft:density\":5,\"minecraft:wind_burst\":1,\"minecraft:unbreaking\":3,"
                + "\"minecraft:mending\":1}]"), "mace component text");
        must(BotCommand.behaviour(BotCommand.ELYTRA_MACE) == BotCommand.MACE
                && BotCommand.behaviour(BotCommand.CART) == BotCommand.SWORD
                && BotCommand.behaviour(BotCommand.NETHPOT) == BotCommand.SWORD
                && BotCommand.behaviour(BotCommand.CRYSTAL) == BotCommand.CRYSTAL, "behaviour mapping");
    }

    /** The seven totem designs: the user's table, the files inside the resources, and the item definition. */
    static void totems() throws Exception {
        String[][] table = {{"Ciel 1", "483044", "1001"}, {"Haimiya", "483045", "1002"}, {"Alya", "483046", "1003"}, // names were swapped before
                {"Kurumi 1", "483047", "1004"}, {"Female Rimuru", "483048", "1005"},
                {"Kurumi 2", "483049", "1006"}, {"Ciel 2", "483050", "1007"}};
        must(Totems.ALL.size() == 7, "seven totems");
        java.nio.file.Path assets = java.nio.file.Path.of("src/main/resources/assets");
        String definition = java.nio.file.Files.readString(assets.resolve("minecraft/items/totem_of_undying.json"));
        java.util.Set<Integer> data = new java.util.HashSet<>();
        for (int i = 0; i < table.length; i++) {
            Totems.Totem t = Totems.ALL.get(i);
            must(t.name().equals(table[i][0]) && t.assetId() == Integer.parseInt(table[i][1])
                    && t.modelData() == Integer.parseInt(table[i][2]), "mapping of " + table[i][0]);
            must(data.add(t.modelData()), "model data is unique: " + t.modelData());
            java.nio.file.Path png = assets.resolve("tempestwings/" + t.texturePath());
            java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(png.toFile());
            must(image != null && image.getWidth() == 256 && image.getHeight() == 256, t.name() + " png is 256x256");
            String model = java.nio.file.Files.readString(assets.resolve("tempestwings/models/item/totem/"
                    + t.assetId() + ".json"));
            must(model.contains("\"" + t.modelId() + "\"") && model.contains("minecraft:item/generated"),
                    t.name() + " model points at its texture");
            must(definition.contains("\"threshold\": " + t.modelData() + ".0")
                    && definition.contains("\"" + t.modelId() + "\""), t.name() + " item definition entry");
        }
        must(definition.contains("\"minecraft:item/totem_of_undying\""), "vanilla totem stays the fallback");
        must(Totems.at(-1) == null, "no design chosen means the vanilla totem");
        must(Totems.at(4).name().equals("Female Rimuru"), "selection by index");
        must(Totems.at(99) == null && Totems.at(7) == null, "an out of range index is vanilla");
    }

    /** Elytra flight, hit timing, smooth strafing and the sword follow-up. */
    private static void smarterBot() {
        // elytra: takes off, climbs on rockets, dives, folds the wings above you and smashes on the way down
        BotBrain flyer = new BotBrain(new java.util.Random(3), BotCommand.tier(9));
        BotBrain.Options mace = plain(BotCommand.MACE, 9);
        boolean took = false;
        boolean rocket = false;
        boolean climbed = false;
        boolean dived = false;
        boolean folded = false;
        boolean smashed = false;
        double height = 0;
        double distance = 14;
        for (int i = 0; i < 160 && !smashed; i++) {
            BotBrain.Senses s = senses(distance);
            s.canGlide = true;
            s.height = height;
            s.rise = Math.max(0, height - 1);
            s.onGround = height <= 0;
            s.falling = folded && height > 0;
            BotBrain.Action a = flyer.tick(s, mace);
            took |= a.leap && a.glide;
            rocket |= a.rocket;
            climbed |= a.glide && a.pitch < 0;
            dived |= a.glide && a.pitch > 0;
            if (took && !a.glide) {
                folded = true;
            }
            smashed |= a.swing == BotBrain.Swing.SMASH;
            if (a.glide) {
                height = Math.max(0, height + (a.pitch < 0 ? 0.6 : -0.3));
                distance = Math.max(1, distance - 0.4);
            } else if (folded) {
                height = Math.max(0, height - 0.5);
            }
        }
        must(took && rocket && climbed && dived && folded && smashed, "elytra flight " + took + rocket + climbed
                + dived + folded + smashed);

        // you cannot be hurt again yet: a good bot holds the swing, a weak one wastes it
        for (int tier : new int[] {0, 9}) {
            BotBrain b = new BotBrain(new java.util.Random(3), BotCommand.tier(tier));
            int swings = 0;
            for (int i = 0; i < 10; i++) {
                BotBrain.Senses s = senses(2.0);
                s.targetImmune = true;
                swings += b.tick(s, plain(BotCommand.SWORD, tier)).swing == BotBrain.Swing.MELEE ? 1 : 0;
            }
            must(tier == 9 ? swings == 0 : swings > 0, "swing into immunity, tier " + tier + ": " + swings);
        }

        // the side step never flips at once
        BotBrain walker = new BotBrain(new java.util.Random(8), BotCommand.tier(9));
        float last = 0;
        float low = 0;
        float high = 0;
        for (int i = 0; i < 600; i++) {
            BotBrain.Senses s = senses(2.6);
            s.justHurt = i % 37 == 0;
            float now = walker.tick(s, opts(BotCommand.SWORD, 9, true, false)).strafe;
            must(Math.abs(now - last) <= 0.36f, "strafe jumped from " + last + " to " + now);
            low = Math.min(low, now);
            high = Math.max(high, now);
            last = now;
        }
        must(low < -0.5f && high > 0.5f, "strafes both ways");

        // axe kit with a sword: opens the shield with the axe, then follows up with the sword
        BotBrain axe = new BotBrain(new java.util.Random(3), BotCommand.tier(9));
        boolean opened = false;
        boolean followed = false;
        for (int i = 0; i < 120 && !followed; i++) {
            BotBrain.Senses s = senses(2.0);
            s.hasSword = true;
            s.targetBlocking = !opened;
            BotBrain.Action a = axe.tick(s, plain(BotCommand.AXE, 9));
            if (a.hit && !opened) {
                opened = true;
            } else if (a.hit) {
                followed = a.sword;
            }
        }
        must(opened && followed, "sword follow-up");
    }

    /** A recording that fails says why, leaves no empty file, and a new one never overwrites an old one. */
    private static void brokenRecording() throws java.io.IOException {
        java.io.File dir = java.nio.file.Files.createTempDirectory("rec").toFile();
        java.io.File first = VideoEncoder.fresh(dir, "clip");
        VideoEncoder enc = new VideoEncoder(first, 4, 4, 30, 0, (px, w, h) -> {
            throw new java.io.IOException("no space");
        });
        enc.offer(new int[16], 1);
        must("no space".equals(enc.finish()) && !first.exists(), "a failed recording reports it and leaves nothing");
        java.nio.file.Files.writeString(first.toPath(), "x");
        must(VideoEncoder.fresh(dir, "clip").getName().equals("clip_2.avi"), "an old recording is kept");
        first.delete();
        dir.delete();
    }

    /** Exercise scoring and the history file. */
    private static void training() throws java.io.IOException {
        for (int d = 0; d < Drills.NAMES.length; d++) {
            BotCommand.Settings bot = Drills.bot(d, 2, 100);
            must((bot == null) == (d == Drills.REACTION), "exercise bot " + d);
            must(bot == null || (bot.clamped().equals(bot) && bot.has(BotCommand.NOBODY_DIES)), "exercise preset " + d);
        }
        Drills.Run aim = new Drills.Run(Drills.AIM, 0, new java.util.Random(1));
        aim.sample(true, 0, 0);
        aim.sample(false, 0, 0);
        must(aim.score() == 50, "aim share");
        Drills.Run combo = new Drills.Run(Drills.COMBO, 0, new java.util.Random(1));
        combo.score(1, 0, 0, 0);
        combo.score(1, 0, 0, 0);
        combo.score(0, 0, 2, 0);
        combo.score(1, 0, 0, 0);
        must(combo.bestStreak == 2 && combo.streak == 1 && combo.enemyCombos == 1 && combo.escapes == 1, "combo");
        Drills.Run block = new Drills.Run(Drills.SHIELD, 0, new java.util.Random(1));
        block.score(0, 0, 1, 3);
        must(block.score() == 75, "blocked share");
        Drills.Run quick = new Drills.Run(Drills.REACTION, 0, new java.util.Random(1));
        quick.cueTick(1000);
        quick.cuePress(1500);
        must(quick.falseStarts == 1 && quick.reactions == 0, "early press does not count as a reaction");
        long now = 1500;
        while (quick.cue == Drills.Run.CUE_NONE) {
            quick.cueTick(now += 10);
        }
        quick.cuePress(now + 250);
        must(quick.reactions == 1 && quick.score() == 250, "reaction time " + quick.score());
        while (quick.cue == Drills.Run.CUE_NONE) {
            quick.cueTick(now += 10);
        }
        quick.cueTick(now + 2000);
        must(quick.misses == 1, "an ignored cue is a miss");

        java.nio.file.Path file = java.nio.file.Files.createTempFile("train", ".csv");
        TrainStats stats = new TrainStats();
        stats.put(new TrainStats.Rec(1, "Sword", false, 3, 60, 1, 0, 10, 4, 2, 20f, 8f, 30, 0));
        stats.put(new TrainStats.Rec(1, "Sword", false, 3, 90, 1, 1, 20, 8, 4, 40f, 16f, 50, 0));
        stats.put(new TrainStats.Rec(2, "Aim Tracking", true, 2, 30, 0, 0, 5, 1, 0, 0f, 0f, 0, 80));
        stats.save(file);
        java.nio.file.Files.writeString(file, "broken;line\n", java.nio.file.StandardOpenOption.APPEND);
        TrainStats back = TrainStats.load(file);
        must(back.records.equals(stats.records), "history round trip, the same sitting replaced, bad line skipped");
        back.save(file);
        must(java.nio.file.Files.readString(file).startsWith("broken;line\n"), "an unreadable line is not thrown away");
        TrainStats.Total fights = back.total(r -> !r.drill());
        must(fights.accuracy() == 40 && fights.misses() == 12 && fights.winRate() == 50 && fights.roundSeconds() == 25,
                "totals");
        must(back.records.get(0).levelName().equals(BotCommand.TIERS.get(3))
                && back.records.get(1).levelName().equals("Hard"), "level names");
        for (int i = 3; i < 3 + TrainStats.KEEP; i++) {
            back.put(new TrainStats.Rec(i, "Sword", false, 0, 1, 0, 0, 1, 0, 0, 0f, 0f, 0, 0));
        }
        must(back.records.size() == TrainStats.KEEP, "history is capped");
        java.nio.file.Files.delete(file);
    }

    /** Interface arithmetic: colours survive a round trip, bright backgrounds are tamed, menus still fit. */
    static void interfaceMath() {
        float[] hsv = new float[3];
        for (int rgb : new int[] {0x000000, 0xFFFFFF, 0x808080, 0xE3263A, 0x15151C, 0x00FF00, 0x0000FF, 0xFF00FF, 0x123456}) {
            UiMath.hsv(rgb, hsv);
            must(UiMath.rgb(hsv[0], hsv[1], hsv[2]) == rgb, "colour round trip " + Integer.toHexString(rgb));
        }
        must(UiMath.luma(UiMath.darkEnough(0xFFFFFF)) <= 71 && UiMath.darkEnough(0x15151C) == 0x15151C,
                "a white background is darkened, a dark one kept");
        must(UiMath.scale(150, 960, 540) == 1.5f && UiMath.scale(150, 400, 260) == 1.0833334f
                && UiMath.scale(125, 320, 240) == 1f && UiMath.scale(75, 320, 240) == 0.75f, "menu scale stops where it fits");
        must(Looks.PRESETS.length == 6 && Looks.PRESETS[0].tint() && Looks.PRESETS[0].bg() == 0x0B0B0F
                && Looks.PRESETS[0].panel() == 0x15151C, "six presets, Tempest Classic keeps the brief's colours");
    }

    /** Every material draws an opaque, different picture; effects change it; the outline colour rule holds. */
    static void cosmetics() {
        int w = 48;
        int h = 27;
        int[] a = new int[w * h];
        int[] b = new int[w * h];
        int[] scratch = new int[w * h];
        Materials.Params plain = Materials.Params.plain(0x8B7CFF);
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int m = 0; m < Materials.NAMES.length; m++) {
            Materials.render(a, scratch, w, h, m, 3f, 3f, plain);
            for (int px : a) {
                must(px >>> 24 == 255, "material " + Materials.NAMES[m] + " is opaque");
            }
            must(seen.add(java.util.Arrays.hashCode(a)), "material " + Materials.NAMES[m] + " looks like no other");
        }
        for (int effect = 0; effect < 5; effect++) {
            float[] on = new float[5];
            on[effect] = 1f;
            Materials.render(a, scratch, w, h, 1, 3f, 3f, plain);
            Materials.render(b, scratch, w, h, 1, 3f, 3f, new Materials.Params(0x8B7CFF, 0.7f, 1f, 0.4f, 0.1f, 0.4f,
                    0.4f, on[0], on[1], on[2], on[3], on[4]));
            must(!java.util.Arrays.equals(a, b), "material effect " + effect + " does something");
        }
        must(!Materials.moves(0, plain) && !Materials.moves(6, plain) && Materials.moves(1, plain), "what needs redraws");
        must(UiMath.outline(0xFF0000, 0x0000FF, true, 100, 0f, false, 0f) == 0xFFFF0000
                && UiMath.outline(0xFF0000, 0x0000FF, true, 100, 1f, false, 0f) == 0xFF0000FF
                && UiMath.outline(0xFF0000, 0x0000FF, false, 50, 1f, false, 0f) == 0x80FF0000, "outline gradient");
    }

    /** Saved layouts round-trip and survive damage; alignment, snapping and undo do what the editor says. */
    static void hudModel() {
        int n = 3;
        HudModel.Look[] looks = {new HudModel.Look(), new HudModel.Look(), new HudModel.Look()};
        HudModel.Layout a = new HudModel.Layout(new boolean[] {true, false, true}, new int[] {6, -1, 40},
                new int[] {6, -1, 50}, new int[] {100, 150, 200}, new boolean[] {false, true, false},
                new int[] {0, -1, 2}, looks);
        looks[2].follow = false;
        looks[2].bg = 0x123456;
        String saved = a.encode();
        HudModel.Look[] fresh = {new HudModel.Look(), new HudModel.Look(), new HudModel.Look()};
        HudModel.Layout b = new HudModel.Layout(new boolean[n], new int[n], new int[n], new int[n], new boolean[n],
                new int[n], fresh);
        must(b.decode(saved) == n && b.encode().equals(saved), "layout round trip");
        must(b.decode("garbage;;9,1,1,1,100,0,0,;0,x") == 0 && b.encode().equals(saved), "damage changes nothing");
        must(HudModel.anchored(300, 20, 400, 800) == 700 && HudModel.anchored(10, 20, 400, 800) == 10,
                "widgets keep their nearer edge");
        int[][] boxes = {{10, 10, 20, 10}, {50, 40, 30, 10}, {200, 90, 10, 10}};
        HudModel.distribute(boxes, true);
        must(boxes[1][0] - (boxes[0][0] + 20) == boxes[2][0] - (boxes[1][0] + 30), "equal gaps");
        HudModel.align(boxes, 2, HudModel.bounds(boxes));
        must(boxes[0][1] == 10 && boxes[1][1] == 10 && boxes[2][1] == 10, "align top");
        int[] edge = HudModel.snap(398, 20, new int[0][], 0, 420, 0, 4);
        must(edge[0] == 400 && edge[1] >= 0, "snaps to the screen edge");
        int[] grid = HudModel.snap(101, 20, new int[0][], 0, 420, 8, 2);
        must(grid[0] == 104, "snaps to the grid " + grid[0]);
        HudModel.History history = new HudModel.History();
        history.push("one");
        must(history.undo("two").equals("one") && history.redo("one").equals("two") && !history.canRedo()
                && history.undo("two").equals("one"), "undo and redo");
    }

    /** A saved theme comes back as it was; damaged and out-of-range lines are refused or clamped. */
    static void themes() {
        for (Looks l : Looks.PRESETS) {
            must(l.equals(Looks.decode(l.name(), l.encode())), "theme round trip " + l.name());
        }
        must(Looks.decode("x", "") == null && Looks.decode("x", "1 2 3") == null
                && Looks.decode("x", "a b c d e f g h i j k") == null, "damaged theme refused");
        Looks wild = Looks.decode("x", "99 99 99 1 -1 -1 99 99 999 99 -5");
        must(wild.theme() == 3 && wild.accent() == 8 && wild.opacity() == 1f && wild.blur() == 10
                && wild.accentRgb() == -1, "wild theme clamped " + wild);
    }

    public static void main(String[] args) throws Exception {
        themes();
        hudModel();
        cosmetics();
        interfaceMath();
        // sky tint: off returns the input, night stays dark, alpha kept; picture layout keeps its bounds
        must(FxMath.tint(0xFF336699, 120, 100, 0f) == 0xFF336699, "tint off");
        int day = FxMath.tint(0x80FFFFFF, 120, 100, 1f);
        must((day >>> 24) == 0x80 && (day >> 8 & 255) == 255 && (day >> 16 & 255) == 0, "tint day is green, alpha kept");
        must((FxMath.tint(0xFF0A0A14, 120, 100, 1f) >> 8 & 255) < 30, "tint night stays dark");
        for (int fit = 0; fit < 3; fit++) {
            int[] r = FxMath.layout(fit, 800, 450, 1000, 1000);
            must(r[0] >= 0 && r[1] >= 0 && r[0] + r[2] <= 800 && r[1] + r[3] <= 450, "layout on screen " + fit);
            must(r[4] >= 0 && r[5] >= 0 && r[4] + r[6] <= 1000 && r[5] + r[7] <= 1000, "layout in picture " + fit);
        }
        must(FxMath.layout(0, 800, 450, 1000, 1000)[7] == 563, "fill crops a square to 16:9");

        // camera presets
        must(CameraPath.PRESETS.length == CameraPath.PRESET_NAMES.length, "preset names");
        for (String p : CameraPath.PRESETS) must(CameraPath.valid(p), "preset " + p);

        // practice bot data: the tier ladder is weakest first and every tier is legal
        must(BotCommand.TIERS.size() == 10, "ten tiers");
        must(BotCommand.TIERS.get(0).equals("LT5") && BotCommand.TIERS.get(9).equals("HT1"), "tier ladder ends");
        for (int t = 0; t < BotCommand.TIERS.size(); t++) {
            BotCommand.Tier tier = BotCommand.tier(t);
            must(tier.speed() > 0 && tier.accuracy() < 1f, "tier " + t);
            must(tier.reach() >= 27 && tier.reach() <= 30, "reach " + t);
            must(tier.reaction() >= 1 && tier.reaction() <= 12, "reaction " + t);
            must(tier.leapTicks() > 0 && tier.crystalDelay() > 0 && tier.crystalCycle() > 0, "timers " + t);
            if (t > 0) {
                BotCommand.Tier below = BotCommand.tier(t - 1);
                must(tier.accuracy() > below.accuracy(), "accuracy rises at " + t);
                must(tier.reaction() <= below.reaction(), "reaction falls at " + t);
                must(tier.speed() >= below.speed(), "speed rises at " + t);
                must(tier.turn() >= below.turn(), "turn rises at " + t);
                must(tier.leapTicks() <= below.leapTicks(), "leap falls at " + t);
            }
        }
        must(BotCommand.tier(99) == BotCommand.tier(9) && BotCommand.tier(-3) == BotCommand.tier(0), "tier clamped");

        for (int m = 0; m < BotCommand.MODES.size(); m++) {
            String hand = BotCommand.weapon(m, BotCommand.material(0, m));
            must(!hand.contains("mace") || hand.equals("mace"), "mace has no material variants: " + hand);
            must(BotCommand.weaponTicks(m) > 0 && hand.matches("[a-z_]+"), "weapon " + m);
            must(BotCommand.meleeDamage(m, "netherite") >= BotCommand.meleeDamage(m, "iron"), "damage " + m);
        }
        kits();
        totems();
        must(BotCommand.weapon(BotCommand.MACE, "netherite").equals("mace"), "the mace bot holds a mace");
        must(BotCommand.weapon(BotCommand.SPEAR, "diamond").equals("diamond_spear"), "the spear bot holds a spear");
        must(BotCommand.MY_KITS.size() == BotCommand.MODES.size() + 1 + BotCommand.SAVED_KITS, "player kits");
        must(BotCommand.savedSlot(BotCommand.SAVED_GEAR + 2) == 2 && BotCommand.savedSlot(BotCommand.COPY_GEAR) == -1
                && BotCommand.GEARS.size() == BotCommand.SAVED_GEAR + BotCommand.SAVED_KITS, "saved gear slots");
        for (int mode = 0; mode < BotCommand.MODES.size(); mode++) {
            java.util.Set<String> items = new java.util.HashSet<>();
            boolean heal = false;
            for (Kits.Piece p : Kits.kit(mode)) {
                items.add(p.item());
                heal |= p.item().equals("splash_potion") && p.components().contains("healing");
            }
            int found = BotCommand.detect(items, Kits.weapon(mode).item(), heal);
            must(found == mode, "a saved copy of kit " + mode + " is recognised, got " + found);
        }
        must(BotCommand.GEARS.size() == 9, "gear options");
        must(BotCommand.material(1, 0).equals("iron") && BotCommand.material(3, 0).equals("netherite"), "gear material");
        must(BotCommand.material(0, 0).equals("diamond") && BotCommand.material(0, 4).equals("netherite")
                && BotCommand.material(0, BotCommand.NETHPOT).equals("netherite"), "kit material");
        must(BotCommand.material(5, 0).equals("diamond"), "copy gear material");
        {
            double v = 0;
            double first = BotCommand.ease(v, 1);
            for (int t = 0; t < 40; t++) v = BotCommand.ease(v * 0.546, 1); // the game keeps x0.546 of each tick's move
            must(first > 0.3 && first < 0.4 && Math.abs(v - 1) < 0.001, "ease: starts at 35% and settles on the wanted speed, got " + first + ", " + v);
            v = 1;
            v = BotCommand.ease(v * 0.546, -1);
            must(v > 0 && v < 0.5, "ease: a full reversal does not flip in one tick, got " + v);
        }
        must(BotCommand.enchantDamage(java.util.Map.of("sharpness", 5), false, 0) == 3f
                && BotCommand.enchantDamage(java.util.Map.of("density", 5), true, 4) == 10f
                && BotCommand.enchantDamage(java.util.Map.of("density", 5), false, 4) == 0f
                && BotCommand.enchantDamage(java.util.Map.of(), true, 4) == 0f, "enchant damage");
        must(Kits.smashMace(BotCommand.SPEAR).enchants().containsKey("density") && Kits.smashMace(BotCommand.SWORD) == null
                && Kits.smashMace(BotCommand.MACE).enchants().containsKey("density"), "smash mace");
        must(BotCommand.smashDamage(1) == 6f && BotCommand.smashDamage(3) == 18f
                && BotCommand.smashDamage(8) == 28f && BotCommand.smashDamage(10) == 30f, "smash");

        // the brain: every tier and mode produces actions, and the settings really change behaviour
        for (int t = 0; t < BotCommand.TIERS.size(); t++) {
            for (int m = 0; m < BotCommand.MODES.size(); m++) {
                int[] r = run(m, t, 2.6, 200, opts(m, t, true, true), 7);
                must(r[0] + r[4] + r[5] > 0, "tier " + t + " mode " + m + " never acts");
            }
        }
        // plain aim and timing only: no crits, W-taps, jump resets or strafing to hide the accuracy difference
        int weak = run(BotCommand.SWORD, 0, 2.6, 600, plain(BotCommand.SWORD, 0), 11)[0];
        int strong = run(BotCommand.SWORD, 9, 2.6, 600, plain(BotCommand.SWORD, 9), 11)[0];
        must(weak > 0 && strong > weak, "HT1 lands more hits than LT5 (" + weak + " vs " + strong + ")");
        int weakSwings = run(BotCommand.SWORD, 0, 2.6, 600, plain(BotCommand.SWORD, 0), 11)[2];
        int strongSwings = run(BotCommand.SWORD, 9, 2.6, 600, plain(BotCommand.SWORD, 9), 11)[2];
        must(strongSwings > weakSwings, "HT1 swings more often (" + weakSwings + " vs " + strongSwings + ")");
        // crits need a fall; with them on a high tier waits for the drop before it swings
        must(run(BotCommand.SWORD, 9, 2.6, 300, opts(BotCommand.SWORD, 9, true, true), 11)[2] > 0, "crits still swing");

        must(axeSwings(9, true) > 0, "a top tier breaks a shield with the axe");
        must(axeSwings(9, false) == 0 && axeSwings(0, true) > 0, "no axe: no shield break; a low tier still tries");
        must(Kits.axe(BotCommand.SWORD) != null && Kits.axe(BotCommand.NETHPOT) == null, "kit axe");

        must(pearlAndGuard(0)[0] >= 1 && pearlAndGuard(9)[0] > pearlAndGuard(0)[0], "every tier pearls, better ones more");
        must(shots(0, 12) > 0 && shots(9, 12) > 0 && shots(9, 2) == 0, "a bow kit shoots from range, not up close");
        must(pearlAndGuard(9)[1] > 0, "a top tier shields between its own swings");

        int[] noAttack = run(BotCommand.SWORD, 5, 2.6, 300, opts(BotCommand.SWORD, 5, false, true), 3);
        must(noAttack[2] == 0 && noAttack[0] == 0, "attack off means no swings");
        must(noAttack[1] > 0, "attack off still moves up to you");

        BotBrain.Options shieldOff = new BotBrain.Options(BotCommand.AXE, BotCommand.tier(5), 3.0, 6, true, false,
                true, true, true, true, true);
        must(run(BotCommand.AXE, 5, 2.6, 400, shieldOff, 5)[3] == 0, "shield off means never blocks");

        must(run(BotCommand.MACE, 4, 4.5, 200, opts(BotCommand.MACE, 4, true, true), 9)[4] > 0, "mace leaps");
        must(run(BotCommand.SPEAR, 4, 10.0, 120, opts(BotCommand.SPEAR, 4, true, true), 9)[5] > 0, "spear charges");
        int[] crystal = run(BotCommand.CRYSTAL, 4, 3.0, 240, opts(BotCommand.CRYSTAL, 4, true, true), 9);
        must(crystal[6] > 0 && crystal[7] > 0, "crystal mode places and detonates");

        // reach and reaction sliders override the tier
        BotBrain.Options far = new BotBrain.Options(BotCommand.SWORD, BotCommand.tier(0), 6.0, 10, true, true, true,
                false, false, false, false);
        BotBrain.Options near = new BotBrain.Options(BotCommand.SWORD, BotCommand.tier(0), 1.5, 10, true, true, true,
                false, false, false, false);
        must(run(BotCommand.SWORD, 0, 4.0, 300, far, 4)[0] > 0, "reach override reaches further");
        must(run(BotCommand.SWORD, 0, 4.0, 300, near, 4)[0] == 0, "reach override does not reach");

        // you out of reach above the bot: no hits, however close you are on the map
        BotBrain.Senses above = senses(1.0);
        above.rise = 5;
        BotBrain high = new BotBrain(new java.util.Random(4), BotCommand.tier(9));
        for (int i = 0; i < 100; i++) {
            must(!high.tick(above, plain(BotCommand.SWORD, 9)).hit, "hit through vertical distance");
        }
        // rushed, the spear bot swaps to the mace and keeps hitting
        BotBrain rushed = new BotBrain(new java.util.Random(4), BotCommand.tier(9));
        int maceHits = 0;
        for (int i = 0; i < 200; i++) {
            BotBrain.Senses s = senses(1.0);
            s.onGround = false; // no leap: ground combat only
            BotBrain.Action a = rushed.tick(s, plain(BotCommand.SPEAR, 9));
            if (a.hit && a.mace) maceHits++;
        }
        must(maceHits > 0, "rushed spear bot never hits");
        // NethPot pots when low, Minecart lays carts, and jump reset works on a bot already knocked into the air
        BotBrain kits = new BotBrain(new java.util.Random(4), BotCommand.tier(9));
        int potted = 0, laid = 0, blown = 0, resets = 0;
        for (int i = 0; i < 400; i++) {
            BotBrain.Senses s = senses(3.0);
            s.health = i < 200 ? 0.3 : 1;
            s.hasPots = true;
            s.hasCarts = true;
            s.onGround = i % 2 == 0;
            s.justHurt = i % 20 == 0;
            BotBrain.Action a = kits.tick(s, opts(BotCommand.SWORD, 9, true, false));
            if (a.pot) potted++;
            if (a.placeCrystal) laid++;
            if (a.detonate) blown++;
            if (a.jumpReset) resets++;
        }
        must(potted > 1 && laid > 1 && blown > 1 && resets > 1,
                "kit behaviour " + potted + "/" + laid + "/" + blown + "/" + resets);

        smarterBot();
        training();
        brokenRecording();

        // a reset round starts clean
        BotBrain brain = new BotBrain(new java.util.Random(2), BotCommand.tier(6));
        for (int i = 0; i < 120; i++) brain.tick(senses(3.0), opts(BotCommand.CRYSTAL, 6, true, true));
        brain.reset();
        must(!brain.leaping(), "reset clears the leap");

        // personalities and adaptive difficulty
        must(BotCommand.personalityTier(0, 6, 2) == 6 && BotCommand.personalityTier(1, 6, 2) == 1, "personality");
        must(BotCommand.personalityTier(BotCommand.ADAPTIVE, 6, 2) == 2, "adaptive keeps its own tier");
        must(BotCommand.adapt(3, true, 0.9f) == 5 && BotCommand.adapt(3, true, 0.2f) == 4, "adapt up");
        must(BotCommand.adapt(3, false, 0.9f) == 1 && BotCommand.adapt(0, false, 0.9f) == 0, "adapt down");
        // network settings: round trip, and hostile values are clamped
        BotCommand.Settings sent = new BotCommand.Settings(4, 2, 1, 20, true, -1, 5, 100, 513);
        must(BotCommand.Settings.of(sent.toArray()).equals(sent) && sent.clamped().equals(sent), "settings");
        BotCommand.Settings bad = BotCommand.Settings.of(new int[] {99, -4, 50, 100000, 1, 9999, 0, 1, -1}).clamped();
        must(bad.equals(new BotCommand.Settings(9, 0, 8, 100, true, 60, 1, 70, 1023)), "settings clamped " + bad);

        // swing feel: the ends stay put, it only reshapes the middle
        must(FxMath.swingCurve(0f, 2f) == 0f && FxMath.swingCurve(1f, 2f) == 1f && FxMath.swingCurve(1.3f, 0.5f) == 1f, "swing ends");
        must(FxMath.swingCurve(0.5f, 2f) < 0.5f && FxMath.swingCurve(0.5f, 0.5f) > 0.5f && FxMath.swingCurve(0.5f, 1f) == 0.5f, "swing shape");

        // custom wing pictures: header checks come before any decoding, names are plain, thumbnails keep their shape
        byte[] png = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(
                "src/main/resources/assets/tempestwings/textures/wings/fairy.png"));
        int[] dim = FxMath.pngSize(png);
        must(dim != null && dim[0] == 512 && dim[1] == 256, "png size read");
        must(FxMath.wingProblem(png.length, png) == null, "bundled wing passes");
        must(FxMath.wingProblem(5L << 20, png) != null, "big file refused");
        must(FxMath.wingProblem(10, new byte[] {1, 2, 3}) != null && FxMath.pngSize(new byte[40]) == null, "junk refused");
        byte[] bomb = png.clone();
        bomb[16] = 0x7F; // width over two billion: must be refused from the header alone
        must(FxMath.wingProblem(png.length, bomb) != null, "huge picture refused");
        byte[] tiny = png.clone();
        tiny[19] = 8;
        tiny[18] = 0;
        tiny[17] = 0;
        tiny[16] = 0;
        must(FxMath.wingProblem(png.length, tiny) != null, "tiny picture refused");
        must(FxMath.wingName("my wing_1.PNG") && !FxMath.wingName("../x.png") && !FxMath.wingName("a/b.png")
                && !FxMath.wingName(".hidden.png") && !FxMath.wingName("a.jpg") && !FxMath.wingName("a,b.png"), "wing names");
        int[] red = new int[4 * 2];
        java.util.Arrays.fill(red, 0xFFFF0000);
        int[] th = FxMath.thumb(red, 4, 2, 8, 8);
        must(th[0] == 0 && th[2 * 8 + 0] == 0xFFFF0000 && th[5 * 8 + 7] == 0xFFFF0000 && th[6 * 8] == 0, "thumb centred, shape kept");
        int[] edge = {0xFFFF0000, 0x00000000};
        must(FxMath.thumb(edge, 2, 1, 1, 1)[0] == 0x7FFF0000 || FxMath.thumb(edge, 2, 1, 1, 1)[0] == 0x80FF0000, "thumb alpha weighted");

        // recorder: pacing keeps real time, and the AVI writer makes a well-formed file
        must(VideoEncoder.due(0, 30, 0) == 1 && VideoEncoder.due(1_000_000_000L, 30, 1) == 30, "frames due");
        must(VideoEncoder.due(10, 30, 5) == 0, "never negative");
        must(VideoEncoder.time(65.9f).equals("1:05"), "time");
        {
            java.io.File avi = java.io.File.createTempFile("tempest", ".avi");
            // a stand-in for the JPEG step: 5 bytes (odd, so the pad byte is covered) naming the picture size
            VideoEncoder enc = new VideoEncoder(avi, 64, 48, 20, 24, (px, w, h) -> new byte[] {(byte) w, (byte) h, 1, 2, 3});
            must(enc.width() == 32 && enc.height() == 24, "scaled down to the height asked for");
            int[] picture = new int[64 * 48];
            for (int i = 0; i < 3; i++) {
                while (!enc.offer(picture, i + 1)) {
                    Thread.sleep(5);
                }
            }
            must(enc.finish() == null, "avi written");
            java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(java.nio.file.Files.readAllBytes(avi.toPath()))
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN);
            must(b.getInt(4) == b.limit() - 8, "riff size");
            must(b.getInt(48) == 6 && b.getInt(140) == 6, "six frames: 1 + 2 + 3 copies");
            must(b.getInt(64) == 32 && b.getInt(68) == 24, "avih size");
            must(b.getInt(216) == b.limit() - 220 - (8 + 16 * 6), "movi size runs to the index");
            int idx = 220 + b.getInt(216);
            must(b.getInt(idx) == 0x31786469 && b.getInt(idx + 4) == 96, "index header");
            must(b.getInt(idx + 8 + 8) == 4 && b.getInt(idx + 8 + 12) == 5, "first entry: offset 4, size 5");
            must(b.getInt(idx + 8 + 16 + 8) == 4 + 14, "second entry after the padded first chunk");
            must(b.getInt(224) == 0x63643030 && b.getInt(228) == 5, "first chunk is 00dc, 5 bytes");
            avi.delete();
        }

        // motion blur: nothing when still or on a teleport, same length at any frame rate, capped
        float[] slow = BlurMath.vector(1f, 0f, 1f / 60f, 0.5f, 70f, 16f / 9f);
        float[] fast = BlurMath.vector(0.25f, 0f, 1f / 240f, 0.5f, 70f, 16f / 9f);
        must(slow[0] > 0f && slow[1] == 0f && Math.abs(slow[0] - fast[0]) < 1e-5f, "blur follows turn speed");
        must(BlurMath.vector(0f, 0f, 0.016f, 1f, 70f, 1.7f) == null, "blur still");
        must(BlurMath.vector(170f, 0f, 0.016f, 1f, 70f, 1.7f) == null, "blur teleport");
        must(BlurMath.vector(1f, 0f, 0.016f, 0f, 70f, 1.7f) == null, "blur off");
        must(BlurMath.vector(Float.NaN, 0f, 0.016f, 1f, 70f, 1.7f) == null, "blur nan");
        must(Math.abs(BlurMath.vector(359f, 0f, 0.016f, 1f, 70f, 1.7f)[0] + slow[0] * 2f / 0.96f) < 1e-3f, "yaw wraps");
        must(BlurMath.vector(0f, 5f, 0.016f, 1f, 70f, 1.7f)[1] < 0f, "pitch sign");
        must(Math.hypot(slow[0], 0) < BlurMath.MAX_BLUR
                && BlurMath.vector(80f, 0f, 0.016f, 1f, 70f, 1.7f)[0] <= BlurMath.MAX_BLUR + 1e-6f, "blur cap");
        // sun: centred when you look straight at it, gone at night and when behind you
        float[] noon = BlurMath.sun(6000L, 0f, -90f, 70f, 1.7f);
        must(Math.abs(noon[0] - 0.5f) < 1e-3f && Math.abs(noon[1] - 0.5f) < 1e-3f, "noon sun");
        must(BlurMath.sun(18000L, 0f, -90f, 70f, 1.7f) == null, "no sun at night");
        must(BlurMath.sun(3000L, -90f, -45f, 70f, 1.7f)[2] > 0.9f, "morning sun in the east");
        must(BlurMath.sun(3000L, 90f, -45f, 70f, 1.7f) == null, "morning sun behind you");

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
        checkCursor();
        try {
            checkUpdateCycle();
        } catch (Exception e) {
            throw new AssertionError("update cycle: " + e, e);
        }
        System.out.println("SELF-CHECK OK");
    }

    /** Swings with the shield-breaking axe in 200 ticks against a raised shield. */
    static int axeSwings(int tier, boolean hasAxe) {
        BotBrain brain = new BotBrain(new java.util.Random(7), BotCommand.tier(tier));
        int swings = 0;
        for (int i = 0; i < 200; i++) {
            BotBrain.Senses s = senses(2.0);
            s.targetBlocking = true;
            s.targetCharged = false;
            s.hasAxe = hasAxe;
            BotBrain.Action a = brain.tick(s, plain(BotCommand.SWORD, tier));
            if (a.axe && a.swing != BotBrain.Swing.NONE) swings++;
        }
        return swings;
    }

    /** Pearls thrown from far off, and ticks spent behind the shield while you are not attacking. */
    static int[] pearlAndGuard(int tier) {
        BotBrain brain = new BotBrain(new java.util.Random(7), BotCommand.tier(tier));
        int[] out = new int[2];
        for (int i = 0; i < 600; i++) {
            BotBrain.Senses s = senses(i < 300 ? 14 : 2.5);
            s.targetCharged = false;
            s.hasPearls = true;
            BotBrain.Action a = brain.tick(s, plain(BotCommand.SWORD, tier));
            if (a.pearl) out[0]++;
            if (a.block) out[1]++;
        }
        return out;
    }

    static int shots(int tier, double distance) {
        BotBrain brain = new BotBrain(new java.util.Random(7), BotCommand.tier(tier));
        int shots = 0;
        for (int i = 0; i < 300; i++) {
            BotBrain.Senses s = senses(distance);
            s.targetCharged = false;
            s.health = 1;
            s.hasBow = true;
            if (brain.tick(s, plain(BotCommand.AXE, tier)).shoot) shots++;
        }
        return shots;
    }

    static BotBrain.Senses senses(double distance) {
        BotBrain.Senses s = new BotBrain.Senses();
        s.distance = distance;
        s.canSee = true;
        s.onGround = true;
        s.aimed = true;
        s.health = 0.6;
        s.targetCharged = true;
        s.hasShield = true;
        return s;
    }

    /** The tier's aim and timing with every optional technique switched off. */
    static BotBrain.Options plain(int mode, int tier) {
        return new BotBrain.Options(mode, BotCommand.tier(tier), BotCommand.tier(tier).reach() / 10.0,
                BotCommand.tier(tier).reaction(), true, true, false, false, false, false, false);
    }

    static BotBrain.Options opts(int mode, int tier, boolean attack, boolean shield) {
        return new BotBrain.Options(mode, BotCommand.tier(tier), BotCommand.tier(tier).reach() / 10.0, 6, attack,
                shield, true, true, true, true, true);
    }

    /**
     * Plays one brain for a while against a target that never dies.
     * Returns {hits, forward moves, swings, block ticks, leaps, charge ticks, crystal placements, detonations}.
     */
    static int[] run(int mode, int tierIndex, double distance, int ticks, BotBrain.Options o, long seed) {
        BotBrain brain = new BotBrain(new java.util.Random(seed), BotCommand.tier(tierIndex));
        int[] out = new int[8];
        for (int i = 0; i < ticks; i++) {
            BotBrain.Senses s = senses(distance);
            BotBrain.Action a = brain.tick(s, o);
            if (a.hit) out[0]++;
            if (a.forward != 0f || a.strafe != 0f) out[1]++;
            if (a.swing != BotBrain.Swing.NONE) out[2]++;
            if (a.block) out[3]++;
            if (a.leap) out[4]++;
            if (a.charging) out[5]++;
            if (a.placeCrystal) out[6]++;
            if (a.detonate) out[7]++;
        }
        return out;
    }

    static void checkCursor() {
        CursorRules rules = new CursorRules();
        Object inventory = new Object();
        Object chest = new Object();
        must(!rules.hasSeenScreen(), "cursor: no screen before first transition");
        must(!rules.onScreen(null, false), "cursor: null screen does not centre");
        must(rules.onScreen(inventory, true), "cursor: opening inventory centres");
        must(!rules.onScreen(inventory, true), "cursor: same inventory does not centre again");
        must(!rules.onScreen(null, false), "cursor: closing screen does not centre");
        must(rules.onScreen(inventory, true), "cursor: reopening inventory centres again");
        must(!rules.onScreen(chest, false), "cursor: non-interactive transition does not centre");
        must(!rules.onScreen(chest, false), "cursor: still on same screen");
        must(!rules.onScreen(chest, true), "cursor: becoming interactive on same screen does not centre");
        must(rules.onScreen(new Object(), true), "cursor: different interactive screen centres");
        must(!CursorRules.isInteractive("LevelLoadingScreen"), "cursor: loading excluded");
        must(!CursorRules.isInteractive("DownloadingTerrainScreen"), "cursor: terrain excluded");
        must(!CursorRules.isInteractive("ConnectScreen"), "cursor: connect excluded");
        must(!CursorRules.isInteractive("SplashOverlay"), "cursor: splash excluded");
        must(!CursorRules.isInteractive("OverlayScreen"), "cursor: overlay excluded");
        must(!CursorRules.isInteractive("ReconfiguringScreen"), "cursor: reconfiguring excluded");
        must(!CursorRules.isInteractive("DisconnectedScreen"), "cursor: disconnect excluded");
        must(CursorRules.isInteractive("InventoryScreen"), "cursor: inventory interactive");
        must(CursorRules.isInteractive("ChestScreen"), "cursor: chest interactive");
        must(CursorRules.isInteractive(null), "cursor: null class interactive");
        // Centre maps the logical GUI viewport to window pixels at any GUI scale.
        must(near(CursorRules.centerCoordinate(427, 427, 2400), 1200.0), "cursor: scale 1 centre");
        must(near(CursorRules.centerCoordinate(320, 427, 1920), 320 * 1920.0 / 427 / 2.0), "cursor: other panel centre");
        must(near(CursorRules.centerCoordinate(640, 640, 2400), 1200.0), "cursor: scale 2 centre");
        must(near(CursorRules.centerCoordinate(1920, 1920, 1920), 960.0), "cursor: scale 3 centre");
        must(near(CursorRules.centerCoordinate(213, 427, 1600), 213 * 1600.0 / 427 / 2.0), "cursor: odd viewport centre");
        must(near(CursorRules.centerCoordinate(0, 0, 800), 400.0), "cursor: fallback window centre");
        must(near(CursorRules.centerCoordinate(427, 427, 0), 0.0), "cursor: zero window");
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    /** Pure end-to-end update cycle with a local HTTP server (no GitHub, no Minecraft). */
    static void checkUpdateCycle() throws Exception {
        final byte[] jarBytes = buildFakeJar("1.8.0-beta");
        final String sha = UpdateManifest.sha256(jarBytes);
        final byte[] manifestBytes;
        final com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(
                new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        final int port = server.getAddress().getPort();
        final String base = "http://127.0.0.1:" + port;
        UpdateManifest manifest = new UpdateManifest();
        manifest.clientVersion = "1.8.0-beta";
        manifest.channel = "beta";
        manifest.minecraftCompatibility = "1.21.11";
        manifest.loaderRequirement = ">=0.18.1";
        manifest.javaRequirement = ">=21";
        manifest.downloadUrl = base + "/jar";
        manifest.fileName = "tempest-client-1.8.0-beta.jar";
        manifest.fileSize = jarBytes.length;
        manifest.sha256 = sha;
        manifest.releaseNotesUrl = base + "/notes";
        manifest.publishedAt = "2026-01-01T00:00:00Z";
        manifestBytes = manifest.toJson().getBytes("UTF-8");
        final String releasesJson = "[{\"tag_name\":\"1.8.0-beta\",\"name\":\"Tempest Client 1.8.0-beta\","
                + "\"prerelease\":true,\"draft\":false,\"html_url\":\"" + base + "/notes\","
                + "\"assets\":[{\"name\":\"update-manifest.json\",\"browser_download_url\":\"" + base + "/update-manifest.json\"}]}]";
        server.createContext("/repos/Azar381/tempest-client/releases", ex -> {
            byte[] body = releasesJson.getBytes("UTF-8");
            String etag = "\"rel-1\"";
            if (etag.equals(ex.getRequestHeaders().getFirst("If-None-Match"))) {
                ex.getResponseHeaders().add("ETag", etag);
                ex.sendResponseHeaders(304, -1);
                ex.close();
                return;
            }
            ex.getResponseHeaders().add("ETag", etag);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.createContext("/update-manifest.json", ex -> {
            String etag = "\"man-1\"";
            if (etag.equals(ex.getRequestHeaders().getFirst("If-None-Match"))) {
                ex.getResponseHeaders().add("ETag", etag);
                ex.sendResponseHeaders(304, -1);
                ex.close();
                return;
            }
            ex.getResponseHeaders().add("ETag", etag);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, manifestBytes.length);
            ex.getResponseBody().write(manifestBytes);
            ex.close();
        });
        server.createContext("/jar", ex -> {
            ex.sendResponseHeaders(200, jarBytes.length);
            ex.getResponseBody().write(jarBytes);
            ex.close();
        });
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("tempest-update-test");
        try {
            server.start();
            UpdateHttp http = new UpdateHttp(true);
            UpdateChecker checker = new UpdateChecker(http, base, "Azar381/tempest-client", true);

            must(UpdateManifest.parse(manifest.toJson()).clientVersion.equals("1.8.0-beta"), "update: manifest round trip");
            must(manifest.validate(true) == null, "update: local manifest valid " + manifest.validate(true));
            must(manifest.validate(false) != null, "update: HTTP rejected without local test flag");
            UpdateManifest badChannel = UpdateManifest.parse(manifest.toJson());
            badChannel.channel = "nightly";
            must(badChannel.validate(true) != null, "update: unknown channel rejected");
            UpdateManifest badName = UpdateManifest.parse(manifest.toJson());
            badName.fileName = "../evil.jar";
            must(badName.validate(true) != null, "update: path in file name rejected");
            UpdateManifest badSemver = UpdateManifest.parse(manifest.toJson());
            badSemver.clientVersion = "not-a-version";
            must(badSemver.validate(true) != null, "update: bad version rejected");
            must(SemVer.parse("1.8.0-beta").compareTo(SemVer.parse("1.7.0")) > 0, "update: beta newer than 1.7.0");
            must(SemVer.parse("1.8.0").compareTo(SemVer.parse("1.8.0-beta")) > 0, "update: stable newer than beta");
            must(SemVer.parse("1.10.0").compareTo(SemVer.parse("1.9.0")) > 0, "update: semver numeric order");

            java.io.File gameDir = root.resolve("game").toFile();
            must(gameDir.mkdirs(), "update: make game dir");
            UpdatePreferences prefs = UpdatePreferences.load(new java.io.File(gameDir, "prefs.json"));
            prefs.channel = UpdateChannel.BETA;
            UpdateChecker.Result first = checker.check(prefs, "1.7.0", "1.21.11", "0.18.1", 21, 1000L);
            must(first.status == UpdateChecker.Status.UPDATE_AVAILABLE, "update: found update " + first.status + " " + first.message);
            must("1.8.0-beta".equals(first.latestVersion), "update: latest version");
            must(!first.fromCache, "update: first check is fresh");
            UpdateChecker.Result second = checker.check(prefs, "1.7.0", "1.21.11", "0.18.1", 21, 2000L);
            must(second.status == UpdateChecker.Status.UPDATE_AVAILABLE && second.fromCache,
                    "update: second check uses ETag cache " + second.status + " cache=" + second.fromCache);
            UpdateChecker.Result upToDate = checker.check(prefs, "1.9.0", "1.21.11", "0.18.1", 21, 3000L);
            must(upToDate.status == UpdateChecker.Status.UP_TO_DATE, "update: no downgrade " + upToDate.status);
            UpdateChecker.Result wrongMc = checker.check(prefs, "1.7.0", "1.20.1", "0.18.1", 21, 4000L);
            must(wrongMc.status == UpdateChecker.Status.INCOMPATIBLE, "update: wrong Minecraft flagged");
            UpdateChecker.Result wrongLoader = checker.check(prefs, "1.7.0", "1.21.11", "0.17.0", 21, 4500L);
            must(wrongLoader.status == UpdateChecker.Status.INCOMPATIBLE, "update: old loader flagged");
            UpdateChecker.Result wrongJava = checker.check(prefs, "1.7.0", "1.21.11", "0.18.1", 17, 4800L);
            must(wrongJava.status == UpdateChecker.Status.INCOMPATIBLE, "update: old Java flagged");

            UpdatePreferences stablePrefs = UpdatePreferences.load(new java.io.File(gameDir, "stable-prefs.json"));
            stablePrefs.channel = UpdateChannel.STABLE;
            UpdateChecker.Result stable = checker.check(stablePrefs, "1.7.0", "1.21.11", "0.18.1", 21, 5000L);
            must(stable.status != UpdateChecker.Status.UPDATE_AVAILABLE, "update: stable channel skips beta release");

            // Download and stage.
            UpdateDownloader.Staged staged = UpdateDownloader.download(gameDir, manifest, http, null, null);
            must(staged != null, "update: download staged");
            must(staged.clientVersion.equals("1.8.0-beta"), "update: staged version");
            must(staged.jarFile(gameDir).isFile(), "update: staged file exists");
            must(sha.equals(UpdateManifest.sha256(staged.jarFile(gameDir))), "update: staged SHA-256");
            must(staged.verify(gameDir, manifest) == null, "update: staged verify " + staged.verify(gameDir, manifest));
            must(UpdateDownloader.Staged.read(gameDir) != null, "update: staged record is saved");

            // Tampered manifest is rejected before the file is staged.
            UpdateManifest tampered = UpdateManifest.parse(manifest.toJson());
            tampered.sha256 = "0000000000000000000000000000000000000000000000000000000000000000";
            boolean rejected = false;
            try {
                UpdateDownloader.download(gameDir, tampered, http, null, null);
            } catch (java.io.IOException expected) {
                rejected = true;
            }
            must(rejected, "update: wrong SHA-256 rejected");

            // Manifest with wrong JAR version fails Fabric metadata validation.
            String wrongJar = UpdateManifest.validateJar(new java.io.File(gameDir, "missing.jar"), "1.8.0-beta");
            must(wrongJar != null, "update: missing jar rejected");
            java.io.File fakeJar = new java.io.File(gameDir, "wrong.jar");
            java.nio.file.Files.write(fakeJar.toPath(), buildFakeJar("9.9.9"));
            must(UpdateManifest.validateJar(fakeJar, "1.8.0-beta") != null, "update: JAR version mismatch rejected");
            java.io.File notZip = new java.io.File(gameDir, "notzip.jar");
            java.nio.file.Files.write(notZip.toPath(), "hello".getBytes("UTF-8"));
            must(UpdateManifest.validateJar(notZip, "1.8.0-beta") != null, "update: non-ZIP rejected");

            // Manual export fallback for launchers that are not Tempest Launcher.
            UpdateInstaller.Result exported = UpdateInstaller.exportForManualInstall(gameDir, staged);
            must(exported.ok && exported.path != null && exported.path.isFile(), "update: manual export " + exported.message);

            // Install on game close (while no game is running).
            UpdateInstaller.Result installed = UpdateInstaller.install(gameDir, staged);
            must(installed.ok, "update: install " + installed.message);
            java.io.File active = new java.io.File(gameDir, "mods/tempest-client-1.8.0-beta.jar");
            must(active.isFile(), "update: installed JAR in mods");
            must(sha.equals(UpdateManifest.sha256(active)), "update: installed JAR hash");
            must(UpdateInstaller.activeClientJars(new java.io.File(gameDir, "mods")).contains(active), "update: active JAR detected");
            UpdateInstaller.Result firstRollback = UpdateInstaller.rollback(gameDir);
            must(!firstRollback.ok && firstRollback.message.contains("backup"), "update: rollback first install reports no backup");
            must(!active.exists(), "update: rollback removed the new JAR");

            // Rollback restores a previously active JAR.
            java.io.File oldJar = new java.io.File(gameDir, "mods/tempest-client-1.7.0.jar");
            java.nio.file.Files.write(oldJar.toPath(), buildFakeJar("1.7.0"));
            UpdateDownloader.Staged again = UpdateDownloader.download(gameDir, manifest, http, null, null);
            must(again != null && UpdateInstaller.install(gameDir, again).ok, "update: second install");
            must(active.isFile() && !oldJar.exists(), "update: old JAR moved to backup");
            UpdateInstaller.Result rolled = UpdateInstaller.rollback(gameDir);
            must(rolled.ok, "update: restore old JAR " + rolled.message);
            must(oldJar.isFile() && !active.exists(), "update: old JAR restored and new removed");
        } finally {
            server.stop(0);
        }
    }

    static byte[] buildFakeJar(String version) throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(bytes);
        zip.putNextEntry(new java.util.zip.ZipEntry("fabric.mod.json"));
        String json = "{\"schemaVersion\":1,\"id\":\"tempestwings\",\"version\":\"" + version + "\","
                + "\"entrypoints\":{\"client\":[\"com.tempestwings.TempestWingsClient\"]},"
                + "\"depends\":{\"minecraft\":\"1.21.11\",\"fabricloader\":\">=0.18.1\",\"java\":\">=21\"}}";
        zip.write(json.getBytes("UTF-8"));
        zip.closeEntry();
        zip.close();
        return bytes.toByteArray();
    }

    static WingAnimator.Input in(boolean wearing, boolean gliding, boolean autoTakeoff) {
        return new WingAnimator.Input(wearing, gliding, false, false, 0f, !gliding, false, 0f, 1f, 0f, autoTakeoff);
    }
}
