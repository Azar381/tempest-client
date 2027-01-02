package com.tempestwings.update;

/** Update channels. Beta includes prereleases, stable only full releases. */
public enum UpdateChannel {
    STABLE("stable", "Stable"),
    BETA("beta", "Beta");

    public final String key;
    public final String label;

    UpdateChannel(String key, String label) {
        this.key = key;
        this.label = label;
    }

    public static UpdateChannel parse(String value) {
        if (value != null) {
            String lower = value.trim().toLowerCase(java.util.Locale.ROOT);
            for (UpdateChannel channel : values()) {
                if (channel.key.equals(lower)) {
                    return channel;
                }
            }
        }
        return BETA;
    }
}
