package fr.marcy.nocturne.presentation;

import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;

/** Upgrade only shipped RC2 captions, preserving administrator translations. */
final class PanoramaMessages {
    private static final Map<String, String> PREVIOUS = Map.of(
            "landmark-subtitle", "Explorez le village avant la partie.",
            "moon.subtitle", "Le village se rassemble sous la lune de cuivre.",
            "cathedral.subtitle", "Les cloches dominent le Val.",
            "crypt.subtitle", "Un second chemin se perd dans la pierre.",
            "rampart.subtitle", "Les tours veillent sur les poternes du sud.",
            "mill.subtitle", "Le chemin des champs mène au village.",
            "council.subtitle", "Vingt-quatre places se font face dans les champs.",
            "market.subtitle", "Les étals bordent la rue de la tour.",
            "stands.subtitle", "Le conseil se tient au pied du chemin sud.");

    private PanoramaMessages() {}

    static void upgrade(YamlConfiguration messages, YamlConfiguration defaults) {
        PREVIOUS.forEach((suffix, previous) -> {
            String key = "panorama." + suffix;
            if (("<gray>" + previous + "</gray>").equals(messages.getString(key))) {
                messages.set(key, defaults.getString(key));
            }
        });
    }
}
