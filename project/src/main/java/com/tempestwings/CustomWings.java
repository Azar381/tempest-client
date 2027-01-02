package com.tempestwings;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/**
 * Your own wing pictures: PNG files in config/tempestclient-wings, worn through the one {@link WingStyle#CUSTOM} slot.
 * <p>
 * Format: a PNG of 32 to 2048 px per side and at most 4 MB. It is one wing laid flat: the left edge is where the wing
 * meets the body, the right edge the tip, the top the leading edge, the bottom the trailing edge. Transparency is
 * kept. The other side is mirrored by the mod.
 * <p>
 * The file is read, checked from its header (before any decoding), decoded and thumbnailed off the game thread; only
 * the two small texture uploads happen on it. Until a picture is ready the slot shows the bundled placeholder.
 * Only names that pass {@link FxMath#wingName} from the folder listing are ever turned into paths.
 */
public final class CustomWings {
    private CustomWings() {}

    static final Identifier WING = Identifier.of(TempestWingsClient.MOD_ID, "textures/wings/custom.png");
    static final Identifier ICON = Identifier.of(TempestWingsClient.MOD_ID, "textures/wings/custom_icon.png");
    private static final int ICON_W = 128;
    private static final int ICON_H = 80;
    private static final int MAX_FILES = 64;

    private static List<String> files;
    private static List<String> labels = List.of();
    private static String loaded = "";
    private static String failed = "";
    private static boolean loading;
    /** One line for the menu: what happened with the picture last. */
    public static String status = "";

    public static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("tempestclient-wings");
    }

    /** Favourites first, then by name; cached until {@link #rescan()} or a favourite changes. */
    public static List<String> files() {
        if (files == null) {
            rescan();
        }
        return files;
    }

    /** The same names for the menu, favourites marked with a star. */
    static List<String> labels() {
        files();
        return labels.isEmpty() ? List.of("none yet") : labels;
    }

    public static void rescan() {
        List<String> found = new ArrayList<>();
        try {
            Files.createDirectories(folder());
            try (Stream<Path> list = Files.list(folder())) {
                list.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).filter(FxMath::wingName)
                        .sorted(String.CASE_INSENSITIVE_ORDER).limit(MAX_FILES).forEach(found::add);
            }
        } catch (IOException e) {
            status = "Could not read the folder";
        }
        found.sort((a, b) -> Boolean.compare(!favourite(a), !favourite(b)));
        files = found;
        labels = found.stream().map(n -> favourite(n) ? "* " + n : n).toList();
        failed = "";
    }

    static boolean favourite(String name) {
        return ("," + WingConfig.customFavs + ",").contains("," + name + ",");
    }

    static void toggleFavourite(String name) {
        List<String> names = new ArrayList<>(Arrays.asList(WingConfig.customFavs.split(",")));
        names.remove("");
        if (!names.remove(name)) {
            names.add(name);
        }
        WingConfig.customFavs = String.join(",", names);
        WingConfig.save();
        rescan();
    }

    static int selectedIndex() {
        return Math.max(0, files().indexOf(WingConfig.customWing));
    }

    /** Picks a file and wears it. */
    public static void select(int index) {
        List<String> all = files();
        if (all.isEmpty()) {
            return;
        }
        WingConfig.customWing = all.get(Math.max(0, Math.min(all.size() - 1, index)));
        failed = "";
        MinecraftClient mc = MinecraftClient.getInstance();
        TempestWingsClient.switchStyle(mc, WingStyle.CUSTOM);
        WingConfig.save();
    }

    static void openFolder() {
        try {
            Files.createDirectories(folder());
            Util.getOperatingSystem().open(folder().toFile());
        } catch (IOException e) {
            status = "Could not open the folder";
        }
    }

    /** Called while the custom slot is drawn (wings, menu card): starts the load the first time it is needed. */
    static void ensure() {
        String want = WingConfig.customWing;
        if (want.isEmpty() || want.equals(loaded) || loading || want.equals(failed)) {
            return;
        }
        if (!files().contains(want)) {
            failed = want;
            status = want + " is not in the folder";
            return;
        }
        loading = true;
        status = "Loading " + want;
        Path file = folder().resolve(want);
        Util.getIoWorkerExecutor().execute(() -> {
            NativeImage image = null;
            String problem = null;
            int[] thumb = null;
            try {
                long size = Files.size(file);
                byte[] bytes = size > FxMath.WING_MAX_BYTES ? new byte[0] : Files.readAllBytes(file);
                problem = FxMath.wingProblem(size, bytes);
                if (problem == null) {
                    image = NativeImage.read(new ByteArrayInputStream(bytes));
                    int[] argb = new int[image.getWidth() * image.getHeight()];
                    for (int y = 0; y < image.getHeight(); y++) {
                        for (int x = 0; x < image.getWidth(); x++) {
                            argb[y * image.getWidth() + x] = image.getColorArgb(x, y);
                        }
                    }
                    thumb = FxMath.thumb(argb, image.getWidth(), image.getHeight(), ICON_W, ICON_H);
                }
            } catch (IOException | RuntimeException e) {
                problem = "could not be read as a picture";
            }
            NativeImage decoded = problem == null ? image : null;
            if (decoded == null && image != null) {
                image.close();
            }
            int[] small = thumb;
            String why = problem;
            MinecraftClient.getInstance().execute(() -> finish(want, decoded, small, why));
        });
    }

    private static void finish(String want, NativeImage image, int[] thumb, String problem) {
        loading = false;
        if (image == null || !want.equals(WingConfig.customWing)) {
            if (image != null) {
                image.close(); // another file was chosen while this one loaded; ensure() starts that one
            }
            if (image == null) {
                failed = want;
                status = want + " " + problem;
            }
            return;
        }
        NativeImage icon = new NativeImage(ICON_W, ICON_H, true);
        try {
            for (int y = 0; y < ICON_H; y++) {
                for (int x = 0; x < ICON_W; x++) {
                    icon.setColorArgb(x, y, thumb[y * ICON_W + x]);
                }
            }
            int w = image.getWidth();
            int h = image.getHeight();
            NativeImageBackedTexture wing = new NativeImageBackedTexture(() -> "tempest custom wing", image);
            image = null; // the texture owns it now
            NativeImageBackedTexture small = new NativeImageBackedTexture(() -> "tempest custom wing icon", icon);
            icon = null;
            wing.upload();
            small.upload();
            var textures = MinecraftClient.getInstance().getTextureManager();
            textures.registerTexture(WING, wing);
            textures.registerTexture(ICON, small);
            loaded = want;
            status = want + " (" + w + "x" + h + ")";
        } finally {
            if (image != null) {
                image.close();
            }
            if (icon != null) {
                icon.close();
            }
        }
    }
}
