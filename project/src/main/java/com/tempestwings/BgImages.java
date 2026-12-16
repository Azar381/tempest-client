package com.tempestwings;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/**
 * Your own menu background: pictures (png, jpg) from config/tempestclient-backgrounds. The file is read off the
 * game thread, checked (size, dimensions, decodable) and uploaded as one texture that exists only while the menu is
 * open; {@link #release()} frees it. Only plain file names from the folder listing are ever used as paths.
 */
final class BgImages {
    private BgImages() {}

    static final String[] FITS = {"Fill (crop)", "Fit", "Stretch"};
    private static final Identifier ID = Identifier.of(TempestWingsClient.MOD_ID, "custom_background");
    private static final long MAX_BYTES = 24L << 20;
    private static final int MAX_SIDE = 4096;
    private static final int MAX_FILES = 64;

    private static List<String> files;
    private static String loaded = "";
    private static String failed = "";
    private static boolean loading;
    private static int imgW;
    private static int imgH;
    /** One line for the menu: what happened with the picture last. */
    static String status = "";

    static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("tempestclient-backgrounds");
    }

    /** The picture names in the folder, cached; {@link #rescan()} reads the folder again. */
    static List<String> files() {
        if (files == null) {
            rescan();
        }
        return files;
    }

    static void rescan() {
        List<String> found = new ArrayList<>();
        try {
            Files.createDirectories(folder());
            try (Stream<Path> list = Files.list(folder())) {
                list.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).filter(BgImages::picture)
                        .sorted(String.CASE_INSENSITIVE_ORDER).limit(MAX_FILES).forEach(found::add);
            }
        } catch (IOException e) {
            status = "Could not read the folder";
        }
        files = found;
        failed = "";
    }

    static boolean picture(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg");
    }

    static void openFolder() {
        try {
            Files.createDirectories(folder());
            Util.getOperatingSystem().open(folder().toFile());
        } catch (IOException e) {
            status = "Could not open the folder";
        }
    }

    /** True when the picture is uploaded and can be drawn; starts the load the first time it is asked for. */
    static boolean ready() {
        String want = WingConfig.bgImage;
        if (want.isEmpty()) {
            release();
            return false;
        }
        if (want.equals(loaded)) {
            return true;
        }
        if (!loading && !want.equals(failed)) {
            load(want);
        }
        return false;
    }

    private static void load(String want) {
        if (!files().contains(want)) {
            failed = want;
            status = want + " is not in the folder";
            return;
        }
        loading = true;
        status = "Loading " + want;
        Path file = folder().resolve(want);
        Util.getIoWorkerExecutor().execute(() -> {
            byte[] bytes = null;
            String error = null;
            try {
                if (Files.size(file) > MAX_BYTES) {
                    error = "larger than 24 MB";
                } else {
                    bytes = Files.readAllBytes(file);
                }
            } catch (IOException e) {
                error = "could not be read";
            }
            byte[] data = bytes;
            String problem = error;
            MinecraftClient.getInstance().execute(() -> finish(want, data, problem));
        });
    }

    private static void finish(String want, byte[] bytes, String problem) {
        loading = false;
        if (!want.equals(WingConfig.bgImage)) {
            return; // another picture was chosen while this one loaded; ready() starts that one
        }
        if (problem == null) {
            NativeImage image = null;
            try {
                image = NativeImage.read(new ByteArrayInputStream(bytes));
                if (image.getWidth() > MAX_SIDE || image.getHeight() > MAX_SIDE) {
                    problem = "is larger than " + MAX_SIDE + " px";
                } else {
                    release();
                    imgW = image.getWidth();
                    imgH = image.getHeight();
                    NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> "tempest menu background", image);
                    image = null; // the texture owns it now
                    texture.upload();
                    MinecraftClient.getInstance().getTextureManager().registerTexture(ID, texture);
                    loaded = want;
                    status = want + " (" + imgW + "x" + imgH + ")";
                    return;
                }
            } catch (IOException | RuntimeException e) {
                problem = "is not a picture this game can read";
            } finally {
                if (image != null) {
                    image.close();
                }
            }
        }
        failed = want;
        status = want + " " + problem;
    }

    /** Frees the texture (the menu calls this when it closes). */
    static void release() {
        if (!loaded.isEmpty()) {
            MinecraftClient.getInstance().getTextureManager().destroyTexture(ID);
            loaded = "";
        }
    }

    static Identifier id() {
        return ID;
    }

    static int width() {
        return imgW;
    }

    static int height() {
        return imgH;
    }
}
