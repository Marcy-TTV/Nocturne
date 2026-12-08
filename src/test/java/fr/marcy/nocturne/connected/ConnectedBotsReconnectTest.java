package fr.marcy.nocturne.connected;

import java.time.Duration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConnectedBotsReconnectTest {
    @Test void humanRecipeWaitsOnlyForTheConfiguredReconnectGraceAndResetsAfterReturn() {
        var grace = new ConnectedBots.ReconnectGrace();
        long start = Duration.ofSeconds(10).toNanos();

        assertEquals(60, grace.remainingSeconds(start, 60));
        assertEquals(59, grace.remainingSeconds(start + Duration.ofSeconds(1).toNanos(), 60));
        assertEquals(1, grace.remainingSeconds(start + Duration.ofSeconds(59).toNanos(), 60));
        assertEquals(0, grace.remainingSeconds(start + Duration.ofSeconds(60).toNanos(), 60));

        grace.reconnected();
        assertEquals(60, grace.remainingSeconds(start + Duration.ofSeconds(75).toNanos(), 60));
    }
}
