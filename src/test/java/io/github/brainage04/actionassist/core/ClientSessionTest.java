package io.github.brainage04.actionassist.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ClientSessionTest {
    private final Object player = new Object();
    private final Object level = new Object();

    @Test
    void ticksWithinOneSessionAreNotChanges() {
        ClientSession session = new ClientSession();

        assertFalse(session.update(true, player, level));
        assertFalse(session.update(true, player, level));
        assertFalse(session.update(true, player, level));
    }

    @Test
    void disconnectingEndsTheSessionOnce() {
        ClientSession session = new ClientSession();
        session.update(true, player, level);

        assertTrue(session.update(false, null, null));
        assertFalse(session.update(false, null, null));
    }

    @Test
    void disconnectedTicksBeforeTheFirstConnectionAreNotChanges() {
        ClientSession session = new ClientSession();

        assertFalse(session.update(false, null, null));
        assertFalse(session.update(false, null, null));
    }

    @Test
    void replacingThePlayerOrWorldWhileConnectedEndsTheSession() {
        ClientSession newPlayer = new ClientSession();
        assertFalse(newPlayer.update(true, player, level));
        assertTrue(newPlayer.update(true, new Object(), level));

        ClientSession newLevel = new ClientSession();
        assertFalse(newLevel.update(true, player, level));
        assertTrue(newLevel.update(true, player, new Object()));
    }

    @Test
    void reconnectingStartsANewSessionWithoutReportingAChange() {
        ClientSession session = new ClientSession();
        session.update(true, player, level);
        assertTrue(session.update(false, null, null));

        assertFalse(session.update(true, new Object(), new Object()));
    }
}
