package fr.marcy.nocturne.connected.preset;

import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConnectedPresetLittleGirlRecipeTest {
    @Test void theSixHumanRecipeIsValidAndDoesNotUnlockTheOrdinaryComposition() {
        var recipe = ConnectedPreset.littleGirlHumanRecipe();

        assertTrue(recipe.littleGirlHumanRecipeErrors(6).isEmpty(),
                () -> recipe.littleGirlHumanRecipeErrors(6).toString());
        assertTrue(RoleRegistry.forLittleGirlHumanRecipe().playable(RoleId.LITTLE_GIRL));
        assertFalse(new RoleRegistry(fr.marcy.nocturne.game.RuleProfile.THIERCELIEUX)
                .playable(RoleId.LITTLE_GIRL));

        var ordinary = ConnectedPreset.balanced("Ordinaire", 6, 0)
                .withRoles(recipe.roles()).withHostRole(RoleId.LITTLE_GIRL);
        assertTrue(ordinary.validationErrors(6).stream().anyMatch(error -> error.contains("Petite Fille")));
    }

    @Test void theAdministratorCanAssignExactlyTheOtherFiveRoles() {
        var roles = Map.of("Loup", RoleId.WEREWOLF,
                "Habitant1", RoleId.VILLAGER,
                "Habitant2", RoleId.VILLAGER,
                "Habitant3", RoleId.VILLAGER,
                "Habitant4", RoleId.VILLAGER);
        var recipe = ConnectedPreset.littleGirlHumanRecipe().withHumanRoles(roles);

        assertTrue(recipe.littleGirlHumanRecipeErrors(6).isEmpty(),
                () -> recipe.littleGirlHumanRecipeErrors(6).toString());
        assertTrue(recipe.withHumanRoles(Map.of("Habitant1", RoleId.LITTLE_GIRL))
                .littleGirlHumanRecipeErrors(6).stream().anyMatch(error -> error.contains("réservée")));
    }

    @Test void theRecipeRejectsChangedSeatCountsBotsAndMissingGirlCard() {
        var recipe = ConnectedPreset.littleGirlHumanRecipe();

        assertFalse(recipe.withHumans(5).littleGirlHumanRecipeErrors(6).isEmpty());
        assertFalse(recipe.withHumans(5).withBots(java.util.List.of(new ConnectedPreset.BotSlot()))
                .littleGirlHumanRecipeErrors(6).isEmpty());
        assertTrue(recipe.withRoles(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5))
                .littleGirlHumanRecipeErrors(6).stream().anyMatch(error -> error.contains("exactement une carte")));
    }
}
