package com.tempestwings;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Training history: one record per sitting, kept as a small text file. Free of Minecraft classes.
 * {@code hits} are confirmed by the server; {@code swings} are your attack presses.
 */
public final class TrainStats {
    public static final int KEEP = 500;

    /**
     * @param drill true for an exercise, false for a bot fight
     * @param level the bot tier, or the exercise difficulty
     * @param score the exercise's own number; 0 for a bot fight
     */
    public record Rec(long at, String kind, boolean drill, int level, int seconds, int wins, int losses, int swings,
                      int hits, int taken, float dealt, float received, int fightSeconds, int score) {
        String line() {
            return at + ";" + kind.replace(';', ' ').replace('\n', ' ') + ";" + (drill ? 1 : 0) + ";" + level + ";"
                    + seconds + ";" + wins + ";" + losses + ";" + swings + ";" + hits + ";" + taken + ";" + dealt
                    + ";" + received + ";" + fightSeconds + ";" + score;
        }

        static Rec parse(String line) {
            String[] f = line.split(";");
            if (f.length != 14) {
                return null;
            }
            try {
                return new Rec(Long.parseLong(f[0]), f[1], f[2].equals("1"), Integer.parseInt(f[3]),
                        Integer.parseInt(f[4]), Integer.parseInt(f[5]), Integer.parseInt(f[6]),
                        Integer.parseInt(f[7]), Integer.parseInt(f[8]), Integer.parseInt(f[9]),
                        Float.parseFloat(f[10]), Float.parseFloat(f[11]), Integer.parseInt(f[12]),
                        Integer.parseInt(f[13]));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        public String levelName() {
            return drill ? Drills.LEVELS[BotCommand.clamp(level, List.of(Drills.LEVELS))]
                    : BotCommand.TIERS.get(BotCommand.clamp(level, BotCommand.TIERS));
        }
    }

    /** Sums over some of the records. */
    public record Total(int sessions, int seconds, int wins, int losses, int swings, int hits, int taken, float dealt,
                        float received, int fightSeconds) {
        public int accuracy() {
            return swings == 0 ? 0 : Math.round(100f * Math.min(hits, swings) / swings);
        }

        public int misses() {
            return Math.max(0, swings - hits);
        }

        public int winRate() {
            return wins + losses == 0 ? 0 : Math.round(100f * wins / (wins + losses));
        }

        public int roundSeconds() {
            return wins + losses == 0 ? 0 : fightSeconds / (wins + losses);
        }
    }

    public final List<Rec> records = new ArrayList<>();
    /** Lines this version cannot read, written back as they were. */
    private final List<String> unread = new ArrayList<>();

    /** Adds a sitting, or replaces the newest one when it is the same sitting seen again. */
    public void put(Rec rec) {
        int last = records.size() - 1;
        if (last >= 0 && records.get(last).at() == rec.at()) {
            records.set(last, rec);
        } else {
            records.add(rec);
        }
        while (records.size() > KEEP) {
            records.remove(0);
        }
    }

    public void clear() {
        records.clear();
        unread.clear();
    }

    public Total total(Predicate<Rec> which) {
        int n = 0, sec = 0, w = 0, l = 0, sw = 0, h = 0, t = 0, fight = 0;
        float d = 0f, r = 0f;
        for (Rec x : records) {
            if (which.test(x)) {
                n++;
                sec += x.seconds();
                w += x.wins();
                l += x.losses();
                sw += x.swings();
                h += x.hits();
                t += x.taken();
                d += x.dealt();
                r += x.received();
                fight += x.fightSeconds();
            }
        }
        return new Total(n, sec, w, l, sw, h, t, d, r, fight);
    }

    /** A missing file is an empty history; a damaged line is skipped, the rest is kept. */
    public static TrainStats load(Path file) throws IOException {
        TrainStats stats = new TrainStats();
        if (Files.exists(file)) {
            for (String line : new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\n")) {
                Rec rec = Rec.parse(line.trim());
                if (rec != null) {
                    stats.records.add(rec);
                } else if (!line.isBlank() && stats.unread.size() < KEEP) {
                    stats.unread.add(line.trim());
                }
            }
        }
        return stats;
    }

    /** Written to a side file first, so a crash cannot leave half a history. */
    public void save(Path file) throws IOException {
        StringBuilder out = new StringBuilder();
        for (String line : unread) {
            out.append(line).append('\n');
        }
        for (Rec rec : records) {
            out.append(rec.line()).append('\n');
        }
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, out.toString().getBytes(StandardCharsets.UTF_8));
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
