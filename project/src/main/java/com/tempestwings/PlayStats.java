package com.tempestwings;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;

/**
 * Real usage numbers for the Home page: how long the client has been open this session, today and in total,
 * and how often it was launched. Kept in its own file so "Reset all settings" and profiles never touch it.
 */
public final class PlayStats {
    private PlayStats() {}

    private static final long START = System.currentTimeMillis();
    private static long baseTotal;
    private static long baseToday;
    private static int launches;
    private static long lastSave = START;
    private static String day = LocalDate.now().toString();
    /** Session seconds that belong to earlier days (a session can run past midnight). */
    private static long todayOffset;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("tempestclient-stats.properties");
    }

    public static void load() {
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file())) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            // first launch, or a damaged file: all zeros
        }
        baseTotal = num(p, "totalSeconds");
        launches = (int) num(p, "launches") + 1;
        day = LocalDate.now().toString();
        baseToday = day.equals(p.getProperty("day")) ? num(p, "todaySeconds") : 0L;
        save();
    }

    private static long num(Properties p, String key) {
        try {
            return Math.max(0L, Long.parseLong(p.getProperty(key, "0").trim()));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** Saves about once a minute, off the game thread; call every tick. */
    public static void tick() {
        if (System.currentTimeMillis() - lastSave > 60_000L) {
            Properties p = snapshot();
            Util.getIoWorkerExecutor().execute(() -> write(p));
        }
    }

    /** Saves right now (startup and shutdown). */
    public static void save() {
        write(snapshot());
    }

    private static Properties snapshot() {
        lastSave = System.currentTimeMillis();
        rollDay();
        Properties p = new Properties();
        p.setProperty("totalSeconds", Long.toString(total()));
        p.setProperty("todaySeconds", Long.toString(today()));
        p.setProperty("day", day);
        p.setProperty("launches", Integer.toString(launches));
        return p;
    }

    private static synchronized void write(Properties p) {
        Path target = file();
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            try (Writer out = Files.newBufferedWriter(tmp)) {
                p.store(out, "TEMPEST CLIENT usage stats (time the client has been open)");
            }
            WingConfig.swap(tmp, target);
        } catch (IOException ignored) {
            // stats just won't persist
        }
    }

    public static long session() {
        return (System.currentTimeMillis() - START) / 1000L;
    }

    public static long today() {
        rollDay();
        return baseToday + session() - todayOffset;
    }

    private static void rollDay() {
        String now = LocalDate.now().toString();
        if (!now.equals(day)) {
            day = now;
            baseToday = 0L;
            todayOffset = session();
        }
    }

    public static long total() {
        return baseTotal + session();
    }

    public static int launches() {
        return launches;
    }

    public static String fmt(long seconds) {
        long h = seconds / 3600L;
        long m = seconds / 60L % 60L;
        return h > 0 ? h + "h " + m + "m" : m + "m " + seconds % 60L + "s";
    }
}
