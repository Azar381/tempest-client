package com.tempestwings;

import java.util.Random;

/**
 * The six training exercises: what each asks of you, the bot it uses and how it is scored. Free of Minecraft classes
 * so the scoring can be checked offline; {@link Coach} feeds it from the game.
 */
public final class Drills {
    private Drills() {}

    public static final int AIM = 0;
    public static final int MOVEMENT = 1;
    public static final int COMBO = 2;
    public static final int SHIELD = 3;
    public static final int CRIT = 4;
    public static final int REACTION = 5;

    public static final String[] NAMES = {"Aim Tracking", "Movement Training", "Combo Training", "Shield Training",
            "Critical-Hit Training", "Reaction Training"};
    public static final String[] LEVELS = {"Easy", "Medium", "Hard"};
    public static final String[] HELP = {
            "Keep your crosshair on the bot while it strafes. It does not hit back.",
            "Never stand still while the bot attacks. Change side often and get hit as little as you can.",
            "Chain hits without being hit back. When the bot starts a combo on you, break it before the 4th hit.",
            "Hold a shield. Block the bot's swings; lower it only to strike back. On Hard it uses an axe.",
            "Jump and hit on the way down, without sprinting. Every hit is checked by the server.",
            "Press attack when the box turns green. Do not press on a red WAIT."};

    /** The practice bot an exercise fights, or null for one that needs none. */
    public static BotCommand.Settings bot(int drill, int level, int speed) {
        int[] tier = {1, 4, 8};
        int base = BotCommand.MOVES | BotCommand.NOBODY_DIES | BotCommand.AUTO_RESET;
        int l = Math.max(0, Math.min(2, level));
        int mode = BotCommand.SWORD;
        int flags;
        int t = tier[l];
        switch (drill) {
            case AIM -> flags = base | BotCommand.STRAFE;
            case MOVEMENT -> flags = base | BotCommand.ATTACK | BotCommand.STRAFE;
            case COMBO -> flags = base | BotCommand.ATTACK | BotCommand.STRAFE | BotCommand.WTAP
                    | (l == 2 ? BotCommand.JUMP_RESET : 0);
            case SHIELD -> {
                flags = base | BotCommand.ATTACK | BotCommand.CRITS;
                mode = l == 2 ? BotCommand.AXE : BotCommand.SWORD;
            }
            case CRIT -> flags = base | (l > 0 ? BotCommand.STRAFE : 0) | (l == 2 ? BotCommand.ATTACK : 0);
            default -> {
                return null;
            }
        }
        return new BotCommand.Settings(t, mode, 0, 40, false, -1, -1, speed, flags);
    }

    /** One sitting of one exercise. */
    public static final class Run {
        public static final int CUE_NONE = 0;
        public static final int CUE_GO = 1;
        public static final int CUE_FAKE = 2;

        public final int drill;
        public final int level;
        private final Random random;

        public int ticks;
        public int swings;
        public int hits;
        public int crits;
        public int taken;
        public int blocked;
        private int onTarget;
        private int moving;
        private int turns;
        private int side;
        public int streak;
        public int bestStreak;
        private int against;
        public int enemyCombos;
        public int escapes;

        public int cue = CUE_NONE;
        private long cueAt = -1;
        private long nextAt;
        public int reactions;
        public int misses;
        public int falseStarts;
        private long totalMs;
        public long bestMs = Long.MAX_VALUE;
        public long lastMs;

        public Run(int drill, int level, Random random) {
            this.drill = drill;
            this.level = Math.max(0, Math.min(2, level));
            this.random = random;
        }

        /**
         * One game tick with the bot in the world.
         *
         * @param aimed    your crosshair is on the bot
         * @param forward  your speed forwards, blocks per tick
         * @param sideways your speed to the right, blocks per tick
         */
        public void sample(boolean aimed, double forward, double sideways) {
            ticks++;
            if (aimed) {
                onTarget++;
            }
            if (Math.hypot(forward, sideways) > 0.08) {
                moving++;
            }
            int now = sideways > 0.06 ? 1 : sideways < -0.06 ? -1 : 0;
            if (now != 0 && now != side) {
                if (side != 0) {
                    turns++;
                }
                side = now;
            }
        }

        public void swing() {
            swings++;
        }

        /** What the server confirmed since the last call. */
        public void score(int newHits, int newCrits, int newTaken, int newBlocked) {
            hits += newHits;
            crits += newCrits;
            blocked += newBlocked;
            taken += newTaken;
            if (newTaken > 0) {
                streak = 0;
                if (against < 2 && against + newTaken >= 2) {
                    enemyCombos++;
                }
                against += newTaken;
            }
            if (newHits > 0) {
                if (against >= 2 && against < 4) {
                    escapes++; // you broke their combo early
                }
                against = 0;
                streak += newHits;
                bestStreak = Math.max(bestStreak, streak);
            }
        }

        private long window() {
            return new long[] {900, 600, 420}[level];
        }

        /** Advances the reaction cues; call every frame with the time in milliseconds. */
        public void cueTick(long now) {
            if (nextAt == 0) {
                nextAt = now + 2000;
            }
            if (cue != CUE_NONE && now - cueAt > window()) {
                if (cue == CUE_GO) {
                    misses++;
                }
                clearCue(now);
            } else if (cue == CUE_NONE && now >= nextAt) {
                cue = level > 0 && random.nextInt(level == 1 ? 6 : 3) == 0 ? CUE_FAKE : CUE_GO;
                cueAt = now;
            }
        }

        /** You pressed attack during the reaction exercise. */
        public void cuePress(long now) {
            if (cue == CUE_GO) {
                lastMs = now - cueAt;
                totalMs += lastMs;
                reactions++;
                bestMs = Math.min(bestMs, lastMs);
            } else {
                falseStarts++; // too early, or on a red WAIT
            }
            clearCue(now);
        }

        private void clearCue(long now) {
            cue = CUE_NONE;
            nextAt = now + 1200 + random.nextInt(2500);
        }

        private static int pct(int part, int whole) {
            return whole == 0 ? 0 : Math.round(100f * Math.min(part, whole) / whole);
        }

        /** The one number that is kept for progress: a percentage, the best combo, or milliseconds. */
        public int score() {
            return switch (drill) {
                case AIM -> pct(onTarget, ticks);
                case MOVEMENT -> pct(moving, ticks);
                case COMBO -> bestStreak;
                case SHIELD -> pct(blocked, blocked + taken);
                case CRIT -> pct(crits, hits);
                default -> reactions == 0 ? 0 : (int) (totalMs / reactions);
            };
        }

        private String perMinute(int n) {
            return String.format("%.1f", ticks == 0 ? 0f : n * 1200f / ticks);
        }

        public String stats() {
            String time = ticks / 1200 + ":" + String.format("%02d", ticks / 20 % 60);
            return switch (drill) {
                case AIM -> time + "  on target " + score() + "%  hits " + hits + "/" + swings;
                case MOVEMENT -> time + "  moving " + score() + "%  side changes " + perMinute(turns)
                        + "/min  hit " + perMinute(taken) + "/min";
                case COMBO -> time + "  combo " + streak + " (best " + bestStreak + ")  hits " + hits + " misses "
                        + Math.max(0, swings - hits) + "  escaped " + escapes + "/" + enemyCombos;
                case SHIELD -> time + "  blocked " + blocked + "  got through " + taken + "  (" + score() + "%)";
                case CRIT -> time + "  crits " + crits + "/" + hits + " hits (" + score() + "%)  swings " + swings;
                default -> "average " + score() + " ms  best " + (reactions == 0 ? 0 : bestMs) + " ms  last "
                        + lastMs + " ms  early " + falseStarts + "  too slow " + misses;
            };
        }

        /** A short live tip. */
        public String tip() {
            return switch (drill) {
                case AIM -> ticks > 100 && score() < 40 ? "Move the mouse smoothly; do not chase in jerks" : "Stay with it";
                case MOVEMENT -> ticks > 100 && score() < 70 ? "You are standing still: strafe"
                        : ticks > 200 && turns * 1200 / ticks < 15 ? "Change side more often" : "Good movement";
                case COMBO -> against >= 2 ? "You are being comboed: get out" : streak >= 3 ? "Keep the pressure"
                        : "Sprint in, hit, reset your sprint";
                case SHIELD -> taken > blocked ? "Raise the shield earlier and face the bot" : "Good blocking";
                case CRIT -> hits >= 3 && score() < 50 ? "Hit while falling, not while rising or sprinting"
                        : "Jump, then hit on the way down";
                default -> falseStarts > reactions ? "Wait for green" : "Relax and watch the box";
            };
        }
    }
}
