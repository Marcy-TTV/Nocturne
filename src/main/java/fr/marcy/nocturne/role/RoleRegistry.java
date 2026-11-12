package fr.marcy.nocturne.role;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** Built-in original roles. No Paper objects or mutable session state live here. */
public final class RoleRegistry {
    private final Map<RoleId, Role> roles = new EnumMap<>(RoleId.class);

    public RoleRegistry() {
        register(new Role(RoleId.VILLAGER, "Villageois", Camp.VILLAGE, "WHEAT",
                "Observez, débattez et votez. Vous gagnez lorsque la dernière menace de la meute disparaît.", false));
        register(new Role(RoleId.WEREWOLF, "Loup-Garou", Camp.WOLVES, "RED_DYE",
                "Chaque nuit, votez avec la meute pour dévorer une personne extérieure à celle-ci. Une égalité ne fait aucune victime.", false));
        register(new Role(RoleId.SEER, "Voyante", Camp.VILLAGE, "ENDER_EYE",
                "Chaque nuit, observez une autre personne vivante. Son rôle exact vous sera révélé en privé, une seule fois.", true));
        register(new Role(RoleId.WITCH, "Sorcière", Camp.VILLAGE, "POTION",
                "Vous avez une potion de vie et une potion de mort pour toute la partie. Vous pouvez sauver la victime de la meute et empoisonner une autre personne pendant la même nuit.", true));
        register(new Role(RoleId.GUARD, "Salvateur", Camp.VILLAGE, "SHIELD",
                "Chaque nuit, protégez une personne, vous-même compris, contre les attaques des Loups. Jamais la même personne deux nuits de suite. Le poison et le chagrin ignorent cette protection.", true));
        register(new Role(RoleId.HUNTER, "Chasseur", Camp.VILLAGE, "BOW",
                "À votre mort, vous disposez de quinze secondes pour emporter une personne vivante avec vous. Un abandon ne déclenche pas le tir.", true));
        register(new Role(RoleId.CUPID, "Cupidon", Camp.VILLAGE, "POPPY",
                "La première nuit, liez deux personnes amoureuses. La mort de l'une entraîne celle de l'autre. Deux amoureux de camps différents doivent être les deux derniers survivants pour gagner.", true));
        register(new Role(RoleId.RAVEN, "Corbeau", Camp.VILLAGE, "FEATHER",
                "Chaque nuit, marquez une autre personne vivante. Elle recevra deux voix supplémentaires lors du vote du lendemain, annoncées publiquement.", true));
        register(new Role(RoleId.WHITE_WOLF, "Loup-Garou Blanc", Camp.WOLVES, "WHITE_DYE",
                "Vous votez avec la meute. Les nuits paires, vous pouvez secrètement éliminer un autre Loup. Votre seul objectif est de rester l'unique survivant.", true));
        register(new Role(RoleId.JESTER, "Bouffon", Camp.NEUTRAL, "CARVED_PUMPKIN",
                "Faites-vous éliminer par le vote public pour gagner individuellement. La partie continue ensuite. Toute autre cause de mort ne vous apporte pas cette victoire.", true));
    }

    private void register(Role role) {
        if (roles.putIfAbsent(role.id(), role) != null) {
            throw new IllegalArgumentException("Rôle déjà enregistré : " + role.id());
        }
    }

    public Role get(RoleId id) { return Objects.requireNonNull(roles.get(id), "Rôle inconnu"); }
    public Collection<Role> all() { return Collections.unmodifiableCollection(roles.values()); }
}
