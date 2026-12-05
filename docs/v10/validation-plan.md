# Plan de validation V10

Statut : spécification de tests, **aucun test V10 exécuté ou ajouté**. Revue statique des sources et des tests de la V9.1 publiée à `dd895a04c460dfe69908a428813c6f01f610d7e4`. Les vérifications historiques de [V9.1](../v9.1/validation.md) et du [nettoyage du dépôt](../development/repository-cleanup.md) sont des références de compatibilité, pas une validation des personnages proposés.

L’oracle de chaque scénario devra citer le personnage, le référentiel, sa page, le point de résolution et, lorsqu’il en faut une, la convention approuvée de la [matrice](interactions.md). Le [catalogue](catalogue.md) donne les identifiants R01–R36. Un pouvoir dont la source ou l’adaptation est encore indécise n’obtient pas un résultat attendu inventé pour faire passer un test : son scénario reste bloqué avec la raison.

Le livret officiel français des 25 ans **S14** est désormais lu : ses règles vérifiées remplacent les réserves issues du seul article de présentation. **S13** désigne la version anglaise de corroboration, pas une autre règle de priorité. Les contrats ci-dessous citent la pagination imprimée française. Les profils **Classique V9.1** et **Thiercelieux** restent distincts, conformément à la demande du propriétaire ; leur conservation n’est plus un arbitrage ouvert.

## Réutiliser les preuves et les outils existants

Le projet possède déjà JUnit Jupiter, une tâche `engineTest` indépendante de Paper, les tests Java complets et le client de protocole Node. Les garder ; ni MockBukkit, ni nouveau framework, ni dépendance supplémentaire ne sont requis par ce plan. Un test de menu Java ne remplace pas un clic sur le serveur cible, et un client de protocole ne valide pas la lisibilité ou le son dans le client officiel.

| Point d’appui réellement inspecté | Ce qu’il permet de prolonger |
|---|---|
| [GameSessionInvariantTest](../../src/test/java/fr/marcy/nocturne/game/GameSessionInvariantTest.java) | Reproductibilité par graine, requêtes bruitées, transitions, reconnexions et invariants de session. Le générateur actuel ne couvre pas les capacités V10 absentes. |
| [NightActionResolverTest](../../src/test/java/fr/marcy/nocturne/game/action/NightActionResolverTest.java) | Simultanéité des attaques actuelles, protections, potion, poison prioritaire et absence de double mort. Conserver ces résultats dans le profil V9.1. |
| [WinConditionEvaluatorTest](../../src/test/java/fr/marcy/nocturne/game/win/WinConditionEvaluatorTest.java) | Parité Nocturne, Blanc, amoureux, extinction et succès individuel du Bouffon. Ne pas réécrire ces attentes pour les faire passer pour des règles officielles. |
| [RoleAssignmentServiceTest](../../src/test/java/fr/marcy/nocturne/role/RoleAssignmentServiceTest.java), [RoleCompositionTest](../../src/test/java/fr/marcy/nocturne/config/RoleCompositionTest.java) | Comptage exact, réservations, données YAML, fichiers corrompus et refus de sélections périmées. Ajouter les lots liés et réserves V10 séparément. |
| [PlayerMenuLayoutTest](../../src/test/java/fr/marcy/nocturne/gui/PlayerMenuLayoutTest.java), [GuiMenuTest](../../src/test/java/fr/marcy/nocturne/gui/GuiMenuTest.java), [GameChatTest](../../src/test/java/fr/marcy/nocturne/listener/GameChatTest.java) | Action directe, vote privé/public, confirmations et canaux existants. Ces tests ne prouvent pas toutes les données effectivement envoyées sur le réseau. |
| [ConnectedBotTransportTest](../../src/test/java/fr/marcy/nocturne/connected/ConnectedBotTransportTest.java) et [tests Node](../../tools/connected-bots/client.test.cjs) | Autorité du pont, supervision autorisée, cycle de connexion et saisies protocolaires. Le développement d’intelligence ou de stratégie des bots reste exclu. |
| [PlayerSnapshotRecoveryTest](../../src/test/java/fr/marcy/nocturne/simulation/persistence/PlayerSnapshotRecoveryTest.java), [SimulationPersistenceTest](../../src/test/java/fr/marcy/nocturne/simulation/persistence/SimulationPersistenceTest.java), [StatsServiceTest](../../src/test/java/fr/marcy/nocturne/persistence/StatsServiceTest.java) | États Minecraft, anciennes sauvegardes/replays et statistiques. Un replay déterministe de simulation n’est pas une reprise de la partie humaine interrompue par un crash. |

Après approbation et implémentation d’un lot, exécuter les tests ciblés modifiés, puis `gradlew.bat --no-daemon --console=plain build engineTest` au jalon moteur. Pour Node, `node --test tools/connected-bots/client.test.cjs` après les seules modifications de son périmètre ou au jalon d’intégration. Employer les dépendances déjà verrouillées et le Java 25 de l’environnement. Examiner les XML JUnit et le résumé Node : nombre de tests découverts, échecs, erreurs, ignorés et annulations. Zéro échec sans test découvert n’est pas une preuve. Le sous-ensemble moteur n’est pas additionné comme autant de scénarios distincts de la suite complète.

## Contrats communs aux personnages

Pour chaque capacité : cas normal ; cible illégale ; mauvaise fenêtre ; acteur mort, sans pouvoir ou d’un autre camp ; ressource épuisée ; même commande reçue deux fois ; ancienne confirmation après transformation ; expiration et abstention ; déconnexion avant et après consommation ; pause au milieu de la fenêtre. La disponibilité affichée et le refus serveur doivent partager le même contrat. Un bouton visible n’est pas la preuve d’une action acceptée.

Chaque scénario contrôle la conséquence de jeu et son audience : état du joueur, ressource consommée exactement une fois, état des cibles, réactions en attente, résultat final et messages reçus. Une simple liste d’appels de méthodes ne suffit pas. Les tests gardent les secrets internes dans leur oracle local, sans les diffuser aux clients pour faciliter l’automatisation.

Les noms suivants désignent des contrats à implémenter, pas des méthodes existantes ni des tests actuellement verts.

| ID | Personnage | Scénarios déterministes minimaux à spécifier puis exécuter |
|---|---|---|
| R01 | Simple Villageois | Vote autorisé vivant, refus après élimination ; aucun pouvoir nocturne ; résultat du Village correctement attribué aux membres autorisés. |
| R02 | Loup-Garou | Sélection collective privée, remplacement/abstention, cible illégale et égalité ; S14 p. 19 : aucune victime si la meute ne se décide pas ; aucun non-membre ne reçoit les choix ; victoire selon le profil sélectionné, sans importer la parité classique dans le référentiel officiel. |
| R03 | Voyante | Une inspection autorisée par occasion ; résultat privé conforme à l’identité que le référentiel impose de voir ; mêmes contrôles après transformation, copie de pouvoir et retrait de pouvoir. |
| R04 | Sorcière | Potions indépendantes et non renouvelées à la reconnexion ; sauvetage et poison résolus avec toutes les causes ; écran ouvert avant consommation rejeté ensuite ; cas particulier de l’Ancien dans le référentiel retenu. |
| R05 | Salvateur | Auto-protection autorisée et répétition consécutive refusée selon la règle ; protection sans effet sur poison, infection et charme ; exception Petite Fille et différence de protection du Blanc testées par profil. |
| R06 | Chasseur | Occasion posthume après cause admissible ; une seule cible/élimination malgré requête doublée ; suppression de pouvoir et cause d’abandon ; amours et dernière cible de meute avant victoire. |
| R07 | Cupidon | Deux personnes distinctes, auto-inclusion permise selon règle ; identités privées du couple ; chaîne de chagrin unique ; couple de camps différents, changement ultérieur d’appartenance et dernière paire de survivants. |
| R08 | Corbeau | Deux voix ajoutées au bon scrutin, sans les traiter comme deux électeurs réels ; fenêtre fixée selon le texte adopté ; marque attachée au bâtiment dans le module Village, Vagabond non ciblable, **taverne marquable malgré l’immunité du Tavernier** ; règles de V9.1 inchangées. |
| R09 | Loup-Garou Blanc | Fenêtre une nuit sur deux, cible de meute éligible ; participation à la meute distincte de victoire solitaire ; dernière victime, amour et autre cause simultanée. |
| R10 | Petite Fille | S14 p. 5 : observation uniquement pendant l’éveil collectif de la meute, **jamais pendant l’éveil individuel de la Mère**. Après approbation de l’adaptation Minecraft : aperçu partiel, risque de découverte, remplacement de victime et absence de liste gratuite des Loups. Sans accord sur cette traduction, le test de fidélité reste bloqué. |
| R11 | Voleur | Deux cartes de réserve hors sièges joueurs ; choix de carte et contrainte en présence de deux Loups ; épuisement de réserve et ancien clic après choix ; aucune divulgation du reste du paquet. |
| R12 | Idiot du Village | Première condamnation suivie de grâce, révélation et perte du vote, sans second scrutin inventé ; **S14 p. 6 : deuxième condamnation par le village ou désignation par les Loups éliminatoire** ; capacité préalablement neutralisée par la Mère : aucune grâce (S14 p. 18). Autres causes et charge de Capitaine selon le référentiel déclaré ; aucune victoire de Bouffon attribuée. |
| R13 | Ancien | Première attaque de meute résistée et suivante résolue ; résistance sans double consommation sur un lot ; infection sur résistance ; mort par moyen villageois, perte collective des pouvoirs et conséquences sur Chasseur/Idiot selon source. |
| R14 | Bouc Émissaire | S14 p. 18 : Bouc présent, sacrifice dès l’égalité au lieu du second vote entre ex æquo ; sans Bouc, seconde égalité sans élimination. Choix de l’électorat de la prochaine journée et durée exacte ; absence de réponse selon convention ; combinaison Capitaine selon priorité approuvée, sans confondre poids du bulletin et nombre de votants. |
| R15 | Joueur de Flûte | Nombre de charmés autorisé, refus des cibles interdites, reconnaissance privée des charmés ; victoire au point de contrôle correct ; charmés morts, transformés ou encore en réaction posthume. |
| R16 | Pyromane | Module bâtiments obligatoire ; incendie unique, conséquences sur bâtiment et occupant selon règle ; interaction avec victime de meute et métiers ; aucune modification des blocs de la carte ou copie d’un monde propriétaire. |
| R17 | Villageois-Villageois | Identité connue publiquement dès l’instant officiel ; aucune capacité cachée ajoutée ; pouvoir/métier éventuel indépendant de cette identité publique. |
| R18 | Deux Sœurs | Deux cartes exactement, reconnaissance réciproque privée ; aucune troisième destinataire ; devenir de cette connaissance et de la fenêtre après mort ou transformation ; occasions supplémentaires seulement selon convention approuvée. |
| R19 | Trois Frères | Trois cartes exactement, groupe privé de trois ; même couverture que Sœurs avec une puis deux éliminations ; réserve de Comédien/transformations ne crée pas implicitement un quatrième frère. |
| R20 | Renard | Trois voisins vivants dans l’ordre logique approuvé ; résultat booléen sans nom de Loup ; résultat négatif retire le pouvoir au bon instant ; refaire le même instantané ne consomme rien de plus. |
| R21 | Montreur d’Ours | Voisins vivants recalculés après lot de décès, pas après déplacement dans Minecraft ; présage public sans identité de voisin révélée ; cas du Montreur lui-même infecté et fin de cercle à faible effectif. |
| R22 | Juge Bègue | Signal privé validé dans sa fenêtre, deuxième scrutin au jour prévu et usage unique ; permission/éligibilité après mort ou perte de pouvoir ; aucun nouveau vote si la partie est déjà légalement close. |
| R23 | Chevalier à l’Épée Rouillée | Déclenchement après cause officielle ; choix déterministe du Loup selon voisinage et échéance prescrits ; décès intermédiaire ou transformation de la cible ; effet appliqué une seule fois après pause/reconnexion. |
| R24 | Grand-Méchant-Loup | Attaque additionnelle tant qu’aucun Loup, Enfant Sauvage ou Chien-Loup n’a été éliminé, selon le texte S02 p. 8 ; inclure l’Enfant et le Chien encore villageois dans les contre-exemples, plutôt que tester uniquement le camp courant. Fenêtre d’arrêt, infection et mort simultanée selon le profil adopté. |
| R25 | Infect Père des Loups | Infection remplace la mort éligible, usage unique ; conserve ou retire les pouvoirs exactement selon règle ; accès privé à la meute renouvelé ; potion/Salvateur/Ancien et plusieurs causes sans effacer poison ou chagrin. |
| R26 | Servante Dévouée | S14 p. 7 : échange avant révélation et refus d’une carte **déjà révélée**, notamment Idiot ou Marionnettiste ; pouvoir villageois acquis réinitialisé ; Comédien acquis conserve **seulement ses réserves restantes** ; Mère acquise après la deuxième nuit ne reçoit aucune nouvelle fenêtre spéciale. Carte, ressources et états personnels traités selon le référentiel annoncé ; contradictions S02/S10 testées séparément ; anciens boutons invalidés. |
| R27 | Comédien | S14 p. 7, 16 : trois blasons de Villageois à pouvoir ; refuser explicitement **Cupidon, Marionnettiste, Servante et Idiot** dans la réserve 25 ans. Emprunt jusqu’au début de la nuit suivante, carte utilisée indisponible ensuite, réaction copiée soumise à cette échéance. Une pause ne raccourcit pas l’emprunt et une reconnexion ne le renouvelle pas. Ne pas appliquer rétroactivement les exclusions 25 ans au profil Pacte ; capacités de groupe ou non arbitrées bloquées avant attribution. |
| R28 | Enfant Sauvage | Choix initial du modèle ; mort réellement validée du modèle provoque la transformation au moment prévu ; cause annulée ne transforme pas ; accès meute et victoire courante mis à jour sans événement public révélateur. |
| R29 | Chien-Loup | Choix initial privé, confirmation unique ; appartenance et accès à la meute distincts de la carte ; inspection et éventuelle transformation ultérieure selon référentiel, pas selon le seul `RoleId.isWolf()`. |
| R30 | Ange | Tous les cas autorisés du premier cycle, après arbitrage des textes contradictoires ; arrêt immédiat seulement au point exact prescrit ; échec de la condition fait suivre le devenir officiel, pas un objectif inventé. |
| R31 | Abominable Sectaire | Deux groupes construits selon un critère approuvé et reproductible ; mort du dernier adversaire, absence de tiers et victoire concurrente ; aucune collecte d’information personnelle pour fabriquer les groupes. |
| R32 | Gitane sans Philtre | Prérequis cartes d’événements ; question choisie sur la carte proposée et désignation du Spirite ; réponse du destinataire officiel, aucune question libre transformée en Voyante ; modules absents ou stock épuisé gérés explicitement. |
| R33 | Colosse | S14 p. 9, 17 : élimination par la meute maintenue après soins → riposte **en fin de nuit, après la Sorcière** ; le meneur annonce l’attaque et réveille Loups et Colosse ensemble. Ils sont l’audience de la fenêtre, la cible choisie n’est pas divulguée aux autres avant l’annonce autorisée. Sauvetage ou mort sans cause lupine effective : pas de liste ni de riposte. Cause meute + poison, conversion et suppression antérieure restent conditionnées par leurs arbitrages interextensions. |
| R34 | Singe Savant | S14 p. 8, 16 : une seule nuit d’inspections **avant Voyante et meute** ; après Villageois, continuer ou s’arrêter ; découverte d’un Loup → **élimination immédiate**, pas reportée à l’aube. Aucun troisième clic, appel ultérieur vivant, soin tardif ou réarmement par reconnexion ; signal public éventuel conforme au protocole adapté validé. Les solitaires extérieurs à la boîte ne sont pas assimilés automatiquement à des Villageois. |
| R35 | Marionnettiste | Première attaque admissible remplacée par survie, révélation et silence tout en conservant le vote ; seconde attaque, verdict et autre cause ; chats/chuchotements du plugin effectivement bloqués ; aucune prétention de contrôle du vocal externe. |
| R36 | Puissante Mère des Loups | S14 p. 4, 17, 20 : occasions nuits 1 et 2 **après la meute, avant la Sorcière** ; suppression immédiate du pouvoir villageois, notamment avant l’action de Sorcière de la même nuit ; amour conservé. Auto-ciblage ou autre Loup sans changement de rôle ; ancienne identité toujours appelée pour masquer sa neutralisation. Aucune troisième occasion après transfert à la Servante ; copies et effets antérieurs selon les arbitrages interextensions ; aucun avis secret diffusé mondialement. |

Le Bouffon `JESTER` conserve en plus sa propre suite de compatibilité : condamnation, succès individuel, poursuite de partie et résultat final. Il ne devient pas R12 et n’augmente pas le décompte officiel R01–R36. La présence d’une ligne dans cette table prouve une intention de couverture, pas un nombre de tests réalisés.

## Interactions et couverture combinatoire

Ne pas créer toutes les permutations de 36 cartes au hasard en les qualifiant d’exhaustives. Couvrir chaque règle par un exemple positif et un exemple discriminant ; compléter par les classes de conflits de la matrice. Les cas à trois acteurs sont nécessaires lorsque deux ressources, une conversion et une mort se disputent le même instant.

### Traçabilité des 52 obligations

Chaque identifiant `T-INT-nnn` ci-dessous désigne un **groupe de scénarios futurs**, rattaché à l’obligation homonyme de [interactions.md](interactions.md), pas un test Java existant. `FX` renvoie aux données et actions de départ déjà décrites dans la matrice ; elles ne dispensent pas du contre-exemple indiqué. Toutes les lignes ont le statut **à implémenter et à exécuter après validation**. Une attente dépendant d’un arbitrage reste bloquée, sans test ignoré présenté comme une réussite. Le registre futur donnera à chaque ligne l’emplacement des tests réels, leur exécution et leur verdict.

| Obligation | Contrats liés | Groupe futur, fixture réutilisée et assertion discriminante |
|---|---|---|
| INT-001 | R02, R04, R05 | T-INT-001 / FX-01 : protection annule seulement la morsure ; poison effectif maintenu, un décès, causes et charge vérifiées. |
| INT-002 | R05, R10 | T-INT-002 : protection sur Petite Fille inefficace ; refus ou résolution ne donne aucun oracle de rôle au Salvateur ou au public. |
| INT-003 | R05 | T-INT-003 : soi-même permis, même cible la nuit suivante refusée ; ancien clic ne modifie pas la mémoire. |
| INT-004 | R02, R13 | T-INT-004 : première morsure résistée, seconde mortelle ; contre-exemple morsure empêchée par une autre protection, consommation selon convention approuvée. |
| INT-005 | R04, R06, R12, R13, R27, R36 | T-INT-005 : cause villageoise sur Ancien déclenche la suppression prescrite ; cause lupine seule ne la déclenche pas ; pouvoirs copiés et réactions selon la portée adoptée. |
| INT-006 | R04, R13 | T-INT-006 : soin d’un Ancien blessé n’accorde qu’une vie ; morsure + poison conserve les causes et la consommation retenue. |
| INT-007 | R05, R25 | T-INT-007 : cible sous Salvateur infectée quand même ; vérifier appartenance et accès meute, pas seulement survie. |
| INT-008 | R13, R25 | T-INT-008 / FX-02 : première morsure d’Ancien sans conversion ; dépense éventuelle de l’Infect explicitement vérifiée selon arbitrage. |
| INT-009 | R03, R17, R25 | T-INT-009 : rôle nocturne infecté conserve la capacité prévue et rejoint la meute ; carte vue et fidélité courante ne sont pas confondues. |
| INT-010 | R15, R25, R31 | T-INT-010 : infection retire les objectifs Flûte/Sectaire selon leurs exceptions ; aucun nouveau charme produit après transformation en Simple Loup. |
| INT-011 | R07, R36 | T-INT-011 / FX-12 : cible à pouvoir neutralisée à sa fenêtre, amour intact ; Mère sur elle-même ou autre Loup sans transformation. |
| INT-012 | R12, R13, R15, R26, R27, R35, R36 | T-INT-012 : suppression d’action future, effet déjà posé et réaction en attente traités séparément ; grâce Idiot retirée par Mère selon S14, autres croisements selon convention. |
| INT-013 | R11 | T-INT-013 : deux réserves hors sièges ; refus légal opposé au choix imposé si deux Loups ; carte retirée une seule fois. |
| INT-014 | R11, R27 | T-INT-014 : préparation Voleur/Comédien selon ordre adopté ; inversion des collections ne redistribue pas une carte déjà réservée. |
| INT-015 | R06, R27 | T-INT-015 / FX-05 : trois réserves autorisées, exclusions S14 et durée exacte ; Chasseur emprunté réactif avant expiration, inactif après ; carte choisie mais pouvoir non utilisé selon convention texte détaillé/récapitulatif. |
| INT-016 | R12, R26, R35 | T-INT-016 : prise aveugle avant révélation ; refus d’un Idiot ou Marionnettiste déjà révélé, sans exposer une carte cachée dans la GUI. |
| INT-017 | R07, R26 | T-INT-017 : Servante amoureuse ne peut prendre ; revalidation si le lien a changé après ouverture de sa confirmation. |
| INT-018 | R07, R26 | T-INT-018 / FX-03 : états infecté/charmé/amoureux et fonctions du condamné non copiés ; décès et succession traités distinctement. |
| INT-019 | R15, R25, R26 | T-INT-019 / FX-04 : infection personnelle conservée ; charme et Garde de la Servante selon texte choisi, avec oracle explicite pour chaque édition. |
| INT-020 | R07, R26 | T-INT-020 : héritage de Cupidon conforme au référentiel ; pas de nouveau couple ou graphe amoureux ajouté sans convention. |
| INT-021 | R04, R20, R26, R27, R32 | T-INT-021 / FX-05 : renouvellement du pouvoir acquis et réserves restantes distingués ; ni nouvelles cartes Comédien ni nouvelle pile Gitane. |
| INT-022 | R25, R26 | T-INT-022 : Infect héritée après infection déjà réussie ; limite de partie ou charge renouvelée selon lecture adoptée, jamais par copie générale de compteurs. |
| INT-023 | R18, R19, R26, R28, R29 | T-INT-023 : nouveau modèle/choix de camp et reconnaissance de fratrie selon convention ; mémoire privée du mort non clonée. |
| INT-024 | R28, R29 | T-INT-024 : décès réellement validé du modèle transforme une fois ; choix du Chien définitif ; clic tardif ou décès annulé sans transformation. |
| INT-025 | R24, R28, R29 | T-INT-025 : disparition d’une identité nommée clôt le pouvoir du Grand-Méchant-Loup, y compris contre-exemples Enfant/Chien encore villageois. |
| INT-026 | R20, R21 | T-INT-026 / FX-06 : voisins survivants du cercle logique, mouvements Minecraft sans effet ; petit cercle et déplacement réglementaire du Bailli explicités. |
| INT-027 | R21, R25 | T-INT-027 / FX-06 : Ours infecté grogne chaque matin vivant, même sans voisin Loup ; aucune cause secrète ajoutée au message public. |
| INT-028 | R23 | T-INT-028 / FX-08 : Loup responsable à gauche mémorisé, mort à l’échéance ; décès préalable de la cible sans transfert arbitraire de contamination. |
| INT-029 | R02, R16 | T-INT-029 : bâtiment de la victime incendié → occupant non dévoré et Loup à droite éliminé ; autre bâtiment sans cet effet ; blocs du monde inchangés. |
| INT-030 | R08, R16 | T-INT-030 : Vagabond exclu des quatre pouvoirs du Village concernés ; attribution du Bailli et intention antérieure revalidées. |
| INT-031 | R07 | T-INT-031 : action directement nuisible envers l’aimé refusée ; action informative permise lorsque la règle ne l’interdit pas. |
| INT-032 | R06, R07 | T-INT-032 / FX-07 : chagrin puis tir encore légal, aucune double mort ni victoire anticipée ; zéro survivant sans camp vainqueur. |
| INT-033 | R04, R06, R13, R36 | T-INT-033 : table cause→riposte pour poison, suppression et abandon ; profil V9.1 inchangé et attentes officielles selon texte adopté. |
| INT-034 | R12 | T-INT-034 : grâce distincte de mort et perte du vote ; Capitaine Idiot retiré sans succession ; deuxième condamnation S14 éliminatoire. |
| INT-035 | R14 | T-INT-035 : sans Capitaine, règle S14 p. 18 des égalités avec/sans Bouc ; avec Capitaine, deux voix puis Bouc ou départage selon priorité croisée approuvée, indépendante de l’ordre des rôles. |
| INT-036 | R14 | T-INT-036 : électorat valable pour la journée prescrite ; seuls électeurs morts entre-temps → aucun vote, pas de remplacement silencieux. |
| INT-037 | R06, R22, R30 | T-INT-037 : activation unique du Juge, réactions du premier verdict avant second scrutin selon convention ; victoire immédiate acquise empêche le second vote. |
| INT-038 | R26 | T-INT-038 : grâce du Châtelain et prise de Servante ordonnées selon convention ; impossible de voler la carte d’un condamné finalement vivant. |
| INT-039 | R26 | T-INT-039 : Capitaine/Garde distincts et incompatibles, nomination/révocation/succession ; transfert Servante suit l’édition déclarée. |
| INT-040 | R32 | T-INT-040 : question sur carte disponible, Spirite et premier éliminé bons destinataires ; réserve absente/épuisée ou question libre refusée. |
| INT-041 | R25, R33 | T-INT-041 / FX-09 : riposte du Colosse après Sorcière uniquement sur cause lupine effective ; audience de réveil annoncée aux Loups et Colosse ; cible non divulguée au reste du village avant l’annonce autorisée ; conversion selon arbitrage. |
| INT-042 | R03, R34 | T-INT-042 / FX-10 : continuation après Villageois, arrêt volontaire et mort immédiate sur Loup avant Voyante ; répétition de cible et solitaire selon convention. |
| INT-043 | R35, R36 | T-INT-043 / FX-11 : première attaque → révélation/silence/vote ; seconde mortelle ; pouvoir déjà neutralisé → pas de substitution ; silence externe non revendiqué. |
| INT-044 | R04, R33, R34, R35, R36 | T-INT-044 : Singe mort avant Sorcière non sauvé ni ciblable comme vivant ; Mère avant Colosse et causes poison/meute selon convention, charges et audiences contrôlées. |
| INT-045 | R03, R10, R17, R33, R34, R36 | T-INT-045 : audiences propres à chaque découverte ; Petite Fille exclue de l’éveil individuel Mère ; signal public explicite du Singe séparé des informations privées. |
| INT-046 | R11, R07, R30 | T-INT-046 / FX-13 : première journée avant première nuit, trois causes de mort testées selon l’intervalle adopté ; initialisations Voleur/Cupidon sans fenêtre rétroactive. |
| INT-047 | R06, R15 | T-INT-047 / FX-14 : dernier autre non-charmé éliminé → objectif vérifié à ce point, pas reporté à l’appel ; priorité concurrente selon convention. |
| INT-048 | R25, R26, R31 | T-INT-048 : groupe public lié au joueur, pas à la carte héritée ; infection retire l’objectif ; aucun attribut personnel collecté pour diviser la table. |
| INT-049 | R01, R02, R07, R09, R15, R28, R29, R30, R31 | T-INT-049 / FX-07, FX-13, FX-14 : revendications au même point stable et chaîne obligatoire ; pas de priorité implicite des solitaires ; parité et Bouffon V9.1 inchangés. |
| INT-050 | R01–R36 | T-INT-050 / FX-03 à FX-05, FX-09 à FX-12 : déconnexion avant/après consommation, transformation et volonté posthume ; mêmes ressources, occasions et connaissances au retour. |
| INT-051 | R01–R36 | T-INT-051 / FX-08, FX-15 : pause conserve les échéances de jeu ; redémarrage restaure Minecraft et lobby, sans reprise de nuit revendiquée. |
| INT-052 | R08 | T-INT-052 : appel du Corbeau selon texte adopté ; marque attachée au bâtiment et deux voix au scrutin prévu ; déplacement de l’occupant initial ne déplace pas implicitement la marque avec lui. |

Les fonctions et métiers mentionnés dans ces scénarios ne deviennent pas des identités secrètes R37+. Leur validation propre reste une condition du module qui les active. La couverture transversale de R01–R36 par INT-050/051 s’ajoute aux contrats individuels, elle ne les remplace pas.

### Axes complémentaires

| Famille | Exemple discriminant d’assertion |
|---|---|
| Causes concurrentes | Meute + poison sur une même cible : un seul décès, mais les deux faits restent disponibles pour l’immunité et la riposte ; une cause annulée ne devient pas une cause effective. |
| Immunité et consommation | Protection, résistance Ancien et potion sur la même attaque : seule la règle approuvée décide ce qui est consommé ; permuter l’ordre d’arrivée des commandes ne change pas le résultat. |
| Transformation et copie | Servante/Comédien puis infection ou retrait de pouvoir : carte, capacité, charge et appartenance ne sont pas confondues ; l’ancien dialogue ne peut agir. |
| Morts en chaîne | Chasseur amoureux d’une victime, Colosse puis dernier Loup, Chevalier à échéance : chaque réaction légale une seule fois ; aucune victoire évaluée avant un déclencheur obligatoire. |
| Objectifs concurrents | Ange, Flûte, Sectaire, Blanc et amoureux : utiliser les cas explicitement recensés par la matrice ; aucune priorité générique des « solitaires » déduite sans règle. |
| Droits publics | Idiot/Capitaine/Bouc/Juge : distinguer droit de vote, poids du bulletin, départage, nouvelle élection et seconde consultation. |
| Voisinage | Cercle comprenant morts, reconnexion, ordre d’UUID différent et téléportation : résultat fondé sur les places logiques retenues, pas sur le hasard d’une collection Java. |
| Modules | Rôle exigeant bâtiments ou événements : refus de lancement sans module ; aucune version affaiblie du pouvoir proposée à la place. |

Générer ensuite des séquences d’actions avec graines fixes sur les effectifs supportés, en variant présence/absence de capacité, échéance, état vivant, conversion et ordre des requêtes indépendantes. Journaliser une graine, une trace minimale et le profil à chaque échec, puis réduire le scénario pour identifier la cause. Invariants : jamais deux éliminations par occurrence ; jamais de ressource négative ; jamais de pouvoir consommé sur requête refusée ; aucun acteur non autorisé ; mêmes entrées logiques et décisions donnent même état et mêmes audiences ; chaque réaction a une cause et termine. Les ticks accélérés restent distincts du temps humain.

## Confidentialité et frontières Paper

Prévoir au moins les audiences suivantes : acteur autorisé ; cible autorisée ; vivant non concerné ; membre de la meute ; ancien membre qui a changé d’appartenance ; spectateur ; humain organisateur participant ; administrateur non participant ; nouvel arrivant. Pour les deux derniers, un droit d’administration ne constitue pas automatiquement un droit de connaître les identités de la partie humaine.

Contrôler les données réellement transmises : titres et contenu des inventaires/dialogues, lore et PDC envoyés, noms et visibilité des entités de révélation, texte/action-bar/barres communes, chat, sons/particules ciblés, tableaux de score, messages d’erreur, historique et replays. Les journaux de test privés ne deviennent pas des rapports publics. Le test négatif reçoit la conséquence publique attendue mais aucune charge privée, même lors d’un refus, d’une transformation ou d’une reconnexion. Un client ne doit pas recevoir l’état omniscient avec la mission de masquer des champs.

Les appels publics et les durées constituent des canaux indirects à examiner. Définir d’abord ce que la règle permet d’inférer ; mesurer ensuite ce que le serveur révèle. Un résultat identique de projection dans deux états ne prouve pas à lui seul qu’aucun autre paquet ne fuit. La Petite Fille et le Colosse ont des exceptions d’information prévues par leur règle : un test de confidentialité ne doit pas supprimer le pouvoir pour obtenir zéro information.

Sur Paper 26.3 build 242, exercer clic normal, Maj, chiffres, glissement, double clic et changement de main ; annulons/Échap ne valident jamais une cible. Une réponse Dialog reçue hors fil serveur est réordonnancée avant accès Bukkit puis revalidée. L’arrêt du plugin ferme les menus et invalide les rappels, sans tâche différée après désactivation. Les fabriques d’items ne partagent pas d’`ItemStack` mutable entre destinataires.

## Reconnexion, interruption et sauvegardes

Pour chaque fenêtre à état durable en mémoire, injecter une déconnexion immédiatement avant la sélection, après réception mais avant confirmation, après consommation et avant retour visuel. Vérifier le même siège, l’identité active, les ressources et connaissances déjà acquises ; une fenêtre finie ne se rouvre pas gratuitement. Refuser une téléportation de retour puis réessayer pendant le délai prévu, sans dupliquer le participant. Tester une pause et reprise dans ces mêmes positions.

Après délai de grâce, appliquer la règle d’abandon choisie pour le profil sans l’assimiler automatiquement à une morsure, un poison ou un verdict. Après un arrêt administratif ou crash, conserver le contrat V9.1 : **retour à un lobby propre et restauration des états Minecraft**, pas reprise de la nuit interrompue. Tester déconnexion au moment de la conclusion, fichiers illisibles et échec de restauration : les sauvegardes utiles restent présentes. Une éventuelle reprise durable de session requerrait une décision et un plan de migration séparés.

Charger les compositions historiques 6/8/12/16/20/24 et des compositions nommées, puis comparer avant/après format et contenu pertinents. Les anciens rôles gardent leurs clés, en particulier `JESTER`. Les replays et statistiques gardent leur interprétation historique ; le chargement ne réattribue pas rétroactivement les gains à un nouveau personnage. Si un format V10 est ajouté, tester ancienne lecture, nouveau format, version inconnue, fichier corrompu et échec d’écriture sans écrasement du dernier fichier valable.

## Recette du lot sur serveur et entre humains

| Niveau futur | Preuve attendue avant de valider le lot |
|---|---|
| Moteur pur | Cas par rôle et interaction approuvée, garde-fous et profils différentiels ; compte exact des tests exécutés. |
| Build | Wrapper inchangé, compilation Java 25 et JAR nouvellement produit ; empreinte SHA-256 du JAR testé, version Paper et configuration effective. |
| Paper à 6, 12 puis 24 participants | Parties complètes, scénario de chaque fenêtre nouvelle, contrôle du résultat, bilan, retour lobby et nouvelle partie ; observateur supplémentaire si nécessaire, sans dépasser 24 participants actifs. |
| Règles rares | Compositions de recette ciblées couvrant transformations, objectifs concurrents et chaînes ; réserves/cartes fixées et actions imposées explicitement déclarées. Une attribution forcée est une fixture, pas une preuve de hasard équitable. |
| Défaillances | Déconnexion/reconnexion, clic obsolète, pause, refus de téléportation, interruption et restauration ; aucun rôle ou ressource réarmé. |
| Client officiel | Décision réelle à chaque nouvelle famille, annulation et retour, 24 têtes/noms longs, pack accepté/refusé, mouvement réduit et écoute. Réemploi d’un son ne prouve pas que sa nouvelle utilisation est correcte. |
| Groupes d’amis humains | Compréhension des objectifs, temps consacré aux pouvoirs et aux échanges, surprise équitable des transformations, absence de fenêtres intrusives. Le résultat de parties techniques n’est pas un verdict d’équilibrage ou de plaisir. |

Les clients automatisés exécutent des scripts de validation de commandes légales. Aucun nouveau modèle de décision, apprentissage, choix stratégique ou optimisation des bots n’est prévu. Les suites historiques d’intelligence déjà présentes restent une preuve de l’ancien périmètre, pas une mission V10.

La recette ne touche pas aux serveurs, cartes ou comptes habituels du propriétaire. Employer des ports et dossiers dédiés, des copies locales autorisées et des identités fictives. Ne pas pousser les mondes, traces privées, caches Microsoft ou manifests de jetons. Les captures de preuve destinées au dépôt sont revues pour leur contenu et leurs droits.

## Performance et diagnostics proportionnés

Mesurer sur une recette identique avant/après le lot : TPS, MSPT, tas utilisé, durée de résolution des grosses chaînes et taille/volume des projections. Les objectifs du projet, 20 TPS et un budget nominal inférieur à 50 ms/tick, sont des cibles à vérifier, pas des résultats annoncés ici. Fixer les seuils avant le test et garder matériel, Java, effectif, scène, pack et chronos identiques. Une moyenne correcte peut masquer une pause lors de la mort de plusieurs rôles.

Le skill `java-diagnostics` sert d’abord à choisir l’outil selon un symptôme, pas à profiler automatiquement tous les changements. Aucun diagnostic JVM n’a été exécuté dans cette première livraison. Après un symptôme reproduit sur une instance de recette, annoncer la commande Tier 1 exacte avant de la lancer, par exemple `jcmd <PID_RECETTE> Thread.print` pour un blocage, ou `jcmd <PID_RECETTE> VM.version` pour une incohérence de Java. Ne pas utiliser de PID personnel ou d’arguments JVM pouvant contenir des secrets.

Une acquisition JFR/async-profiler/NMT, un histogramme de classes, des journaux GC activés à chaud ou un dump ne sont pas autorisés par la simple validation de ce plan. Le consentement correspondant doit annoncer la cible, la durée et le coût attendu ; les dumps et commandes exposant arguments/propriétés demandent les contrôles sensibles du skill. Aucun fichier de tas ou enregistrement privé n’est publié. Il n’est pas prévu d’ajouter une bibliothèque ou un panneau de diagnostic à Nocturne pour contourner cette limite.

## Registre de preuve et critères d’arrêt

Pour chaque exécution future conserver localement : commit et diff concernés, profils/arbitrages, graines, effectifs et identifiants fictifs, versions et commande exacte, code de sortie, tests découverts/échoués/ignorés, résultat et limites, JAR/pack et empreintes, chemin des traces. Le compte rendu partageable résume ces données sans recopier de journaux secrets.

Un lot reste non validé si une interaction requise n’a pas d’oracle approuvé, si un test est ignoré à la place d’un arbitrage, si une personne non autorisée reçoit un secret, si une sauvegarde est écrasée après erreur, si le résultat est conclu avant la fin d’une chaîne requise, ou si la recette n’exerce pas le JAR livré. Après correction, répéter seulement les preuves affectées puis le jalon de sortie pertinent. Cette première livraison s’arrête à la conception et à l’attente de validation du propriétaire.
