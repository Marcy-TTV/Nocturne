package fr.marcy.nocturne.role;

import fr.marcy.nocturne.game.RuleProfile;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;

/** Built-in original roles. No Paper objects or mutable session state live here. */
public final class RoleRegistry {
    private static final EnumSet<RoleId> IMPLEMENTED = EnumSet.of(
            RoleId.VILLAGER, RoleId.WEREWOLF, RoleId.SEER, RoleId.WITCH, RoleId.GUARD,
            RoleId.HUNTER, RoleId.CUPID, RoleId.RAVEN, RoleId.WHITE_WOLF, RoleId.JESTER,
            RoleId.ELDER, RoleId.IDIOT, RoleId.SCAPEGOAT, RoleId.REVEALED_VILLAGER,
            RoleId.TWO_SISTERS, RoleId.THREE_BROTHERS, RoleId.FOX, RoleId.BEAR_TAMER,
            RoleId.RUSTY_SWORD_KNIGHT);
    private final Map<RoleId, Role> roles = new EnumMap<>(RoleId.class);
    private final RuleProfile profile;

    public RoleRegistry() { this(RuleProfile.CLASSIC); }

    public RoleRegistry(RuleProfile profile) {
        this.profile = Objects.requireNonNull(profile, "profile");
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
        register(new Role(RoleId.ELDER, "Ancien", Camp.VILLAGE, "OAK_SAPLING",
                "Vous survivez à la première attaque des Loups qui vous atteint. Une nouvelle attaque vous tue. Si le Village vous élimine par verdict, poison ou tir, ses personnages perdent leurs pouvoirs spéciaux.", true));
        register(new Role(RoleId.IDIOT, "Idiot du Village", Camp.VILLAGE, "FEATHER",
                "Votre première condamnation révèle votre identité et vous laisse en vie, mais vous ne votez plus. Une seconde condamnation vous élimine. Si vous étiez Capitaine, la fonction disparaît sans successeur.", true));
        register(new Role(RoleId.SCAPEGOAT, "Bouc Émissaire", Camp.VILLAGE, "GOAT_HORN",
                "Une égalité au verdict vous condamne à la place des ex æquo, avant le départage du Capitaine. À votre élimination, désignez les personnes autorisées à voter durant la journée suivante.", true));
        register(new Role(RoleId.LITTLE_GIRL, "Petite Fille", Camp.VILLAGE, "SPYGLASS",
                "Pendant l’éveil collectif de la meute, vous pouvez tenter d’observer la scène. Les Loups peuvent vous surprendre ; leur appel individuel n’est jamais espionnable.", true));
        register(new Role(RoleId.THIEF, "Voleur", Camp.VILLAGE, "IRON_SWORD",
                "La première nuit, choisissez l’une des deux cartes réservées. Si elles sont toutes deux des Loups, le choix d’un Loup est obligatoire.", true));
        register(new Role(RoleId.FLUTE_PLAYER, "Joueur de Flûte", Camp.NEUTRAL, "GOAT_HORN",
                "Chaque nuit, charme de nouvelles personnes. Vous gagnez lorsque tous les autres survivants sont charmés.", true));
        register(new Role(RoleId.PYROMANIAC, "Pyromane", Camp.VILLAGE, "FLINT_AND_STEEL",
                "Une fois, incendiez un bâtiment pour en chasser l’occupant et déclencher l’effet sur la meute prévu par les règles du Village.", true));
        register(new Role(RoleId.REVEALED_VILLAGER, "Villageois-Villageois", Camp.VILLAGE, "PAPER",
                "Votre identité de Villageois est publiquement certaine dès le début. Vous ne gagnez aucune immunité supplémentaire.", true));
        register(new Role(RoleId.TWO_SISTERS, "Deux Sœurs", Camp.VILLAGE, "PINK_DYE",
                "Deux porteuses se reconnaissent au début de la partie. Le pouvoir représente un groupe de deux cartes.", false));
        register(new Role(RoleId.THREE_BROTHERS, "Trois Frères", Camp.VILLAGE, "BROWN_DYE",
                "Trois porteurs se reconnaissent au début de la partie. Le pouvoir représente un groupe de trois cartes.", false));
        register(new Role(RoleId.FOX, "Renard", Camp.VILLAGE, "RABBIT_FOOT",
                "La nuit, examinez un groupe de trois voisins et apprenez seulement s’il comprend un Loup. Un résultat négatif éteint votre pouvoir.", true));
        register(new Role(RoleId.BEAR_TAMER, "Montreur d’Ours", Camp.VILLAGE, "BELL",
                "Chaque matin, un grognement public signale si un de vos voisins survivants est Loup. Une infection modifie ce présage selon le profil adopté.", true));
        register(new Role(RoleId.STUTTERING_JUDGE, "Juge Bègue", Camp.VILLAGE, "WRITABLE_BOOK",
                "Une fois, déclenchez secrètement un scrutin éliminatoire supplémentaire sans débat.", true));
        register(new Role(RoleId.RUSTY_SWORD_KNIGHT, "Chevalier à l’Épée Rouillée", Camp.VILLAGE, "IRON_SWORD",
                "Si la meute vous élimine, une contamination différée frappe le premier Loup responsable situé à votre gauche.", true));
        register(new Role(RoleId.BIG_BAD_WOLF, "Grand-Méchant-Loup", Camp.WOLVES, "REDSTONE_BLOCK",
                "Après l’attaque collective, vous pouvez viser une seconde victime tant qu’aucune des identités définies par la règle n’a été éliminée.", true));
        register(new Role(RoleId.INFECTED_WOLF, "Infect Père des Loups", Camp.WOLVES, "FERMENTED_SPIDER_EYE",
                "Une fois, remplacez une dévoration par une infection qui rallie sa cible à la meute.", true));
        register(new Role(RoleId.DEVOTED_SERVANT, "Servante Dévouée", Camp.VILLAGE, "LEATHER_CHESTPLATE",
                "Avant la révélation d’une personne condamnée, vous pouvez abandonner votre identité pour prendre sa carte si elle est encore cachée.", true));
        register(new Role(RoleId.COMEDIAN, "Comédien", Camp.VILLAGE, "PLAYER_HEAD",
                "Chaque nuit, empruntez temporairement l’un des pouvoirs autorisés de votre réserve préparée avant la partie.", true));
        register(new Role(RoleId.WILD_CHILD, "Enfant Sauvage", Camp.VILLAGE, "OAK_SAPLING",
                "Choisissez un modèle au début. Sa disparition vous fait rejoindre la meute selon le calendrier du profil.", true));
        register(new Role(RoleId.WOLF_DOG, "Chien-Loup", Camp.VILLAGE, "BONE",
                "Au début, choisissez définitivement de rejoindre le Village ou la meute ; vous ne recevez pas d’autre pouvoir.", true));
        register(new Role(RoleId.ANGEL, "Ange", Camp.NEUTRAL, "FEATHER",
                "Votre objectif solitaire dépend de votre élimination lors du premier tour ; la fenêtre exacte doit suivre la règle choisie.", true));
        register(new Role(RoleId.ABOMINABLE_SECTARIAN, "Abominable Sectaire", Camp.NEUTRAL, "RED_BANNER",
                "Vous gagnez lorsque le groupe opposé au vôtre a disparu. Les deux groupes sont définis publiquement avant la partie.", true));
        register(new Role(RoleId.GYPSY, "Gitane", Camp.VILLAGE, "AMETHYST_SHARD",
                "Avec le module Spiritisme, sélectionnez une question disponible et le Spirite qui la posera au matin.", true));
        register(new Role(RoleId.COLOSSUS, "Colosse", Camp.VILLAGE, "IRON_GOLEM_SPAWN_EGG",
                "Si la meute vous élimine durant la nuit, choisissez un Loup à emporter en fin de nuit, après la Sorcière.", true));
        register(new Role(RoleId.SAVANT_MONKEY, "Singe Savant", Camp.VILLAGE, "PANDA_SPAWN_EGG",
                "Une seule nuit, inspectez les blasons avant la Voyante et la meute. Découvrir un Loup vous élimine immédiatement.", true));
        register(new Role(RoleId.PUPPET_MASTER, "Marionnettiste", Camp.VILLAGE, "CARVED_PUMPKIN",
                "La première désignation de la meute vous révèle et vous prive de parole sans supprimer votre vote ; une seconde vous élimine.", true));
        register(new Role(RoleId.POWERFUL_WOLF_MOTHER, "Puissante Mère des Loups", Camp.WOLVES, "RED_DYE",
                "Après la meute et avant la Sorcière, pendant les deux premières nuits, vous pouvez neutraliser le pouvoir d’un joueur.", true));
    }

    private void register(Role role) {
        if (roles.putIfAbsent(role.id(), role) != null) {
            throw new IllegalArgumentException("Rôle déjà enregistré : " + role.id());
        }
    }

    public Role get(RoleId id) { return Objects.requireNonNull(roles.get(id), "Rôle inconnu"); }
    public RuleProfile profile() { return profile; }

    /** Availability is separate from lookup so historical reports remain displayable. */
    public boolean supports(RoleId id) {
        if (id == null || !roles.containsKey(id)) return false;
        if (profile == RuleProfile.THIERCELIEUX) return id != RoleId.JESTER;
        return switch (id) {
            case VILLAGER, WEREWOLF, SEER, WITCH, GUARD, HUNTER, CUPID, RAVEN, WHITE_WOLF, JESTER -> true;
            default -> false;
        };
    }

    /** True only when the gameplay behavior and composition contract are implemented. */
    public boolean playable(RoleId id) {
        return supports(id) && IMPLEMENTED.contains(id)
                && (profile != RuleProfile.THIERCELIEUX || id != RoleId.RAVEN);
    }

    /** Roles that can safely be selected in a live composition for this profile. */
    public Collection<Role> all() { return roles.values().stream().filter(role -> playable(role.id())).toList(); }

    /** Complete identity catalogue, including roles not yet enabled for live games. */
    public Collection<Role> catalogue() { return roles.values().stream().toList(); }
}
