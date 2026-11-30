package fr.marcy.nocturne.player;

import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerSnapshotRecoveryTest {
    @Test void missingWorldSkipsTeleportAndARejectedTeleportCanBeRetried() {
        var attempted = new AtomicBoolean();
        assertThrows(IllegalStateException.class, () -> PlayerSnapshot.requireReturn(false, () -> {
            attempted.set(true);
            return true;
        }, "ancien"));
        assertFalse(attempted.get());
        assertThrows(IllegalStateException.class, () -> PlayerSnapshot.requireReturn(true, () -> false, "ancien"));
        assertDoesNotThrow(() -> PlayerSnapshot.requireReturn(true, () -> true, "ancien"));
    }
}
