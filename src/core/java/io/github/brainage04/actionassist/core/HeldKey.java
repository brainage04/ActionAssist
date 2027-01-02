package io.github.brainage04.actionassist.core;

/**
 * Tracks a key mapping the automation holds on the player's behalf. A key that was already down
 * when the automation first asked for it belongs to the player and is never claimed or released;
 * a key the automation pressed is re-asserted after external releases such as focus changes.
 */
public final class HeldKey {
    private boolean owned;

    /** Returns whether the caller should change the mapping to the requested state. */
    public boolean shouldChange(boolean requested, boolean currentlyDown) {
        if (requested) {
            if (currentlyDown) {
                return false;
            }
            owned = true;
            return true;
        }
        boolean release = owned && currentlyDown;
        owned = false;
        return release;
    }
}
