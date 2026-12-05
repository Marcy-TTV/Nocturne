# Suivi d’implémentation V10

Le 5 décembre 2026, le propriétaire a autorisé l’implémentation après examen du catalogue interactif, révision 3. Les recommandations D01 à D08 sont approuvées. Les fichiers de conception et leurs archives décrivent la proposition examinée ; ce suivi consigne l’autorisation et l’avancement réel.

Précisions qui prévalent sur les propositions archivées :

- D05 : résoudre progressivement les conflits de victoire ; refuser provisoirement uniquement les compositions dont le résultat demeure indéterminé.
- D06 : réaliser un véritable espionnage de la Petite Fille, avec possibilité de découverte, puis le vérifier dans Minecraft officiel.
- D07 : intégrer bâtiments, métiers et modules sans modifier la carte existante ; ne pas déclarer Spiritisme complet avant vérification de ses règles.
- D08 : borner les décisions obligatoires par des délais raisonnables et configurables. Aucun AFK ne doit bloquer indéfiniment la partie.

La branche de livraison est `codex/nocturne-v10`. Aucune fusion dans `main` avant l’essai personnel du propriétaire. Classique V9.1 et le Bouffon original restent préservés.

| Lot | État | Preuve |
|---|---|---|
| Socle des profils | Implémenté et testé ; recette Paper en attente | Sélecteur admin limité au prochain lobby ; distributions et compositions séparées. Classic garde ses dix rôles et JESTER ; le profil officiel n’accepte pas JESTER. |
| Ancien, Idiot, Bouc | Implémentés et testés ; recette Paper en attente | `engineTest` 183 tests réussis, dont les sept scénarios `OfficialCoreGameTest`; 0 échec/erreur/ignoré. |
| Catalogue des 27 identités ajoutées | Identifiants et fiches enregistrés ; non jouables tant que leur mécanique ne l’est pas | `RoleRegistry` sépare disponibilité de catalogue et disponibilité en partie ; attribution/configuration refusent tout rôle non implémenté. |
| Menus profilés | Code en place ; validation Paper/client en attente | Sélecteurs d’administration et Almanach filtrent par profil ; les grilles étendues sont paginées. Les outils de simulation restent Classic. |
| Lots 2 à 6 | À implémenter | Aucun nouveau personnage de ces lots n’est revendiqué jouable. |
| Livraison complète | À venir | `build`, Node, 52 interactions, Paper jusqu’à 24 clients, client officiel, JAR, pack, lanceurs et rapport requis. |

Contrôles effectués le 5 décembre 2026 avec JBR 25 et Gradle 9.8.2 hors ligne : `build engineTest`, code 0, 279 tests du plugin et 183 tests moteur, aucun échec, erreur ou test ignoré. Les cinq régressions GUI couvrent les dernières corrections de profil. Les dépendances Node verrouillées ont été restaurées sans modification du manifeste ni du lockfile ; 10/10 tests passent. Les anciens contrats de tests incompatibles avec les profils ont été corrigés ; le Corbeau officiel reste bloqué jusqu’au module bâtiments. Les essais Paper et client officiel restent à effectuer.

Artefacts de ce premier lot : JAR SHA-256 `796BC349D17D6ED61CFC07E1462DA26A5DA97B52DCD15F41707FE2CF1383412E` ; pack SHA-256 `0F9EA08B6B622E5A0B9201DF3E01B655B769AF4492C20241FB59B6CFD83E504F`. Le pack, la carte, l’audio et les cinématiques ne sont pas modifiés par ce lot. Ce candidat intermédiaire ne constitue pas la livraison V10 complète.
