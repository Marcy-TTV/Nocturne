# Nocturne 1.0.0-rc.1 — état de livraison

Le développement V10 autorisé le 5 décembre 2026 porte désormais le numéro **1.0.0-rc.1**. Le candidat est compilé et jouable sur son périmètre activé ; les verrous et preuves manquantes ci-dessous restent explicites. **1.0.0**, la fusion dans `main` et la publication attendent la validation personnelle du propriétaire. La branche reste `codex/nocturne-v10` et les worktrees et l’historique sont conservés.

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

- **Build final du code `68b6465`** : `build/v10-rc1-final-build.log`, `build engineTest` hors ligne, code 0 ; **752 tests plugin et 539 tests moteur**, aucun échec, erreur ou test ignoré. JBR 25, Gradle 9.8.2, Paper API 26.3 build 242.
- Dernier défaut reproduit puis corrigé : le Barbier ne peut plus viser son amoureux ; le refus ne consomme pas la charge, une cible légale reste possible. Les huit configurations Capitaine/Bouc/ordre et les deux successions Capitaine/Servante passent aussi.
- **Node restauré, 10/10 tests acquis**, sans changement du manifeste ni du lockfile. Aucun travail sur l’intelligence des bots.
- **Paper Classique 6 et 24 clients, variantes, reconnexion, UX** réussis sur le candidat F93B. **Menus RC1** et **deux parties complètes Thiercelieux/Village à 24 clients techniques plus un observateur** réussis sur B23A : victoires naturelles, retour au lobby, six clics réseau Renard/Corbeau. Les empreintes et journaux sont conservés dans le [rapport candidat](release-candidate.md).
- La correction ultérieure de `SHAVE` n’affecte pas ces parcours, qui ne contiennent pas le Barbier. La sonde ciblée sur le JAR final **0EF0** réussit avec 24 clients + observateur : version rc.1, amoureux absent du menu, choix interdit sans dépense puis rasage légal par trois clics réseau ; retour lobby et arrêt code 0. Preuve : `official/evidence-20261205T222443304Z.md`.
- Le [registre des 52 interactions](critical-interaction-execution.md) rattache chaque obligation aux assertions exécutées et conserve les cas partiels ou bloqués. **Le nombre total de tests ne vaut pas validation intégrale des 52 obligations.**

## Artefacts et limites

Le JAR final gelé est `build/paper-v10/candidates/Nocturne-0EF00F2D918B7C481AE0FAB0A6837BD0CEC6FF5DED79F5AFA9065BC2C6814256.jar`, version interne **1.0.0-rc.1**. Le nom historique de sortie Gradle reste `build/libs/Nocturne-1.0.0-dev.jar` pour les lanceurs locaux. Ne pas utiliser l’ancienne copie non hashée des candidats.

Le pack conserve le SHA-256 `0F9EA08B6B622E5A0B9201DF3E01B655B769AF4492C20241FB59B6CFD83E504F`. La carte, l’audio et les cinématiques sont préservés ; la recette protocolaire ne remplace pas l’examen visuel et sonore humain.

Le skill **Cloudflare security-audit** est présent et chargé. Le run extérieur `C:/Users/ahmed/security-audit-skill/Nocturne-main/run-1/` est clos en **`incomplete`**, reconnaissance seule : pas d’isolation OS dynamique conforme et deux validateurs code 1 avant lecture JSON, faute de protections no-follow et nonblocking sous Windows. 25 unités différées, aucune exécution cible au titre de cet audit, aucune couverture sécurité ni absence de vulnérabilité revendiquées. Le rapport candidat décrit les pièces et la reprise requise.

L’[essai personnel](player-test.md), la validation D06, les interactions encore partielles et la clôture conforme de l’audit restent à acquérir. Ces limites interdisent de présenter ce RC comme la version finale intégralement validée. Aucun push ni fusion n’est effectué.
