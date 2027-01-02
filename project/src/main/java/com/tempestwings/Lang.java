package com.tempestwings;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Menu language. The English text in the code is the key; a language file is a flat JSON object {"English text":
 * "translation"} in config/tempestclient-lang (name.json, name shown in the selector). Anything a file does not
 * translate stays English, so a partial or broken file can never leave a blank label.
 */
final class Lang {
    private Lang() {}

    private static final long MAX_BYTES = 2L << 20;
    private static final int MAX_ENTRIES = 5000;
    private static final int MAX_LENGTH = 300;
    private static Map<String, String> map = Map.of();
    /** One line for the menu: what happened with the language file last. */
    static String status = "";
    /** Bumped on every language change so cached wrapped text knows to wrap again. */
    static int gen;

    static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("tempestclient-lang");
    }

    /** Looks the text up; the text itself when there is no translation. Cheap enough to call for every draw. */
    static String tr(String english) {
        if (map.isEmpty()) {
            return english;
        }
        String t = map.get(english);
        return t == null ? english : t;
    }

    /** Language names found in the folder (file names without .json), sorted. */
    static List<String> available() {
        List<String> names = new ArrayList<>();
        try {
            Files.createDirectories(folder());
            try (Stream<Path> list = Files.list(folder())) {
                list.filter(Files::isRegularFile).map(p -> p.getFileName().toString())
                        .filter(n -> n.toLowerCase(Locale.ROOT).endsWith(".json") && !n.startsWith("template"))
                        .map(n -> n.substring(0, n.length() - 5)).sorted(String.CASE_INSENSITIVE_ORDER).limit(64)
                        .forEach(names::add);
            }
        } catch (IOException e) {
            status = "Could not read the language folder";
        }
        return names;
    }

    /** Loads a language by name; "" or an unusable file means English. */
    static void select(String name) {
        gen++;
        map = Map.of();
        if (name == null || name.isEmpty()) {
            status = "English";
            return;
        }
        Path file = folder().resolve(name + ".json");
        if (!available().contains(name)) {
            status = name + " is not in the folder; using English";
            return;
        }
        try {
            if (Files.size(file) > MAX_BYTES) {
                status = name + " is too large; using English";
                return;
            }
            JsonObject json;
            try (Reader in = Files.newBufferedReader(file)) {
                JsonElement root = new Gson().fromJson(in, JsonElement.class);
                json = root != null && root.isJsonObject() ? root.getAsJsonObject() : null;
            }
            if (json == null) {
                status = name + " is not a JSON object; using English";
                return;
            }
            Map<String, String> loaded = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : json.entrySet()) {
                JsonElement v = e.getValue();
                if (loaded.size() < MAX_ENTRIES && v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()
                        && v.getAsString().length() <= MAX_LENGTH && !v.getAsString().isBlank()) {
                    loaded.put(e.getKey(), v.getAsString());
                }
            }
            map = loaded;
            status = name + ": " + loaded.size() + " texts";
        } catch (IOException | RuntimeException e) {
            status = name + " could not be read; using English";
        }
    }

    /** Writes template.json with every given text as its own translation, to be copied to name.json and edited. */
    static void exportTemplate(Collection<String> texts) {
        Map<String, String> sorted = new TreeMap<>();
        for (String t : texts) {
            if (t != null && !t.isBlank() && t.length() <= MAX_LENGTH) {
                sorted.put(t, t);
            }
        }
        try {
            Files.createDirectories(folder());
            Path target = folder().resolve("template.json");
            Path tmp = folder().resolve("template.json.tmp");
            try (Writer out = Files.newBufferedWriter(tmp)) {
                new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(sorted, out);
            }
            WingConfig.swap(tmp, target);
            status = "Wrote template.json with " + sorted.size() + " texts";
        } catch (IOException e) {
            status = "Could not write the template";
        }
    }

    static void openFolder() {
        try {
            Files.createDirectories(folder());
            net.minecraft.util.Util.getOperatingSystem().open(folder().toFile());
        } catch (IOException e) {
            status = "Could not open the folder";
        }
    }
}
