# Architecture proposée du moteur V10

Statut : proposition, aucune implémentation. Audit statique effectué sur `dd895a04c460dfe69908a428813c6f01f610d7e4`, la V9.1 publiée. Les chemins et numéros de ligne ci-dessous désignent cette référence. Les capacités futures et les garanties à démontrer sont distinguées des observations du code. Aucun build, profilage ou test moteur nouveau n’a été exécuté pour cet audit documentaire.

## Ce que l’existant permet de conserver

Le moteur Java ne dépend pas de Bukkit. `GameSession` possède la session, une graine et un générateur pseudo-aléatoire ; Paper lui transmet les commandes et les ticks ([GameSession.java, L13](../../src/main/java/fr/marcy/nocturne/game/GameSession.java#L13)). `GameRules` est un instantané immuable des réglages. `ActionToken(sessionId, revision)` et la revalidation serveur empêchent un clic d’une ancienne phase d’appliquer une action actuelle ([submit, L257](../../src/main/java/fr/marcy/nocturne/game/GameSession.java#L257)). `VoteManager`, les intentions nocturnes, la file des décès, les événements adressés et les chroniques publiques constituent des points de réutilisation réels.

La V10 reste un seul plugin Paper 26.3 build 242, Java 25, Gradle 9.8.2, avec les dépendances et le wrapper existants. Pas de service distant, moteur de script, NMS, migration Folia, base de données, ECS ou moteur générique de règles. Aucun travail sur les stratégies des bots. Les clients automatisés servent exclusivement à conduire des actions techniques de recette.

## Limites constatées

| Zone existante | Observation vérifiable | Conséquence pour V10 |
|---|---|---|
| [RoleId, L4](../../src/main/java/fr/marcy/nocturne/role/RoleId.java#L4) | Dix identifiants, camp fixé dans l’enum ; `isWolf()` signifie camp de la carte. | Camp actuel, participation à la meute et condition personnelle de victoire ne peuvent pas être déduits d’un même booléen après une conversion. |
| [Participant, L8](../../src/main/java/fr/marcy/nocturne/player/Participant.java#L8) | Une seule carte mutable, deux potions, un amoureux ; pas d’historique de transformation ni de source d’effet. | Distinguer carte distribuée, identité active, pouvoirs copiés et état courant sans perdre le bilan. |
| [NightTurn](../../src/main/java/fr/marcy/nocturne/game/NightTurn.java) et [nextNightTurn, L424](../../src/main/java/fr/marcy/nocturne/game/GameSession.java#L424) | Sept appels, ordre défini par l’ordre de l’enum ; conditions particulières imbriquées. | Ajouter une carte modifie plusieurs branches ; les précédences de nouveaux pouvoirs doivent être explicites et validables. |
| [availableActions, L280](../../src/main/java/fr/marcy/nocturne/game/GameSession.java#L280), [eligibleTargets, L308](../../src/main/java/fr/marcy/nocturne/game/GameSession.java#L308) | Autorisations et ciblage s’appuient directement sur les rôles et appels existants. | Les pouvoirs temporaires, retirés ou copiés doivent réutiliser la même autorité que l’interface. |
| [NightActionResolver, L6](../../src/main/java/fr/marcy/nocturne/game/action/NightActionResolver.java#L6) | Cinq catégories d’intentions ; une `Map<UUID, DeathCause>` ne conserve qu’une cause par victime, poison écrit en dernier. | Un décès n’est pas dupliqué, mais on perd les causes concurrentes nécessaires aux immunités et déclencheurs futurs. |
| [drainDeaths, L627](../../src/main/java/fr/marcy/nocturne/game/GameSession.java#L627) | Décès, chagrin, tir et succession codés explicitement ; Chasseur exclu pour abandon. | Garder le mécanisme de file et généraliser seulement les réactions sourcées. Ne pas appeler récursivement chaque rôle. |
| [nextDeathPrompt, L641](../../src/main/java/fr/marcy/nocturne/game/GameSession.java#L641) | Victoire évaluée après les tirs et successions en attente. | Les nouvelles victoires se vérifient au moment exact de leur règle, pas toutes à un point unique. |
| [WinConditionEvaluator, L26](../../src/main/java/fr/marcy/nocturne/game/win/WinConditionEvaluator.java#L26) | Objectifs dérivés du rôle courant et des amoureux ; Village, Meute, Blanc, couple, impasse et succès individuel Bouffon. | Ajouter des objectifs concurrents sans effacer les succès déjà acquis ni gagner avant une chaîne obligatoire. |
| [GameEvent](../../src/main/java/fr/marcy/nocturne/game/GameEvent.java) et [GameController.flush, L595](../../src/main/java/fr/marcy/nocturne/game/GameController.java#L595) | `recipient == null` signifie public ; données sous forme de chaînes ; le contrôleur masque certains champs selon la configuration. | Préférer des charges déjà filtrées par destinataire, et des types explicites pour empêcher l’envoi accidentel d’une identité secrète. |
| [RoleAssignmentService, L21](../../src/main/java/fr/marcy/nocturne/role/RoleAssignmentService.java#L21) | Distribution somme exacte, uniques, un Loup normal requis, Village minimal et majorité initiale interdite. | Les lots liés, réserves de cartes, incompatibilités et menaces non lupines nécessitent des contraintes distinctes du simple total. |
| [StatsService, L135](../../src/main/java/fr/marcy/nocturne/persistence/StatsService.java#L135) | Statistiques attribuées au `participant.role()` final ; identifiants sérialisés par nom d’enum. | Conserver le sens des anciennes statistiques et proposer séparément l’historique initial/final des transformations. |
| [pause, L213](../../src/main/java/fr/marcy/nocturne/game/GameSession.java#L213), [disconnect, L184](../../src/main/java/fr/marcy/nocturne/game/GameSession.java#L184) | Pause et reconnexion à la même session en mémoire ; délai puis abandon. | Inclure les nouveaux effets dans l’état conservé, revalider toutes les actions au retour. |
| [NocturnePlugin, L107](../../src/main/java/fr/marcy/nocturne/bootstrap/NocturnePlugin.java#L107) | Un redémarrage après interruption recrée un lobby propre ; `SnapshotStore` protège l’état Minecraft, pas la nuit en cours. | Ne pas promettre une reprise durable de partie qui n’existe pas. Maintenir ce contrat pour V10 sauf accord séparé. |

Ces constats sont des limites d’extension, pas des régressions démontrées de la V9.1. Les choix historiques de victoire, de protection et de Chasseur restent inchangés dans le profil classique.

## Frontières proposées

`GameSession` reste la façade et l’unique écrivain de l’état. Les objets ci-dessous sont des responsabilités proposées, avec noms indicatifs ; ils ne justifient pas automatiquement autant de packages ou de services.

| Responsabilité | Contrat minimal |
|---|---|
| `RoleDefinition` / catalogue | Identifiant stable, nom propre à Nocturne, références officielles, contraintes de composition, capacités disponibles. Aucun état vivant ni API Paper. |
| `PlayerRoleState` | Carte distribuée, identité active, appartenance actuelle, accès à la meute, objectifs, ressources et effets actifs ; UUID du joueur indépendant de ses cartes. |
| `AbilityDefinition` | Éligibilité, cibles, fenêtres, coût, visibilité et production d’intentions. Implémentations Java explicites, sans langage de script. |
| `TurnSchedule` | Suite des fenêtres actives construite à partir du profil et des rôles présents ; précédences déclarées et contrôle des cycles. |
| `ResolutionContext` | Instantané d’entrée, intentions, effets, lots d’élimination et réactions en attente, tous détenus par la session. |
| `VictoryPolicy` | Évalue les objectifs aux points de contrôle permis et produit une proposition de résultat argumentée ; aucun effet Paper. |
| `PlayerView` / projection | État public et vue privée d’un destinataire, actions actuellement autorisées, connaissances apprises ; aucune référence au modèle mutable dans la GUI. |

Le premier découpage peut rester composé de records, enums, classes et interfaces de package. Un registre statique Java indexé par identifiant suffit. Il n’est pas nécessaire de découvrir des plugins de rôles à l’exécution.

```mermaid
flowchart LR
    Input[Commande humaine et token] --> Session[GameSession : autorité unique]
    Session --> Actions[Capacité et cibles autorisées]
    Actions --> Intentions[Intentions et coûts]
    Intentions --> Resolution[Résolution et réactions]
    Resolution --> State[État validé]
    State --> Victory[Contrôles de victoire]
    State --> Views[Projections publiques et privées]
    Views --> Paper[Contrôleur Paper et Journal V9.1]
    Victory --> Paper
```

Les règles proviennent du [catalogue et des sources](catalogue.md), les arbitrages détaillés de la matrice d’interactions. Un module ne décide pas seul d’une priorité différente de celle du profil de règles.

## État : carte, camp, pouvoir et connaissance

Ne pas remplacer toutes les propriétés par une carte de chaînes non typées. Ajouter des états typés lorsqu’un pouvoir les exige, puis factoriser les formes réellement partagées : compteur d’usage, relation entre joueurs, effet avec échéance, identité de remplacement. Les anciens identifiants restent stables ; un affichage traduit ne constitue jamais un identifiant de persistance.

Séparer explicitement :

- **Carte initiale** : sert à l’historique de distribution et à la compatibilité des statistiques.
- **Identité active** : peut changer selon une transformation officielle ; ne supprime pas l’histoire de la carte distribuée.
- **Appartenance et autorisations** : camp courant, droit de connaître la meute, droit de participer à sa décision et éventuel objectif indépendant. La conversion ne doit pas transformer implicitement tous ces axes.
- **Capacités** : permanentes, temporaires, épuisées, suspendues ou acquises. La perte d’un pouvoir n’efface pas forcément une relation ou une connaissance déjà obtenue : la fiche officielle détermine cette distinction.
- **Effets** : source, cible, type, portée, instant de début, échéance et règle de dissipation ; ils ne sont pas tous une immunité générale.
- **Connaissances** : ce qui a effectivement été appris et les destinataires autorisés. Une nouvelle vue ne recalcule pas rétroactivement un secret au bénéfice d’un ancien allié.
- **État vital et connexion** : vivant, éliminé, réaction posthume en attente, connecté. Être mort n’interdit pas universellement d’agir ; être déconnecté n’est pas un nouveau camp.

Une conversion actualise les droits et vues de l’instant, invalide les commandes concernées, puis envoie uniquement les informations prévues. Elle ne publie ni son existence ni sa cause aux autres joueurs sans règle explicite. Les relations amoureuses, objectifs indépendants et pouvoirs copiés doivent avoir leurs propres tests d’interaction.

## Résolution : ordre de présentation et ordre causal

L’ordre des appels n’est pas l’ordre arbitraire des dégâts. Le profil sélectionné fige les précédences issues de son édition ; le calendrier ne doit pas dépendre de l’ordre d’itération d’une `HashMap`. Chaque module déclare sa fenêtre, ses dépendances et ses déclencheurs. Un cycle de dépendances non résolu bloque la composition avant la partie, avec une explication exploitable.

Une fenêtre d’action suit ce contrat : instantané des données autorisées → commande validée et coût fixé selon sa règle → intention acceptée → clôture de la fenêtre → résolution → nouvel état → vue projetée. Les rôles qui observent une conséquence intermédiaire reçoivent une fenêtre après ce point précis ; un instantané unique de début de nuit serait insuffisant. Une mort annoncée seulement à l’aube ne doit pas interdire mécaniquement toutes les actions nocturnes déjà permises.

Proposition de déroulement interne, à spécialiser par règles sourcées :

1. Ouvrir les fenêtres initiales et transformations préalables prévues, puis établir les électeurs et cibles de la fenêtre courante.
2. Collecter les actions applicables avec leur identifiant, source, cibles et effets causaux. Une réponse de GUI ne vaut pas une résolution réussie.
3. Appliquer les remplacements, empêchements, protections et immunités propres à chaque effet, à l’instant prévu. Distinguer une attaque annulée, une victime sauvée et une transformation qui remplace une élimination.
4. Construire un lot d’éliminations sur un état cohérent. Conserver toutes les causes pertinentes, les protections consommées et les déclencheurs justifiés ; n’exécuter qu’une seule élimination par joueur.
5. Valider le lot simultané, puis traiter les réactions obligatoires et fenêtres posthumes dans l’ordre défini par le profil. Le lien de chagrin est un effet causal, pas un appel récursif libre.
6. Évaluer la victoire au point de contrôle prévu : acquisition immédiate, après verdict, après lot, après chaîne stable ou fin d’une phase. Une priorité globale « tous les indépendants avant tous les camps » n’est pas une règle officielle déduite.
7. Publier seulement les conséquences autorisées et préparer l’appel suivant. Les cinématiques existantes consomment ces événements validés ; elles ne prennent pas les décisions de règle.

Un ensemble de causes permet de répondre séparément à « meurt-il ? », « cette résistance est-elle consommée ? », « ce tir reste-t-il permis ? » et « quel motif est annoncé ? ». Le motif public peut être plus pauvre que la trace interne. Une cause principale d’affichage n’écrase pas les autres causes du moteur.

## Simultanéité, chaînes et terminaison

Chaque réaction reçoit un identifiant stable : occurrence de règle, source, cible et contexte de résolution. Le système mémorise les occurrences consommées pour ne pas déclencher deux tirs, doubler une mort ou attribuer deux fois une victoire individuelle. Les lots sont traités par file, sans récursion non bornée. La preuve de terminaison repose sur des ressources finies : chaque élimination retire un vivant, chaque réaction unique est consommée, chaque ressource limitée ne peut être utilisée deux fois. Un contrôle de garde signale une violation de ces invariants ; il ne remplace pas les règles par une troncature silencieuse.

Dans le profil V9.1, la priorité actuelle du poison et les réactions Chasseur/succession restent reproduites. Dans le profil officiel V10, leurs interactions sont déterminées par le référentiel choisi. Les tests différentiels doivent porter sur événements et résultat, pas seulement sur l’absence d’exception.

Un choix technique d’ordre ne doit jamais résoudre subrepticement un conflit d’édition. Quand deux règles revendiquent le même instant sans précision officielle, la matrice le marque « arbitrage proposé » ; une convention annoncée et validée par le propriétaire devient ensuite déterministe.

## Victoires et composition

Les objectifs deviennent des évaluateurs purs au lieu d’allonger un unique `switch`. Ils distinguent l’obtention d’un succès personnel et la clôture de la partie. Les membres gagnants peuvent être vivants ou éliminés selon la règle ; leur groupe ne doit pas être reconstruit à partir du camp initial après une conversion.

`VictoryPolicy` reçoit l’état et un point de contrôle explicite. Elle renvoie les objectifs satisfaits, les gagnants et la raison. La règle de priorité dépend du profil. Tant qu’un déclencheur obligatoire pouvant changer le résultat n’est pas résolu, le résultat ne doit pas être finalisé, sauf victoire dont la règle impose précisément un arrêt à cet instant. Une impasse officielle ou technique reste un résultat distinct d’une victoire devinée.

Le validateur de compositions conserve les invariants V9.1 et ajoute seulement les contraintes démontrées : rôles en lot, réserves de cartes, cibles initiales nécessaires, incompatibilités explicitement référencées, conditions d’effectif et capacités supportées. Distinguer **erreur bloquante** (distribution impossible ou règle non prise en charge), **avertissement** (expérience fragile, durée, composition déséquilibrée) et **conseil**. Un conseil d’équilibrage n’est jamais présenté comme une interdiction officielle.

Le menu de l’organisateur sélectionne le profil et les cartes ; l’effectif reste limité à 24 humains. Les modèles classiques continuent à utiliser leurs anciennes règles et leurs identifiants. Le nombre de cartes disponibles dans le catalogue n’impose pas le nombre de rôles dans une partie.

## Confidentialité à la frontière du moteur

La GUI lit une `PlayerView` du destinataire, jamais l’ensemble des `Participant`. Le même calcul de capacités et de cibles sert à la projection et à la revalidation serveur. Le client reçoit une action actuellement offerte, pas des branches secrètes à filtrer localement.

Le remplacement progressif de `recipient == null` par des audiences explicites (`Public`, ensemble de destinataires privés, diagnostic technique) permet de refuser par défaut les événements non classés. Éviter un événement public contenant un rôle que le contrôleur devrait penser à retirer. Les groupes de destinataires sont calculés au moment prévu ; le replay d’une connaissance privée ne devient pas visible à un joueur ayant rejoint ce groupe plus tard.

Les vues de l’organisateur humain ne donnent aucun secret de partie sous prétexte de supervision. Le mode technique omniscient demeure séparé d’une session jouée par des humains, protégé et absent de leur flux. Vérifier notamment : rôles apparents et réels, conversion, alliés reconnus, destinataires des sons et particules, boussole, tableaux de score, noms d’appels et durées révélant un rôle absent ou présent. Ces derniers sont des canaux à tester ; cet audit ne les déclare pas tous défectueux.

Les journaux persistants ordinaires conservent uniquement les informations prévues pour leur audience. Une trace interne détaillée n’est pas un replay public. Ni la graine de distribution ni un identifiant de mécanisme secret ne sont exposés au client.

## Reconnexion, pause et interruption

Le joueur retrouve son UUID, l’état de rôle courant, ses ressources, ses connaissances déjà acquises et les actions encore offertes. Le token de la fenêtre reste l’autorité ; le serveur redessine une action valide après reconnexion et rejette une ancienne confirmation. Le délai de grâce et le comportement d’abandon du profil classique sont préservés.

Les échéances d’effets utilisent les phases, numéros de nuit ou un compteur logique de temps actif, selon la règle. La pause fige le temps de jeu et les délais associés. Les opérations Paper différées vérifient encore la session, le joueur, l’éligibilité et l’état du plugin avant d’agir ; elles ne possèdent pas l’état des pouvoirs.

Contrat recommandé pour cette V10 : reprise en mémoire de la même partie après reconnexion et pause ; après crash/redémarrage, arrêt de la partie et récupération sûre des états Minecraft, comme en V9.1. Une reprise durable de nuit exigerait un format de session, la capture des réactions/ressources et une validation de restauration atomique : ce serait une décision de produit distincte, pas une extension cachée de `SnapshotStore`.

## Profils de règles : ne pas corriger rétroactivement la V9.1

Le profil **Classique Nocturne V9.1** et le profil **Thiercelieux** sont sélectionnés explicitement, conformément à l’exigence acquise du propriétaire. Le second ne prétend pas fusionner sans choix toutes les éditions : il pointe vers une règle de référence et ses modules compatibles. Ce partage garde un moteur commun ; il ne crée pas deux copies de GameSession.

| Différence à conserver ou décider | Classique V9.1 | Profil officiel proposé |
|---|---|---|
| Capitaine | Scrutin ordinaire puis départage personnel en cas d’égalité, comme dans le moteur actuel. | Double voix et traitement des égalités selon le livret sélectionné ; distinguer fonction publique et personnage. |
| Victoire de la Meute | Le moteur actuel utilise la parité avec les objectifs villageois encore loyaux, sous les exceptions déjà codées. | Vérifier la condition d’élimination du village du livret ; ne pas importer automatiquement la règle de parité Nocturne. |
| Bouffon et Idiot | Bouffon JESTER conserve sa victoire individuelle lors d’une condamnation. | L’Idiot officiel est une identité distincte, avec ses propres conditions ; aucune substitution de clé existante. |
| Corbeau | Carte nocturne déjà proposée sans métiers. | Respecter son rattachement aux règles Le Village ; tout découplage proposé doit être déclaré comme adaptation et approuvé. |
| Métiers, bâtiments et événements | Aucun ajout dans les parties existantes. | Modules optionnels si nécessaires à une carte, notamment Pyromane ou Gitane ; l’activation de ces systèmes est une décision de périmètre. |

Les conditions exactes et divergences d’édition sont établies dans le [catalogue](catalogue.md). La colonne officielle désigne une proposition d’intégration à valider, pas un changement déjà appliqué. Une composition ne peut pas changer de profil pendant une partie.

## Données et compatibilité

Ne pas renommer `VILLAGER`, `WEREWOLF`, `JESTER` ou les autres clés existantes. Le Bouffon Nocturne garde son identité ; il ne devient pas l’Idiot du Village. Les anciennes compositions sont lues avec le profil V9.1 explicite ou implicite de compatibilité. L’écriture d’un nouveau profil ne convertit pas silencieusement toutes les sauvegardes.

Si les compositions V10 ont des réserves ou contraintes impossibles à exprimer dans l’ancien simple compte de cartes, introduire un format versionné additionnel après validation ; lire le format historique sans le réécrire à l’ouverture. Les enregistrements existants de `stats.yml`, `player_state.yml` et les replays restent lisibles. Un replay format 1 ou 2 continue d’être interprété avec sa sémantique historique ; une nouvelle version de replay n’est proposée que si les informations ajoutées l’exigent.

Les statistiques futures distinguent la carte initiale, les transformations et le résultat ; aucune réattribution rétroactive automatique des anciennes statistiques. Le choix d’afficher un score par carte initiale ou finale reste un choix UX à valider. Le dossier de données n’est ni supprimé ni remplacé pour installer V10.

## Refactorisations ciblées proposées

Application du skill `refactor-method-complexity-reduce` à l’audit : repérer les embranchements et répétitions avant toute extraction. Candidats réels : `nextNightTurn` et `resumeInterruptedPhase` répètent les conditions d’activité ; `availableActions` et `eligibleTargets` dupliquent la connaissance des pouvoirs ; `drainDeaths`/`nextDeathPrompt` mêlent mutations et réactions ; `GameController.flush` combine projection et présentation.

Après accord, procéder par extractions locales avec comportement inchangé : `canRunWindow`, validation d’une commande, production des conséquences, livraison d’un événement déjà filtré. Une extraction doit être justifiée par un nouveau rôle ou un test différentiel. Ne pas remplacer d’un coup les menus ou le contrôleur entier. Aucun score de complexité n’est annoncé : l’outil de mesure et le seuil restent à choisir si une réduction mesurée devient un critère. L’audit ne peut pas prétendre avoir atteint un seuil non mesuré.

Après chaque extraction réelle : compilation, tests environnants et suites pertinentes, lecture explicite des compteurs d’échecs à zéro. Les traces historiques ne remplacent pas cette preuve pour le code extrait.

## Coût et vérification

À 24 participants, des listes, ensembles et index en mémoire suffisent. Préférer des recherches linéaires compréhensibles lorsque leur coût n’est pas mesuré comme problématique ; construire le calendrier une fois puis réévaluer seulement les fenêtres affectées par un changement. Pas d’énumération de toutes les compositions pendant un tick. Le travail disque reste hors des chemins d’action ; les opérations Bukkit et les objets `ItemStack` restent sur le thread serveur.

Mesures futures : temps de résolution d’un lot avec sa chaîne maximale autorisée, nombre d’intentions et réactions consommées, latence jusqu’au feedback, TPS/MSPT et fuite de tâches après retour au lobby. Les compteurs internes ne constituent pas une preuve de fluidité humaine.

Application proportionnée de `java-diagnostics` : aucun symptôme JVM nouveau n’est rapporté et aucune commande attach n’a été lancée. Pour une future recette isolée présentant un blocage, annoncer puis utiliser d’abord `jcmd <pid> VM.version` et `jcmd <pid> Thread.print`. Enregistrement JFR, histogramme ou dump mémoire seulement avec le consentement requis par le skill ; ne pas profiler les instances personnelles existantes par défaut et ne pas publier un dump ou les arguments JVM.

Critères de passage proposés : profil V9.1 indiscernable sur les scénarios figés ; chaque pouvoir possède tests de cible, usage, passage, interruption et confidentialité ; chaque conflit critique possède une trace reproductible ; aucune finale avant résolution obligatoire ; zéro double élimination ou récompense ; anciens fichiers relus ; recette Paper jusqu’à 24 clients techniques puis essais humains pour compréhension et rythme. Le [plan de validation](validation-plan.md), lorsqu’il est finalisé, précise les preuves à exécuter. Tous ces critères sont futurs, pas des tests réussis dans cette livraison.

La décision structurante reste [ADR-0001, Proposed](../adr/adr-0001-moteur-modulaire-v10.md). Les règles non tranchées par les sources et les adaptations qui modifient l’expérience doivent être approuvées avant leur implémentation.

## Contrat précis du calendrier anniversaire

Le livret français S14 p.16–18 fixe les précédences à conserver : **Comédien → Singe → Voyante → Meute → Mère (nuits 1–2) → Sorcière → Colosse → aube**. Les autres appels du Pacte sont insérés selon leurs précédences propres, sans déplacer ces jalons. Le calendrier combiné est validé par profil avant la distribution ; un croisement sans règle adoptée est bloqué. Le livret p.7 fait consommer la carte du Comédien quand le pouvoir est utilisé, tandis que le déroulement p.16 la retourne dès la désignation : D01 propose l’usage effectif, à confirmer.

La découverte fatale du Singe est une élimination immédiate, avec ses réactions obligatoires avant de poursuivre les appels ; aucune intention de cible ultérieure ne peut le traiter comme vivant. À l’inverse, les victimes potentielles de prédation restent susceptibles de soins et des actions autorisées par le livret jusqu’à leur résolution. La Mère retire immédiatement le pouvoir de sa cible : une Sorcière neutralisée avant son appel ne peut plus dépenser ses potions. Les appels fictifs du rôle neutralisé doivent néanmoins être conservés pour masquer sa perte. Le Colosse n’obtient sa fenêtre de riposte qu’après les soins, si sa mort par les Loups subsiste. S14 p.17 annonce l’attaque et réveille Loups et Colosse ensemble : c’est l’audience de la fenêtre ; la cible choisie n’est pas destinée à l’ensemble du village avant son annonce autorisée.

Les appels fictifs appartiennent au calendrier de présentation : ils n’accordent ni action légale, ni clic utilisable, ni information secrète au public. Le calendrier ne doit donc pas supprimer une fenêtre publiquement perceptible simplement parce que l’acteur a perdu son pouvoir. Cette distinction évite de confondre optimisation des fenêtres et confidentialité. Voir INT-011/012/041–045 et les contrats R26/R27/R33–R36 du plan de tests.
