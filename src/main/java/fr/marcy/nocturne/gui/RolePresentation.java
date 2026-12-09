package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.role.RoleId;
import org.bukkit.Material;

/** Vanilla fallback artwork keeps the game usable without a resource pack. */
public final class RolePresentation {
    private RolePresentation() {}
    public static Material icon(RoleId role) {
        return switch (role) {
            case VILLAGER -> Material.WHEAT;
            case WEREWOLF -> Material.RED_DYE;
            case SEER -> Material.ENDER_EYE;
            case WITCH -> Material.POTION;
            case GUARD -> Material.SHIELD;
            case HUNTER -> Material.BOW;
            case CUPID -> Material.PINK_DYE;
            case RAVEN -> Material.FEATHER;
            case WHITE_WOLF -> Material.WHITE_DYE;
            case JESTER -> Material.CARVED_PUMPKIN;
            case ELDER -> Material.OAK_SAPLING;
            case IDIOT -> Material.FEATHER;
            case SCAPEGOAT -> Material.GOAT_HORN;
            case LITTLE_GIRL -> Material.SPYGLASS;
            case THIEF, RUSTY_SWORD_KNIGHT -> Material.IRON_SWORD;
            case FLUTE_PLAYER -> Material.GOAT_HORN;
            case PYROMANIAC -> Material.FLINT_AND_STEEL;
            case REVEALED_VILLAGER -> Material.PAPER;
            case TWO_SISTERS -> Material.PINK_DYE;
            case THREE_BROTHERS -> Material.BROWN_DYE;
            case FOX -> Material.RABBIT_FOOT;
            case BEAR_TAMER -> Material.BELL;
            case STUTTERING_JUDGE -> Material.WRITABLE_BOOK;
            case BIG_BAD_WOLF -> Material.REDSTONE_BLOCK;
            case INFECTED_WOLF -> Material.FERMENTED_SPIDER_EYE;
            case DEVOTED_SERVANT -> Material.LEATHER_CHESTPLATE;
            case COMEDIAN -> Material.PLAYER_HEAD;
            case WILD_CHILD -> Material.OAK_SAPLING;
            case WOLF_DOG -> Material.BONE;
            case ANGEL -> Material.FEATHER;
            case ABOMINABLE_SECTARIAN -> Material.RED_BANNER;
            case GYPSY -> Material.AMETHYST_SHARD;
            case COLOSSUS -> Material.IRON_GOLEM_SPAWN_EGG;
            case SAVANT_MONKEY -> Material.PANDA_SPAWN_EGG;
            case PUPPET_MASTER -> Material.CARVED_PUMPKIN;
            case POWERFUL_WOLF_MOTHER -> Material.RED_DYE;
        };
    }
    public static String name(RoleId role) {
        return switch (role.name()) {
            case "WOLF", "WEREWOLF" -> "Loup-Garou";
            case "SEER" -> "Voyante";
            case "WITCH" -> "Sorcière";
            case "GUARD", "GUARDIAN" -> "Salvateur";
            case "HUNTER" -> "Chasseur";
            case "CUPID" -> "Cupidon";
            case "RAVEN" -> "Corbeau";
            case "WHITE_WOLF" -> "Loup-Garou Blanc";
            case "JESTER", "FOOL" -> "Bouffon";
            case "GYPSY" -> "Gitane";
            case "ELDER" -> "Ancien";
            case "IDIOT" -> "Idiot du Village";
            case "SCAPEGOAT" -> "Bouc Émissaire";
            default -> "Villageois";
        };
    }
    public static String description(RoleId role) {
        return switch (role.name()) {
            case "WOLF", "WEREWOLF" -> "Votez avec la meute la nuit. Éliminez le Village.";
            case "SEER" -> "La nuit, découvrez secrètement le rôle d'une personne.";
            case "WITCH" -> "Une potion de vie et une de mort pour toute la partie.";
            case "GUARD", "GUARDIAN" -> "Protégez une personne. Changez de cible chaque nuit.";
            case "HUNTER" -> "À votre mort, choisissez une dernière cible.";
            case "CUPID" -> "La première nuit, liez deux personnes par l'amour.";
            case "RAVEN" -> "Votre cible recevra deux voix au prochain vote.";
            case "WHITE_WOLF" -> "Gagnez seul. Attaquez un Loup les nuits paires.";
            case "JESTER", "FOOL" -> "Faites-vous exécuter par le vote du Village.";
            case "ELDER" -> "Résistez à une attaque de Loup. Votre condamnation retire les pouvoirs du Village.";
            case "IDIOT" -> "Un premier verdict vous révèle et vous prive du vote. Le suivant vous tue.";
            case "SCAPEGOAT" -> "Une égalité vous condamne. Désignez les électeurs de la prochaine journée.";
            case "GYPSY" -> "La nuit, choisissez une question puis désignez un Spirite vivant. À l’aube, le premier mort peut consentir à transmettre une réponse exacte, que le Spirite publie facultativement.";
            default -> "Discutez, observez et éliminez les Loups par le vote.";
        };
    }
}
