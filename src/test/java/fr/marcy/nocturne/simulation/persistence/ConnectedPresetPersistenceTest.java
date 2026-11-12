package fr.marcy.nocturne.simulation.persistence;

import fr.marcy.nocturne.connected.preset.ConnectedPreset;
import fr.marcy.nocturne.connected.preset.ConnectedPreset.BotSlot;
import fr.marcy.nocturne.connected.preset.ConnectedPresetStore;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ConnectedPresetPersistenceTest {
    @TempDir Path directory;

    @Test void keepsAuthenticatedAccountSelectionsAndRoleOverridesOnReload() {
        var store = store();
        var template = store.defaults().getFirst();
        var roster = new ArrayList<>(template.bots());
        roster.removeLast();
        roster.set(0, new BotSlot("VoyanteQA", RoleId.SEER, false));
        roster.set(1, new BotSlot("LoupQA", RoleId.WEREWOLF, true));
        var configured = template.withName("Épreuve connectée").withBots(roster).withHumans(2)
                .withHostRole(RoleId.WITCH).withHumanRoles(Map.of("ChasseurQA", RoleId.HUNTER))
                .withBehavior(BotBehavior.SCRIPTED).withSeed(Long.MIN_VALUE);

        store.save(configured, null);
        assertEquals(List.of(configured), store().custom());
        assertEquals(store.defaults(), store().defaults());
        assertThrows(IllegalArgumentException.class, () -> store.save(configured.withName("ÉPREUVE CONNECTÉE"), null));
        assertThrows(IllegalArgumentException.class, () -> store.save(configured.withName(template.name()), null));

        var renamed = configured.withName("Nouvelle partie");
        var reopened = store();
        reopened.save(renamed, configured.name());
        assertEquals(List.of(renamed), store().custom());
        reopened.delete(renamed.name());
        assertTrue(store().custom().isEmpty());
    }

    @Test void rejectsDuplicateAccountsAndAssignmentsBeyondComposition() {
        var preset = ConnectedPreset.balanced("Contrôle", 1, 11);
        var slots = new ArrayList<>(preset.bots());
        slots.set(0, new BotSlot("BotQA", RoleId.SEER, true));
        slots.set(1, new BotSlot("botqa", RoleId.SEER, true));
        var invalid = preset.withBots(slots);
        var errors = invalid.validationErrors(6);
        assertTrue(errors.stream().anyMatch(error -> error.contains("en double")));
        assertTrue(errors.stream().anyMatch(error -> error.contains("composition")));
        assertThrows(IllegalArgumentException.class, () -> store().save(invalid, null));
    }

    @Test void allSixTemplatesUseLegalNocturneCompositions() {
        var presets = store().defaults();
        assertEquals(6, presets.size());
        assertEquals(12, presets.getFirst().participants());
        assertEquals(11, presets.getFirst().bots().size());
        assertEquals(1, presets.getFirst().humans());
        for (var preset : presets) assertTrue(preset.validationErrors(6).isEmpty(), () -> preset.name() + preset.validationErrors(6));
    }

    private ConnectedPresetStore store() { return new ConnectedPresetStore(directory, Logger.getAnonymousLogger()); }
}
