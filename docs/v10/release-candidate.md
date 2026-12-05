# Nocturne 1.0.0-rc.1 — rapport candidat

**Candidat compilé et jouable sur son périmètre activé, destiné à l’essai personnel.** Le code de production est au commit `68b6465a79fd4e46f4431ba7bf08bac8e07bbf83`, branche `codex/nocturne-v10`. Les commits `fb16fda703c363e53659ea1876f0f54a6c0bc0af` puis `1ff90bab04c8cbacad0f208c01854aef905c0c71` ajoutent respectivement 62 et 6 cas de test, sans modifier le JAR ; les commits documentaires ultérieurs ne le changent pas non plus. La publication autorisée utilise uniquement la branche de travail, le tag `v1.0.0-rc.1` et une GitHub Pre-release. Aucune fusion dans `main` ni version stable `1.0.0` avant validation personnelle. Les branches, worktrees et l’historique Git sont conservés.

Le mode Classique V9.1 reste séparé du profil Thiercelieux et du module Village optionnel. Le [suivi fonctionnel](implementation-status.md) décrit les rôles et modules disponibles. Aucun travail sur l’intelligence des bots n’a été réalisé : les clients de recette sont des clients techniques à décisions fixes.

## Installation pour l’essai

La [Pre-release GitHub](https://github.com/Marcy-TTV/Nocturne/releases/tag/v1.0.0-rc.1) fournit l’[archive ZIP](https://github.com/Marcy-TTV/Nocturne/releases/download/v1.0.0-rc.1/Nocturne-1.0.0-rc.1.zip), le JAR final, le pack, une fiche de démarrage, un manifeste et les empreintes. Le lot local reste dans `build/releases/Nocturne-1.0.0-rc.1/`, ignoré par Git. La carte propriétaire et les données de joueurs ne sont pas incluses. Utiliser **Java 25, Paper 26.3 build 242, client officiel Minecraft Java 26.3**, avec une copie autorisée de la carte existante.

La carte **Epic Medieval Village**, de **Lemon-Fox, cocofox3, Splekh, Mikki4000 et Monraelis12**, interdit la remise en ligne ; aucune sauvegarde ni adaptation de la carte n’est jointe. Voir la [publication originale](https://www.planetminecraft.com/project/epic-medieval-village--download--3465028/) et les [droits déjà consignés](../v9/epic-medieval-village.md#carte-et-droits). Le pack contient les créations originales [documentées ici](../../resource-pack/README.md). Les livrets officiels, journaux bruts, configurations privées et données joueurs sont exclus de la livraison.

SHA-256 de l’archive de livraison : `68AFA6FF5375AE29157F4142597850AD6E59B982CF1907B6F62C35B6384FE51A`. Ses cinq entrées utilisent des séparateurs `/` et leurs empreintes sont identiques aux fichiers du lot ; `SHA256SUMS.txt` donne les empreintes individuelles. Taille de l’archive : 2 766 606 octets.

Suivre le [guide d’essai personnel](player-test.md) pour sélectionner Classique/Thiercelieux et Village depuis le lobby, ajuster la composition et jouer entre amis. Les règles et durées, la composition paginée et l’Almanach restent accessibles dans les menus existants.

| Artefact | Emplacement canonique | SHA-256 |
|---|---|---|
| Plugin, version interne `1.0.0-rc.1` | [JAR gelé](https://github.com/Marcy-TTV/Nocturne/releases/download/v1.0.0-rc.1/Nocturne-1.0.0-rc.1.jar) | `0EF00F2D918B7C481AE0FAB0A6837BD0CEC6FF5DED79F5AFA9065BC2C6814256` |
| Pack conservé | [Nocturne-resource-pack.zip](https://github.com/Marcy-TTV/Nocturne/releases/download/v1.0.0-rc.1/Nocturne-resource-pack.zip) | `0F9EA08B6B622E5A0B9201DF3E01B655B769AF4492C20241FB59B6CFD83E504F` |

Le nom historique de sortie Gradle reste `build/libs/Nocturne-1.0.0-dev.jar` pour les lanceurs locaux ; `plugin.yml` porte le numéro RC. Utiliser le JAR gelé ci-dessus ou sa copie identique dans le lot de livraison. L’ancienne copie non hashée `build/paper-v10/candidates/Nocturne-1.0.0-rc.1.jar` est un candidat antérieur.

## Build et non-régression

- **Build final réussi**, `build/v10-rc1-last-contracts-build.log` : `build engineTest`, hors ligne, Gradle 9.8.2 et JBR 25. Les rapports XML finaux attestent **820 tests plugin** dans 80 suites et **607 tests moteur** dans 45 suites, **zéro échec, erreur ou test ignoré**. Les horodatages UTC de début des suites s’étendent de `2026-12-05T23:17:33.164Z` à `23:17:38.929Z` pour le plugin, de `23:17:41.578Z` à `23:17:45.968Z` pour le moteur. Les suites des deux tâches se recouvrent ; leur somme ne représente pas autant de scénarios distincts. SHA-256 du journal : `46BF948BE74489573222BB93021E46496437519096A8B7AE5C3E450165D1F356`.
- **62 cas ajoutés et réussis** : 37 suppressions, 7 actions entre amoureux, 6 audiences et charges, 6 chaînes de victoire et 6 reconnexions. Le ciblage corrigé `build/v10-rc1-critical-completion-targeted-fixed.log` puis le build complet les revalident. Le premier ciblage avait exposé un drain prématuré d’événements dans la fixture Colosse ; seule la fixture a été corrigée. Le JAR et le pack gardent leurs empreintes.
- **Six derniers cas contractuels réussis** : quatre parties légales réduites à de petits cercles Renard/Ours ; refus de prise par la Servante d’un Idiot révélé lors d’un verdict antérieur ; rejeu à graine et sièges constants avec ordre des cartes inversé, comparant survivants, ressources, destinataires et résultat. Ciblage `build/v10-rc1-last-contracts-targeted.log` : 6/6 ; les six passent aussi dans le build final. Aucune production modifiée.
- **Node : dépendances verrouillées restaurées, 10/10 tests réussis**, sans changement du manifeste ni du lockfile. Aucune nouvelle installation ou campagne répétée après ce résultat.
- **Dernière correction discriminante** : le Barbier ne peut plus raser son amoureux ; un ancien choix direct est refusé sans consommer la charge, puis une cible légale reste possible. Le test rouge préalable est conservé dans `build/v10-rc1-barber-before.log`, le ciblage corrigé dans `build/v10-rc1-barber-verdict.log` et le résultat dans le build final.
- La matrice verdicts **Capitaine/Bouc/ordre : huit configurations** et l’acquisition **Servante/Capitaine : deux configurations** sont incluses dans le build final. La charge publique n’est pas copiée ; la succession appartient à son détenteur original et ne se produit qu’une fois.

Les avertissements existants de compilation et de dépréciation Gradle n’empêchent pas le build. Aucun nouveau contrôle large n’est relancé pour les seuls changements documentaires de clôture.

## Recettes Paper et provenance

Les preuves sont figées dans `build/paper-v10/`, ignoré par Git. Chaque manifeste `candidate-*.json` donne le JAR exact, Paper, le pack et la sonde ; chaque `result-*.log` conserve l’issue du lanceur. Paper utilisé : SHA-256 `FC704A4510A2744BAB90A6770336B202038E60333E37F24AF8027EE948935D20` ; pack SHA-1 `F252B25DAF9D35D2CA2234189A87299876F67D64`.

| Parcours acquis | Candidat | Preuves sous `build/paper-v10/` |
|---|---|---|
| Classique, 6 puis 24 clients, retour lobby | F93B | `acceptance/candidate-20261205T215052549Z.json`, `result-20261205T215052549Z.log` |
| Variantes Classique | F93B | `variants/candidate-20261205T215547506Z.json`, `result-20261205T215547506Z.log` |
| Reconnexion et restauration | F93B | `reconnect/candidate-20261205T215935103Z.json`, `result-20261205T215935103Z.log` |
| Parcours UX | F93B | `ux/candidate-20261205T220013446Z.json`, `result-20261205T220013446Z.log` |
| Menus Composition/Almanach, profils, pagination et filtre Village | B23A | `ux/candidate-20261205T220505425Z.json`, `result-20261205T220505425Z.log` |
| Deux parties Thiercelieux puis Village, 24 clients + observateur | B23A | `official/candidate-20261205T221244672Z.json`, `result-20261205T221244672Z.log`, `evidence-20261205T221244672Z.md` |
| Version RC1 et Barbier/amoureux, 24 clients + observateur | 0EF0 final | `official/candidate-20261205T222443304Z.json`, `result-20261205T222443304Z.log`, `evidence-20261205T222443304Z.md` |
| Feu/poison/meute, blocs, filtres, relogement et décompte Corbeau : assertions acquises avant échec de fixture | 0EF0 final | `official/candidate-20261205T224940725Z.json`, `result-20261205T224940725Z.log`, `evidence-20261205T224940725Z.md` |
| Grâce, Servante et récupération après crash réel, 24 clients + observateur | 0EF0 final | `official/candidate-20261205T225732928Z.json`, `result-20261205T225732928Z.log`, `evidence-20261205T225732928Z.md` |
| Marche normale, voisinage logique et relogement, 24 clients + observateur | 0EF0 final | `official/candidate-20261205T232541953Z.json`, `result-20261205T232541953Z.log`, `evidence-20261205T232541953Z.md` |

F93B désigne `F93B1A917110A2345E2765036590FE39EAC6A296C3C62EF79731FF439807C397` ; B23A désigne `B23AA09028F7ABAA1DFA1F53D9F51E0AE6A4C7283996C5063E3D4B9EB3079FEF`. Ces preuves ne sont pas attribuées au JAR final : leurs parcours ne contiennent pas le Barbier et la correction ultérieure de `SHAVE` ne les affecte pas. Le build final revalide les autres tests.

Les deux parties officielles se terminent chacune par une **victoire naturelle du Village après six nuits et un retour au lobby**, avec 24 clients techniques et un observateur. Village comprend 14 bâtiments et les actions confession, enseignement, Corbeau, incendie/restauration ; six clics réseau Renard/Corbeau sont acceptés. Marqueur final : `V10_OFFICIAL_PROTOCOL_PASSED paper_exit=0 profiles=2 clients=24 observer=1 clicks=6`. Les corrections de recette concernent le banc (encodage, ouverture des menus, décisions posthumes), sans contournement de défaut production.

La sonde Barbier sur **0EF0** réussit : version réelle `1.0.0-rc.1`, amoureux absent du menu reçu par le client, ancien choix interdit refusé sans consommation, trois clics réseau vers le Loup légal, mort correcte et charge consommée, Barbier et amoureux vivants. Retour au lobby et arrêt propre : `V10_BARBER_PROTOCOL_PASSED paper_exit=0 clients=24 observer=1 clicks=3 lover_filtered=true forbidden_preserves_charge=true legal_shave=true`.

La recette ciblée suivante établit, sur **0EF0 avec 24 clients + observateur**, deux rondes feu/poison/meute, un seul décès par victime, la charge de poison, l’annulation de la dévoration et la riposte du Pyromane. **2 890 positions de blocs restent identiques**, sans événement d’incendie ou d’explosion. Le déplacement physique exercé dans la tolérance du siège ne change pas le trio logique. Douze contrôles de paquets vérifient les filtres des cibles vagabondes ; le relogement par clic réseau revalide l’offre et met à jour profession et voisinage. La marque du Corbeau donne zéro voix sur un bâtiment brûlé, deux sur son nouvel occupant après relogement, sans bulletin réel ni électeur fictif. Cette tentative conserve son **code banc 1** : une assertion Servante confondait le champ public de phase `turn=SEER` avec une révélation de carte `role=SEER`. Elle ne prouve aucun crash ni redémarrage.

La reprise `225732928Z` commence au verdict, sans rejouer les rondes acquises. **Six clics réseau** valident la demande de grâce et son accord avant décès/révélation/Servante, puis l’acquisition aveugle de la Servante : menus sans nom de carte, événement d’acquisition privé, mort publique `DEVOTED_SERVANT`, aucun champ public `role=SEER`, ancien jeton refusé. Un **SIGKILL réel de l’enfant Paper pendant la nuit**, puis un redémarrage de la même instance et la reconnexion des 24 joueurs, établissent la restauration des inventaires, modes, expérience et vitesse ; les captures durables sont effacées, `managed=false`, le roster est vide et aucune nuit n’est reprise. Marqueurs `V10_TARGET_PROTOCOL_PASSED` puis `V10_RECIPE_PASSED`, sortie finale 0. Le JAR est rehashé identique ; port 25615 libre et aucun processus de recette actif. L’échec initial reste expliqué et conservé ; seule sa fixture a changé.

La dernière sonde `232541953Z` complète **INT-026** sur le même JAR : après deux morts, trois événements de marche sans téléportation sont acceptés pendant la discussion libre ; la distance `0,4242640687` dépasse la tolérance du siège (`0,35`). Les voisins et trios des 22 survivants restent identiques. Deux clics réseau valident ensuite un relogement réglementaire : les voisins logiques changent, le Renard passe de positif à négatif et l’Ours de grognement à silence, sans décès lors de la seconde nuit. Marqueur `V10_TARGET_PROTOCOL_PASSED scope=INT-026`, arrêt Paper code 0. La tentative préalable `232007124Z`, rejetée pour plusieurs positions envoyées dans un même tick par le banc, reste conservée ; la correction ne concerne que son protocole.

Ces recettes ne prouvent pas le rendu visuel/sonore du client officiel, D06 ou l’intégralité des 52 interactions. Les horloges accélérées et décisions fixes constituent une recette déterministe locale, sans mesure de charge réseau distante.

## Interactions et fonctionnalités verrouillées

Le [registre des 52 interactions critiques](critical-interaction-execution.md) relie les obligations aux assertions réellement exécutées : **44 acquises au périmètre décrit, sept partielles et une bloquée**. Toutes les méthodes de preuve actuelles sont incluses dans le build final ; les sept contrats partiels restent INT-018/019/021/039 (modules verrouillés), INT-045 (D06 humain), INT-050/051 (couverture transversale R01–R36). INT-040 reste bloqué par les cartes Spiritisme manquantes. Les contrats de crash/restauration, FX-08 et FX-15 sont acquis sans épuiser cette couverture transversale. **Aucune affirmation « 52/52 réussis » n’est faite.**

- **Petite Fille :** prototype physique et tests présents, distribution normale verrouillée jusqu’à la recette humaine D06. Les clients techniques ne peuvent pas établir la qualité de l’aperçu optique.
- **Gitane/Spiritisme :** les trois livrets officiels fournis ont été consultés uniquement pour les informations manquantes. Aucune des vingt questions des cinq cartes n’y figure ; fonctionnalité verrouillée, sans question inventée.
- **Garde Champêtre/Événements :** règles de nomination et de succession établies, cinq événements documentés, modèle isolé couvert par 13 tests ; **non raccordé aux parties**. Catalogue incomplet et croisements non établis : module indisponible. Les preuves isolées ne valent pas intégration.
- **Carte, audio et cinématiques :** préservés ; l’examen humain avec puis sans pack, les points de vue privés et une partie Classique de contrôle restent dans la recette personnelle.

Les [sources officielles et leurs empreintes](sources.md#complément-ciblé-du-5-décembre-2026--spiritisme-et-garde-champêtre) conservent les acquis et les informations absentes. Aucune nouvelle recherche générale n’est nécessaire à la reprise.

## Audit Cloudflare

Le [skill Cloudflare security-audit](https://github.com/cloudflare/security-audit-skill) a été chargé et appliqué. Le run extérieur est clos en **`incomplete`, reconnaissance seule** :

- Pièces conservées localement, hors dépôt et hors assets publics : `REPORT.md`, `FINDINGS-DETAIL.md`, `NEEDS-VALIDATION.md` et `validator-results.json`. Le présent résumé public expose leurs limites ; les journaux de travail ne sont pas distribués.
- **Deux validateurs code 1 avant lecture JSON** : `OS no-follow and nonblocking input protection is unavailable`. Leurs protections n’ont pas été modifiées ou contournées. WSL n’est pas installé.
- Le sandbox OS requis ne garantit ici ni l’isolation réseau, ni l’environnement minimal, ni les sources/outils en lecture seule et écritures bornées au scratch, ni les limites de ressources et la promotion résistante aux courses. **Aucun code cible n’a été exécuté au titre de cet audit.** Les tests produit antérieurs restent des preuves distinctes.
- Quatre reconnaissances ont préparé le plan ; **25 unités différées, aucune couverture sécurité revendiquée, aucun finding établi**. Chasse, critiques et vérifications indépendantes n’ont pas commencé. Un registre vide ne prouve pas l’absence de vulnérabilité.

Instruction explicite du [SKILL.md, Universal execution safety](https://github.com/cloudflare/security-audit-skill/blob/main/SKILL.md#universal-execution-safety) : “If every control cannot be enforced, do not execute target code: report the missing sandbox capability as a needs-validation blocker and give a safe validation plan.” Sa règle terminale permet un run explicitement incomplet. La reprise requiert un hôte compatible : conserver le run existant, vérifier le seul diff depuis `68b6465`, exécuter les validateurs inchangés et corriger leurs éventuelles erreurs de données avant affectation ; fournir un sandbox conforme pour toute validation dynamique. **Ne pas refaire la reconnaissance.**

## Conditions restantes avant 1.0.0

Le propriétaire essaie ce RC avec le [guide personnel](player-test.md). Ses observations, les obligations partielles du registre et l’audit conforme restent à acquérir. Les fonctionnalités sans textes exacts restent verrouillées conformément à son instruction. Le candidat ne doit pas être présenté comme une V10 intégralement validée. **Aucune fusion dans `main` avant son essai ; aucun passage à `1.0.0` sans sa validation.**
