package io.github.brainage04.actionassist.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HeldKeyTest {
    private final HeldKey held = new HeldKey();

    @Test
    void automationReassertsAfterFocusLossAndReleasesExactlyOnce() {
        assertTrue(held.shouldChange(true, false));
        assertFalse(held.shouldChange(true, true));
        // Losing focus released all mappings, but the macro is still active.
        assertTrue(held.shouldChange(true, false));
        assertTrue(held.shouldChange(false, true));
        assertFalse(held.shouldChange(false, true));
    }

    @Test
    void playerHeldKeyIsNotReleasedOnStop() {
        assertFalse(held.shouldChange(true, true));
        assertFalse(held.shouldChange(false, true));
    }

    @Test
    void automationPicksUpAKeyWhenThePlayerReleasesIt() {
        assertFalse(held.shouldChange(true, true));
        assertTrue(held.shouldChange(true, false));
        assertTrue(held.shouldChange(false, true));
    }

    @Test
    void stopAfterFocusLossDoesNotClaimTheNextPhysicalPress() {
        assertTrue(held.shouldChange(true, false));
        assertFalse(held.shouldChange(false, false));
        assertFalse(held.shouldChange(false, true));
    }
}
