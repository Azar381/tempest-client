package com.tempestwings;

/**
 * The F10 / F10+1 logic: tapping the menu key opens the main menu when it is released; pressing 1 while it is held
 * opens the quick panel instead. Pure state machine, no Minecraft classes.
 */
public final class MenuChord {
    public enum Action { NONE, PRIMARY, ALTERNATE }

    private boolean armed;

    /** True between the menu key going down and the chord being resolved. */
    public boolean armed() {
        return armed;
    }

    /**
     * @param pressed    the menu key was pressed since the last tick
     * @param held       the menu key is down now
     * @param oneDown    the 1 key was pressed or is down
     * @param screenOpen a screen is already open (then nothing is opened)
     */
    public Action step(boolean pressed, boolean held, boolean oneDown, boolean screenOpen) {
        if (screenOpen) {
            armed = false;
            return Action.NONE;
        }
        armed |= pressed;
        if (!armed) {
            return Action.NONE;
        }
        if (oneDown) {
            armed = false;
            return Action.ALTERNATE;
        }
        if (!held) {
            armed = false;
            return Action.PRIMARY;
        }
        return Action.NONE;
    }
}
