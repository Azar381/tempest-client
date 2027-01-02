package com.tempestwings.update;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Version comparison for Tempest Client releases such as 1.8.0-beta or 1.9.0-beta.2. */
public final class SemVer implements Comparable<SemVer> {
    private final int[] numbers;
    private final String[] pre;

    private SemVer(int[] numbers, String[] pre) {
        this.numbers = numbers;
        this.pre = pre;
    }

    public static SemVer parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("Version is null");
        }
        String value = text.trim();
        if (value.startsWith("v") || value.startsWith("V")) {
            value = value.substring(1);
        }
        int plus = value.indexOf('+');
        if (plus >= 0) {
            value = value.substring(0, plus);
        }
        String preText = "";
        int dash = value.indexOf('-');
        if (dash >= 0) {
            preText = value.substring(dash + 1);
            value = value.substring(0, dash);
        }
        String[] parts = value.split("\\.");
        if (parts.length < 1 || parts.length > 4) {
            throw new IllegalArgumentException("Bad version: " + text);
        }
        int[] numbers = new int[3];
        for (int i = 0; i < parts.length && i < 3; i++) {
            numbers[i] = Integer.parseInt(parts[i]);
        }
        String[] pre = preText.isEmpty() ? new String[0] : preText.split("\\.");
        return new SemVer(numbers, pre);
    }

    public static boolean isValid(String text) {
        try {
            return parse(text) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean isPrerelease() {
        return pre.length > 0;
    }

    public String normalized() {
        StringBuilder out = new StringBuilder();
        out.append(numbers[0]).append('.').append(numbers[1]).append('.').append(numbers[2]);
        if (pre.length > 0) {
            out.append('-').append(String.join(".", pre));
        }
        return out.toString();
    }

    @Override
    public int compareTo(SemVer other) {
        for (int i = 0; i < 3; i++) {
            if (numbers[i] != other.numbers[i]) {
                return numbers[i] < other.numbers[i] ? -1 : 1;
            }
        }
        // A release is newer than a prerelease of the same number.
        if (pre.length == 0 && other.pre.length == 0) {
            return 0;
        }
        if (pre.length == 0) {
            return 1;
        }
        if (other.pre.length == 0) {
            return -1;
        }
        int count = Math.max(pre.length, other.pre.length);
        for (int i = 0; i < count; i++) {
            if (i >= pre.length) {
                return -1;
            }
            if (i >= other.pre.length) {
                return 1;
            }
            String a = pre[i];
            String b = other.pre[i];
            boolean aNum = a.matches("\\d+");
            boolean bNum = b.matches("\\d+");
            int cmp;
            if (aNum && bNum) {
                cmp = Long.compare(Long.parseLong(a), Long.parseLong(b));
            } else if (aNum != bNum) {
                cmp = aNum ? -1 : 1;
            } else {
                cmp = a.toLowerCase(Locale.ROOT).compareTo(b.toLowerCase(Locale.ROOT));
            }
            if (cmp != 0) {
                return cmp < 0 ? -1 : 1;
            }
        }
        return 0;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SemVer && compareTo((SemVer) other) == 0;
    }

    @Override
    public int hashCode() {
        return normalized().toLowerCase(Locale.ROOT).hashCode();
    }

    @Override
    public String toString() {
        return normalized();
    }

    /** Splits a dotted version into numeric parts, ignoring any suffix. */
    public static List<Integer> numericParts(String text) {
        List<Integer> out = new ArrayList<>();
        if (text == null) {
            return out;
        }
        String value = text.trim();
        if (value.startsWith("v") || value.startsWith("V")) {
            value = value.substring(1);
        }
        for (String part : value.split("[.\\-+]")) {
            if (part.matches("\\d+")) {
                out.add(Integer.parseInt(part));
            } else {
                break;
            }
        }
        return out;
    }
}
