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
            RoleId.ELDER, RoleId.IDIOT, RoleId.SCAPEGOAT, RoleId.LITTLE_GIRL, RoleId.REVEALED_VILLAGER,
            RoleId.TWO_SISTERS, RoleId.THREE_BROTHERS, RoleId.FOX, RoleId.BEAR_TAMER,
            RoleId.RUSTY_SWORD_KNIGHT, RoleId.THIEF, RoleId.COMEDIAN, RoleId.WOLF_DOG,
            RoleId.WILD_CHILD, RoleId.INFECTED_WOLF, RoleId.DEVOTED_SERVANT,
            RoleId.BIG_BAD_WOLF, RoleId.ANGEL, RoleId.ABOMINABLE_SECTARIAN,
            RoleId.FLUTE_PLAYER, RoleId.STUTTERING_JUDGE, RoleId.COLOSSUS,
            RoleId.SAVANT_MONKEY, RoleId.PUPPET_MASTER, RoleId.POWERFUL_WOLF_MOTHER,
            RoleId.PYROMANIAC, RoleId.GYPSY);
    private final Map<RoleId, Role> roles = new EnumMap<>(RoleId.class);
    private final RuleProfile profile;
    private final boolean villageModule;
    private final boolean littleGirlHumanRecipe;
    private final boolean nocturneVariants;

    public RoleRegistry() { this(RuleProfile.CLASSIC); }

    public RoleRegistry(RuleProfile profile) {
        this(profile, false, false, false);
    }

    public RoleRegistry(RuleProfile profile, boolean villageModule) {
        this(profile, villageModule, false, false);
    }

    public RoleRegistry(RuleProfile profile, boolean villageModule, boolean nocturneVariants) {
        this(profile, villageModule, nocturneVariants, false);
    }

    private RoleRegistry(RuleProfile profile, boolean villageModule, boolean nocturneVariants, boolean littleGirlHumanRecipe) {
        this.nocturneVariants = nocturneVariants && profile == RuleProfile.THIERCELIEUX;
        this.profile = Objects.requireNonNull(profile, "profile");
        this.villageModule = villageModule && profile == RuleProfile.THIERCELIEUX;
        this.littleGirlHumanRecipe = littleGirlHumanRecipe;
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
                "Lors de votre premier appel, consultez les deux cartes réservées. Vous pouvez en prendre une ou rester Voleur, sauf si les deux sont des Loups : vous devez alors en choisir une.", true));
        register(new Role(RoleId.FLUTE_PLAYER, "Joueur de Flûte", Camp.NEUTRAL, "GOAT_HORN",
                "Chaque nuit, charmez deux autres personnes vivantes non encore charmées. Les charmés se reconnaissent. Vous gagnez lorsque tous les autres survivants sont charmés. Après une infection, vous ne charmez plus et rejoignez l’objectif de la meute.", true));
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
                "Une fois, pendant le vote, demandez secrètement un second scrutin éliminatoire sans débat. Il a lieu après les suites du premier verdict, si la partie continue.", true));
        register(new Role(RoleId.RUSTY_SWORD_KNIGHT, "Chevalier à l’Épée Rouillée", Camp.VILLAGE, "IRON_SWORD",
                "Si la meute vous élimine, une contamination différée frappe le premier Loup responsable situé à votre gauche.", true));
        register(new Role(RoleId.BIG_BAD_WOLF, "Grand-Méchant-Loup", Camp.WOLVES, "REDSTONE_BLOCK",
                "Après l’attaque collective, vous pouvez attaquer une autre personne hors de la meute. Ce pouvoir disparaît dès la mort d’un Loup, d’un Enfant Sauvage ou d’un Chien-Loup, quel que soit son camp.", true));
        register(new Role(RoleId.INFECTED_WOLF, "Infect Père des Loups", Camp.WOLVES, "FERMENTED_SPIDER_EYE",
                "Une fois, remplacez la dévoration de la victime de la meute par une infection secrète. Une infection réussie rallie sa cible à la meute sans changer sa carte.", true));
        register(new Role(RoleId.DEVOTED_SERVANT, "Servante Dévouée", Camp.VILLAGE, "LEATHER_CHESTPLATE",
                "Si vous n’êtes pas amoureuse, vous pouvez prendre la carte encore cachée d’une personne condamnée, avant sa révélation. Vous gardez vos propres liens et effets personnels ; ses réserves collectives ne sont pas recréées.", true));
        register(new Role(RoleId.COMEDIAN, "Comédien", Camp.VILLAGE, "PLAYER_HEAD",
                "Votre réserve publique contient trois cartes autorisées de Villageois à pouvoir. Chaque nuit, empruntez un pouvoir jusqu’au début de la nuit suivante ; sa carte est consommée à son utilisation effective.", true));
        register(new Role(RoleId.WILD_CHILD, "Enfant Sauvage", Camp.VILLAGE, "OAK_SAPLING",
                "Lors de votre premier appel, choisissez un modèle vivant. Sa mort vous fait rejoindre la meute à partir de la nuit suivante, sans changer votre carte.", true));
        register(new Role(RoleId.WOLF_DOG, "Chien-Loup", Camp.VILLAGE, "BONE",
                "Lors de votre premier appel, choisissez secrètement et définitivement le Village ou la meute. Votre carte reste Chien-Loup ; vous ne recevez pas d’autre pouvoir.", true));
        register(new Role(RoleId.ANGEL, "Ange", Camp.NEUTRAL, "FEATHER",
                "La partie commence par un débat et un vote avant la première nuit. Vous gagnez si vous mourez par verdict, attaque des Loups ou poison pendant ce premier cycle. Sinon, vous devenez Villageois.", true));
        register(new Role(RoleId.ABOMINABLE_SECTARIAN, "Abominable Sectaire", Camp.NEUTRAL, "RED_BANNER",
                "Deux groupes publics stables sont formés avant la partie. Vous gagnez lorsque tous les membres de l’autre groupe sont morts. Une infection remplace cet objectif par celui de la meute.", true));
        register(new Role(RoleId.GYPSY, "Gitane", Camp.VILLAGE, "AMETHYST_SHARD",
                "Variante Nocturne : après le premier décès, choisissez une question et un Spirite vivant pendant la nuit. À l’aube, le premier mort peut lui transmettre une réponse exacte à publier. Cinq consultations au maximum.", true));
        register(new Role(RoleId.COLOSSUS, "Colosse", Camp.VILLAGE, "IRON_GOLEM_SPAWN_EGG",
                "Si une attaque de la meute vous élimine malgré les protections et soins, choisissez un Loup à emporter en fin de nuit, après la Sorcière. Vous vous réveillez alors avec les Loups.", true));
        register(new Role(RoleId.SAVANT_MONKEY, "Singe Savant", Camp.VILLAGE, "PANDA_SPAWN_EGG",
                "Une seule nuit, avant la Voyante et la meute, inspectez successivement les cartes. Après un Villageois, continuez ou arrêtez-vous. Découvrir un Loup vous élimine immédiatement ; un solitaire met fin aux inspections.", true));
        register(new Role(RoleId.PUPPET_MASTER, "Marionnettiste", Camp.VILLAGE, "CARVED_PUMPKIN",
                "La première attaque de la meute qui vous atteint sacrifie votre marionnette : vous survivez, votre carte est révélée et vous perdez la parole dans les chats de Nocturne. Vous gardez vote et gestes ; une nouvelle attaque vous élimine.", true));
        register(new Role(RoleId.POWERFUL_WOLF_MOTHER, "Puissante Mère des Loups", Camp.WOLVES, "RED_DYE",
                "Après la meute et avant la Sorcière, pendant chacune des deux premières nuits, désignez une personne pour neutraliser immédiatement son pouvoir si elle appartient au Village. L’amour et les effets déjà posés demeurent ; viser un Loup n’a aucun effet.", true));
    }

    private void register(Role role) {
        if (roles.putIfAbsent(role.id(), role) != null) {
            throw new IllegalArgumentException("Rôle déjà enregistré : " + role.id());
        }
    }

    public Role get(RoleId id) { return Objects.requireNonNull(roles.get(id), "Rôle inconnu"); }
    public RuleProfile profile() { return profile; }
    public boolean villageModule() { return villageModule; }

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
                && (id != RoleId.LITTLE_GIRL || littleGirlHumanRecipe)
                && (id != RoleId.GYPSY || nocturneVariants)
                && (profile != RuleProfile.THIERCELIEUX
                || (id != RoleId.RAVEN && id != RoleId.PYROMANIAC) || villageModule);
    }

    /** A scoped registry for the six-human D06 recipe; ordinary registries remain locked. */
    public static RoleRegistry forLittleGirlHumanRecipe() {
        return new RoleRegistry(RuleProfile.THIERCELIEUX, false, false, true);
    }

    /** Roles that can safely be selected in a live composition for this profile. */
    public Collection<Role> all() { return roles.values().stream().filter(role -> playable(role.id())).toList(); }

    /** Complete identity catalogue, including roles not yet enabled for live games. */
    public Collection<Role> catalogue() { return roles.values().stream().toList(); }
}
