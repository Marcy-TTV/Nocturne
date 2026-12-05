package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import java.util.Map;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RolePresentationIconTest {
    @Test
    void classicRoleIconsKeepTheirHistoricalMaterials() {
        var expected = Map.of(RoleId.VILLAGER, Material.WHEAT,
                RoleId.WEREWOLF, Material.RED_DYE, RoleId.SEER, Material.ENDER_EYE,
                RoleId.WITCH, Material.POTION, RoleId.GUARD, Material.SHIELD,
                RoleId.HUNTER, Material.BOW, RoleId.CUPID, Material.PINK_DYE,
                RoleId.RAVEN, Material.FEATHER, RoleId.WHITE_WOLF, Material.WHITE_DYE,
                RoleId.JESTER, Material.CARVED_PUMPKIN);
        expected.forEach((role, material) -> assertEquals(material, RolePresentation.icon(role), role.name()));
    }

    @Test
    void officialCardsUseTheirDeclaredVanillaIconsEvenBeforeGameplayActivation() {
        var classic = new RoleRegistry(RuleProfile.CLASSIC);
        var official = new RoleRegistry(RuleProfile.THIERCELIEUX);
        for (RoleId role : RoleId.values()) {
            if (classic.supports(role)) continue;
            var icon = RolePresentation.icon(role);
            assertEquals(Material.valueOf(official.get(role).icon()), icon, role.name());
            assertNotEquals(Material.AIR, icon, role.name());
            assertNotEquals(Material.WHEAT, icon, role.name());
        }
    }
}
