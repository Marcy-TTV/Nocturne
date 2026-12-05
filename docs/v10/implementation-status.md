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
| Lot 2 : cercle et voisinage | Implémenté et testé ; recette Paper en attente | Villageois-Villageois, Deux Sœurs, Trois Frères, Renard, Montreur d’Ours et Chevalier à l’Épée Rouillée ; cercle logique immuable, secrets des morts différés conservés jusqu’à l’aube. 18 scénarios moteur et 14 tests du cercle. |
| Lot 3 : cartes et transformations | Implémenté et testé ; recette Paper en attente | Voleur, Comédien, Enfant Sauvage, Chien-Loup, Infect et Servante ; état des cartes distinct du camp actif, réserves, héritages et choix obligatoires suspendus/repris. |
| Lots 4 et 5 : victoires et édition 25 ans | Implémentés et testés ; recette Paper en attente | Ange, Sectaire, Flûte, Grand-Loup, Juge, Colosse, Singe, Marionnettiste et Mère ; finales et statistiques individuelles raccordées. |
| Module Village | Raccord moteur/configuration/GUI implémenté et testé ; recette Paper en cours | Logements et métiers publics, grâce avant révélation, confession, rasage, exclusion, relogement, incendie logique et Corbeau sur bâtiment ; 17 scénarios d’intégration. |
| Petite Fille | Adaptateur et tests en place, distribution verrouillée | Espionnage physique et découverte autoritaire ; preuve humaine sur client officiel D06 encore requise. |
| Gitane / Spiritisme | Bloqué par les cinq textes exacts non vérifiés | Aucun événement inventé, rôle non distribuable. |
| Livraison complète | À venir | `build`, Node, 52 interactions, Paper jusqu’à 24 clients, client officiel, JAR, pack, lanceurs et rapport requis. |

Contrôles effectués le 5 décembre 2026 avec JBR 25 et Gradle 9.8.2 hors ligne : `build engineTest`, code 0, 279 tests du plugin et 183 tests moteur, aucun échec, erreur ou test ignoré. Les cinq régressions GUI couvrent les dernières corrections de profil. Les dépendances Node verrouillées ont été restaurées sans modification du manifeste ni du lockfile ; 10/10 tests passent. Les anciens contrats de tests incompatibles avec les profils ont été corrigés ; le Corbeau officiel reste bloqué jusqu’au module bâtiments. Les essais Paper et client officiel restent à effectuer.

Artefacts de ce premier lot : JAR SHA-256 `796BC349D17D6ED61CFC07E1462DA26A5DA97B52DCD15F41707FE2CF1383412E` ; pack SHA-256 `0F9EA08B6B622E5A0B9201DF3E01B655B769AF4492C20241FB59B6CFD83E504F`. Le pack, la carte, l’audio et les cinématiques ne sont pas modifiés par ce lot. Ce candidat intermédiaire ne constitue pas la livraison V10 complète.

Validation complète du lot 2 le 5 décembre 2026 : build engineTest, code 0 ; 333 tests plugin et 217 tests moteur, aucun échec/erreur/ignoré. Ce build inclut les 12 tests Participant de préparation du lot 3, gardés hors commit lot 2. Les corrections runtime couvrent reconnexion, siège, visibilité et canaux de chat des morts cachés. Le pack conserve son empreinte du lot 1. Recettes Paper et audit Cloudflare encore non exécutés.

Validation intermédiaire des lots 3 à 5 le 5 décembre 2026 : `build engineTest`, code 0 ; **658 tests plugin et 469 tests moteur**, aucun échec/erreur/ignoré. Journal : `build/v10-lots345-final.log`. Le sous-ensemble moteur exclut les tests Paper du contrôleur, toujours exécutés par la tâche plugin normale. Les quatre corrections ciblées (héritage de fratrie Servante, fixture Ours infecté, invariant Classique, choix obligatoire Bouc D08) passent aussi séparément (`build/v10-four-fixes-retest.log`). JAR SHA-256 : `A18FB5139570576C739D3250B496ACBB7BCA43679040E866AC7826FC7D7CE0B7`.

La matrice `critical-interaction-execution.md` conserve les 52 obligations et distingue tests isolés, preuves d’intégration manquantes et validation humaine. Les dépendances Node sont rétablies, tests 10/10 déjà acquis. Les recettes Paper V10 ne sont pas encore exécutées. Aucun outil Cloudflare `security-audit` n’est disponible dans l’environnement vérifié ; aucun résultat d’audit revendiqué. Ce candidat intermédiaire n’est pas la livraison V10 complète.

Validation du raccord Village le 5 décembre 2026 : `build engineTest` réussi dans `build/v10-village-build-final.log`, **713 tests plugin et 505 tests moteur**, zéro échec, erreur ou test ignoré. Les huit compléments critiques incluent le Chasseur empoisonné après neutralisation par la Mère ; le retest dédié est vert. Le JAR gelé pour les recettes Paper porte le SHA-256 `F93B1A917110A2345E2765036590FE39EAC6A296C3C62EF79731FF439807C397`. Le pack conserve `0F9EA08B6B622E5A0B9201DF3E01B655B769AF4492C20241FB59B6CFD83E504F`. Ce résultat inclut les vrais raccords de partie et de menus ; il ne remplace pas les recettes Paper en cours, D06 ni les textes Spiritisme manquants.
