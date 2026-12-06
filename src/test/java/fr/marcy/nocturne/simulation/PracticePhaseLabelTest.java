package fr.marcy.nocturne.simulation;

import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.presentation.TextLayout;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PracticePhaseLabelTest {
    @Test void theCountdownKeepsThePhaseAndItsMeaningVisible() {
        assertEquals("Simulation · Capitaine", SimulationLab.practicePhaseLabel(GamePhase.MAYOR_ELECTION));
        assertEquals("Simulation · Débat", SimulationLab.practicePhaseLabel(GamePhase.DAY_DISCUSSION));
        for (GamePhase phase : GamePhase.values()) {
            String label = SimulationLab.practicePhaseLabel(phase);
            assertTrue(TextLayout.width(Component.text(label + " · 999 s")) <= TextLayout.STATUS,
                    () -> phase + " exceeds the countdown width: " + label);
        }
    }
}
