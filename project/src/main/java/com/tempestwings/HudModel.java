package com.tempestwings;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;

/** The HUD editor's arithmetic and storage format. No Minecraft classes, so tools/SelfCheck can test all of it. */
public final class HudModel {
    private HudModel() {}

    /** Align modes, in the order the editor lists them. */
    public static final String[] ALIGN = {"Left", "Right", "Top", "Bottom", "Centre across", "Centre down"};

    /** How one widget looks when it does not follow the HUD theme. */
    public static final class Look {
        public boolean follow = true;
        public int bg = 0x101014;
        public int bgAlpha = 70;
        public int radius = 3;
        public int text = 0xF2F2F6;
        public int accent = 0xE3263A;
        public int second = 0xB9B9C4;
        public boolean border;
        public boolean glow;

        public void copy(Look from) {
            decode(from.encode());
        }

        public String encode() {
            return (follow ? 1 : 0) + " " + bg + " " + bgAlpha + " " + radius + " " + text + " " + accent + " "
                    + second + " " + (border ? 1 : 0) + " " + (glow ? 1 : 0);
        }

        /** Takes over a saved look; anything damaged leaves this one as it was. */
        public boolean decode(String s) {
            String[] p = s.trim().split(" ");
            if (p.length != 9) {
                return false;
            }
            int[] v = new int[9];
            try {
                for (int i = 0; i < 9; i++) {
                    v[i] = Integer.parseInt(p[i]);
                }
            } catch (NumberFormatException e) {
                return false;
            }
            follow = v[0] != 0;
            bg = v[1] & 0xFFFFFF;
            bgAlpha = clamp(v[2], 0, 100);
            radius = clamp(v[3], 0, 12);
            text = v[4] & 0xFFFFFF;
            accent = v[5] & 0xFFFFFF;
            second = v[6] & 0xFFFFFF;
            border = v[7] != 0;
            glow = v[8] != 0;
            return true;
        }
    }

    /** Every widget's placement and look, as parallel arrays. */
    public static final class Layout {
        public final boolean[] on;
        public final int[] x;
        public final int[] y;
        public final int[] scale;
        public final boolean[] locked;
        public final int[] order;
        public final Look[] look;

        public Layout(boolean[] on, int[] x, int[] y, int[] scale, boolean[] locked, int[] order, Look[] look) {
            this.on = on;
            this.x = x;
            this.y = y;
            this.scale = scale;
            this.locked = locked;
            this.order = order;
            this.look = look;
        }

        public String encode() {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < on.length; i++) {
                s.append(i).append(',').append(on[i] ? 1 : 0).append(',').append(x[i]).append(',').append(y[i])
                        .append(',').append(scale[i]).append(',').append(locked[i] ? 1 : 0).append(',')
                        .append(order[i]).append(',').append(look[i].encode()).append(';');
            }
            return s.toString();
        }

        /** Applies a saved layout; widgets it does not mention, and damaged entries, keep what they have. */
        public int decode(String data) {
            int taken = 0;
            for (String entry : data.split(";")) {
                String[] p = entry.split(",");
                if (p.length != 8) {
                    continue;
                }
                try {
                    int i = Integer.parseInt(p[0]);
                    if (i < 0 || i >= on.length) {
                        continue;
                    }
                    int nx = clamp(Integer.parseInt(p[2]), -1, 10000); // -1: not positioned yet
                    int ny = clamp(Integer.parseInt(p[3]), -1, 10000);
                    int size = clamp(Integer.parseInt(p[4]), 50, 300);
                    int z = clamp(Integer.parseInt(p[6]), -1000, 1000);
                    on[i] = p[1].equals("1");
                    x[i] = nx;
                    y[i] = ny;
                    scale[i] = size;
                    locked[i] = p[5].equals("1");
                    order[i] = z;
                    look[i].decode(p[7]);
                    taken++;
                } catch (NumberFormatException e) {
                    // a damaged entry is skipped
                }
            }
            return taken;
        }
    }

    /** Undo and redo over snapshots; one whole drag is one step. */
    public static final class History {
        private static final int LIMIT = 50;
        private final Deque<String> back = new ArrayDeque<>();
        private final Deque<String> forward = new ArrayDeque<>();

        /** Records the state from before a change. */
        public void push(String before) {
            back.push(before);
            forward.clear();
            if (back.size() > LIMIT) {
                back.removeLast();
            }
        }

        public boolean canUndo() {
            return !back.isEmpty();
        }

        public boolean canRedo() {
            return !forward.isEmpty();
        }

        public String undo(String current) {
            if (back.isEmpty()) {
                return current;
            }
            forward.push(current);
            return back.pop();
        }

        public String redo(String current) {
            if (forward.isEmpty()) {
                return current;
            }
            back.push(current);
            return forward.pop();
        }
    }

    public static int clamp(int v, int min, int max) {
        return v < min ? min : v > max ? max : v;
    }

    /**
     * Where a saved position belongs on a screen of another size: a widget in the far third keeps its distance to
     * that edge, one in the middle third keeps its distance to the centre.
     */
    public static int anchored(int pos, int size, int saved, int now) {
        if (saved <= 0 || saved == now) {
            return pos;
        }
        int middle = pos + size / 2;
        if (middle > saved * 2 / 3) {
            return now - (saved - pos);
        }
        if (middle >= saved / 3) {
            return pos + (now - saved) / 2;
        }
        return pos;
    }

    /** Lines boxes ({x, y, w, h}) up against an edge or centre line of {@code area}. */
    public static void align(int[][] boxes, int mode, int[] area) {
        for (int[] b : boxes) {
            switch (mode) {
                case 0 -> b[0] = area[0];
                case 1 -> b[0] = area[0] + area[2] - b[2];
                case 2 -> b[1] = area[1];
                case 3 -> b[1] = area[1] + area[3] - b[3];
                case 4 -> b[0] = area[0] + (area[2] - b[2]) / 2;
                default -> b[1] = area[1] + (area[3] - b[3]) / 2;
            }
        }
    }

    /** The smallest rectangle holding all the boxes. */
    public static int[] bounds(int[][] boxes) {
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE;
        int bottom = Integer.MIN_VALUE;
        for (int[] b : boxes) {
            left = Math.min(left, b[0]);
            top = Math.min(top, b[1]);
            right = Math.max(right, b[0] + b[2]);
            bottom = Math.max(bottom, b[1] + b[3]);
        }
        return new int[] {left, top, right - left, bottom - top};
    }

    /** Gives the boxes equal gaps between the first and the last, across or down. */
    public static void distribute(int[][] boxes, boolean across) {
        if (boxes.length < 3) {
            return;
        }
        int p = across ? 0 : 1;
        int[][] sorted = boxes.clone();
        Arrays.sort(sorted, Comparator.comparingInt(b -> b[p]));
        int total = 0;
        for (int[] b : sorted) {
            total += b[p + 2];
        }
        int[] last = sorted[sorted.length - 1];
        float gap = (last[p] + last[p + 2] - sorted[0][p] - total) / (float) (sorted.length - 1);
        float at = sorted[0][p];
        for (int[] b : sorted) {
            b[p] = Math.round(at);
            at += b[p + 2] + gap;
        }
    }

    /**
     * Snaps a moving box along one axis. Edges and centre are pulled to the screen's edges and centre line and to the
     * other boxes' edges and centres; failing that, to the grid. Returns {new position, guide line or -1}.
     */
    public static int[] snap(int pos, int size, int[][] others, int axis, int screen, int grid, int tolerance) {
        int best = tolerance + 1;
        int result = pos;
        int guide = -1;
        int[] mine = {0, size / 2, size};
        for (int i = -1; i < others.length; i++) {
            int from = i < 0 ? 0 : others[i][axis];
            int length = i < 0 ? screen : others[i][axis + 2];
            for (int line : new int[] {from, from + length / 2, from + length}) {
                for (int offset : mine) {
                    int d = Math.abs(pos + offset - line);
                    if (d < best) {
                        best = d;
                        result = line - offset;
                        guide = line;
                    }
                }
            }
        }
        if (guide < 0 && grid > 1) {
            result = Math.round(pos / (float) grid) * grid;
        }
        return new int[] {result, guide};
    }
}
