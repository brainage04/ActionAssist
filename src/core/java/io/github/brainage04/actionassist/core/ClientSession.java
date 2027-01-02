package io.github.brainage04.actionassist.core;

/**
 * Tracks the connected client session. The client replaces its player and level on respawn and
 * dimension changes, and clears them on disconnect, so a new identity means the previous session
 * ended even when the next tick is still connected.
 */
public final class ClientSession {
    private boolean connected;
    private Object player;
    private Object level;

    /**
     * Records this tick's session.
     *
     * @return whether an already connected session ended or its player or level was replaced
     */
    public boolean update(boolean connected, Object player, Object level) {
        boolean changed =
                this.connected && (!connected || this.player != player || this.level != level);
        this.connected = connected;
        this.player = connected ? player : null;
        this.level = connected ? level : null;
        return changed;
    }
}
