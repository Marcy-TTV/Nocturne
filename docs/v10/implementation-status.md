# Nocturne 1.0.0 — périmètre stable

Le suivi ultérieur de la branche de finalisation 1.0.1 est consigné dans l’[addendum de finalisation](finalization-1.0.1.md). Les variantes Nocturne y raccordent Gitane/Spiritisme et Garde/Événements avec des contenus originaux autorisés. Les verrous décrits ci-dessous concernent la version stable 1.0.0 ; ils ne décrivent pas cette branche de développement.

La première version stable clôt le développement initial sur le périmètre activé de RC3, validé indépendamment au commit `a961899`. Publication et intégration dans main autorisées par le propriétaire le 7 décembre 2026. Les [notes de version](../releases/1.0.0.md) décrivent la livraison actuelle, les contrôles de publication et les limites. Le [rapport RC3](rc3-targeted-validation.md) complète les preuves historiques ci-dessous.

Les verrous Petite Fille, Gitane/Spiritisme et Garde/Événements restent en place. Expérience collective humaine et audit de sécurité non entièrement validés ; Cloudflare reporté.

---

## Archive — état de livraison 1.0.0-rc.1

Le développement V10 autorisé le 5 décembre 2026 porte désormais le numéro **1.0.0-rc.1**. Le candidat est compilé et jouable sur son périmètre activé ; les verrous et preuves manquantes ci-dessous restent explicites. La [Pre-release GitHub](https://github.com/Marcy-TTV/Nocturne/releases/tag/v1.0.0-rc.1) est autorisée ; **1.0.0** et la fusion dans `main` attendent la validation personnelle du propriétaire. La branche reste `codex/nocturne-v10` et les worktrees et l’historique sont conservés.

Les huit arbitrages D01–D08 de la révision 3 sont approuvés. D05 refuse uniquement les compositions dont la victoire demeure indéterminée ; D06 exige une vraie recette humaine de l’espionnage ; D07 préserve la carte et interdit d’inventer les textes manquants ; D08 suspend les décisions obligatoires expirées sans choisir à la place du joueur.

## Disponibilités

| Périmètre | État du candidat |
|---|---|
| Classique V9.1 | Conservé avec ses dix rôles, son Bouffon, ses règles et ses compositions séparées. |
| Thiercelieux | Ancien, Idiot, Bouc, cercle, fratries, Renard, Ours, Chevalier, transformations, acquisitions, rôles solitaires et édition 25 ans raccordés au moteur et aux menus. |
| Village | Logements et métiers publics, grâce avant révélation, confession, rasage, exclusion, relogement, incendie logique et Corbeau sur bâtiment raccordés. Aucun changement de blocs de la carte. |
| GUI | Profil et Village sélectionnés au lobby ; Composition paginée ; Almanach filtré et paginé ; confirmations et jetons revalidés. |
| Petite Fille | Adaptateur physique et tests présents ; distribution normale verrouillée jusqu’à la preuve humaine D06 sur client officiel. |
| Gitane / Spiritisme | Verrouillés. Les trois livrets officiels précisent le fonctionnement mais ne fournissent aucune des vingt questions des cinq cartes. Aucun contenu inventé. |
| Garde Champêtre / Événements | Modèle des fonctions publiques testé isolément, **non raccordé aux parties**. Cinq événements sont documentés, pas le catalogue complet ni leurs croisements ; le module reste indisponible. |

Le [complément des sources officielles](sources.md#complément-ciblé-du-5-décembre-2026--spiritisme-et-garde-champêtre) consigne les règles retrouvées et leurs limites. Les variantes à critères humains et les questions manquantes ne sont pas remplacées arbitrairement.

## Validation acquise

- **Build final du code de production `68b6465`, compléments de tests `fb16fda` et `1ff90ba`** : `build/v10-rc1-last-contracts-build.log`, `build engineTest` hors ligne, code 0 ; **820 tests plugin et 607 tests moteur**, aucun échec, erreur ou test ignoré. Suites recouvrantes. JBR 25, Gradle 9.8.2, Paper API 26.3 build 242.
- **62 nouveaux cas réussis** : suppression de pouvoirs copiés et réactions en attente, actions entre amoureux, charges et audiences des nouveautés, chaînes de victoire et reconnexions. Les assertions et limites restent détaillées dans le registre ; aucune production ni aucun asset modifié par ce complément.
- **Six derniers cas réussis** : petits cercles Renard/Ours dans quatre parties légales, Servante face à l’Idiot déjà révélé, rejeu déterministe à sièges constants et ordre des cartes inversé. Ciblage 6/6 puis build final acquis ; survivants, ressources, audiences et résultat comparés.
- Dernier défaut reproduit puis corrigé : le Barbier ne peut plus viser son amoureux ; le refus ne consomme pas la charge, une cible légale reste possible. Les huit configurations Capitaine/Bouc/ordre et les deux successions Capitaine/Servante passent aussi.
- **Node restauré, 10/10 tests acquis**, sans changement du manifeste ni du lockfile. Aucun travail sur l’intelligence des bots.
- **Paper Classique 6 et 24 clients, variantes, reconnexion, UX** réussis sur le candidat F93B. **Menus RC1** et **deux parties complètes Thiercelieux/Village à 24 clients techniques plus un observateur** réussis sur B23A : victoires naturelles, retour au lobby, six clics réseau Renard/Corbeau. Les empreintes et journaux sont conservés dans le [rapport candidat](release-candidate.md).
- La correction ultérieure de `SHAVE` n’affecte pas ces parcours, qui ne contiennent pas le Barbier. La sonde ciblée sur le JAR final **0EF0** réussit avec 24 clients + observateur : version rc.1, amoureux absent du menu, choix interdit sans dépense puis rasage légal par trois clics réseau ; retour lobby et arrêt code 0. Preuve : `official/evidence-20261205T222443304Z.md`.
- **Compléments Paper sur 0EF0, 24 clients + observateur** : feu/poison/meute et riposte sans double mort, 2 890 blocs inchangés, douze filtres de cibles réseau, relogement revalidé, marque Corbeau et deux voix sans électeur fictif. La première tentative conserve son échec de fixture (confusion entre phase publique et carte révélée), sans l’attribuer au produit. La reprise limitée au verdict valide grâce avant Servante, acquisition privée, six clics réels, puis arrêt brutal réel et redémarrage : inventaires/modes/expérience/vitesse des 24 restaurés, captures durables effacées, lobby vide, aucune reprise de nuit, code final 0. Preuves `official/evidence-20261205T224940725Z.md` et `official/evidence-20261205T225732928Z.md` ; aucun code de production modifié ni campagne acquise rejouée.
- **INT-026 acquis sur Paper 0EF0** : trois déplacements normaux acceptés pendant le débat libre, distance 0,424 supérieure à la tolérance du siège, sans téléportation ni changement des voisins/trios des 22 survivants ; deux clics de relogement changent ensuite le voisinage logique et les résultats Renard/Ours, sans nouveau mort. Preuve `official/evidence-20261205T232541953Z.md`, arrêt Paper code 0. La tentative préalable échouée pour plusieurs positions par tick du banc reste conservée ; aucun code de production modifié.
- Le [registre des 52 interactions](critical-interaction-execution.md) rattache chaque obligation aux assertions exécutées : **44 acquises au périmètre décrit, sept partielles, une bloquée**. Les modules verrouillés, D06 humain et la couverture transversale R01–R36 des reconnexions/pauses restent explicités. **Le nombre total de tests ne vaut pas validation intégrale des 52 obligations.**

## Artefacts et limites

Le JAR final gelé est `build/paper-v10/candidates/Nocturne-0EF00F2D918B7C481AE0FAB0A6837BD0CEC6FF5DED79F5AFA9065BC2C6814256.jar`, version interne **1.0.0-rc.1**. Le nom historique de sortie Gradle reste `build/libs/Nocturne-1.0.0-dev.jar` pour les lanceurs locaux. Ne pas utiliser l’ancienne copie non hashée des candidats.

Le pack conserve le SHA-256 `0F9EA08B6B622E5A0B9201DF3E01B655B769AF4492C20241FB59B6CFD83E504F`. La carte, l’audio et les cinématiques sont préservés ; la recette protocolaire ne remplace pas l’examen visuel et sonore humain.

Le skill **Cloudflare security-audit** est présent et chargé. Le run extérieur, conservé localement et non publié, est clos en **`incomplete`**, reconnaissance seule : pas d’isolation OS dynamique conforme et deux validateurs code 1 avant lecture JSON, faute de protections no-follow et nonblocking sous Windows. 25 unités différées, aucune exécution cible au titre de cet audit, aucune couverture sécurité ni absence de vulnérabilité revendiquées. Le rapport candidat décrit les pièces et la reprise requise.

L’[essai personnel](player-test.md), la validation D06, les interactions encore partielles et la clôture conforme de l’audit restent à acquérir. Ces limites interdisent de présenter ce RC comme la version finale intégralement validée. La publication reste un candidat marqué Pre-release, sans fusion dans `main` ni version stable.
