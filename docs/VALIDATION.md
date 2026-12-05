# État de validation

## Candidat local Nocturne V8

Référence du code Java compilé `6f0510e` et du pilote de bots `e89b984`, branche `nocturne/v8-reprise`. Windows, Gradle 9.8.2, JBR 25.0.4 et Paper 26.3 build 242. Les sections suivantes décrivent des essais antérieurs quand elles indiquent une autre révision.

### Validations automatisées

- `gradlew.bat --offline --no-daemon --console=plain build engineTest` a terminé avec le code 0. La suite `test` contient **235 tests** et la suite indépendante de Paper `engineTest` réexécute **157 tests** du moteur. Zéro échec, erreur ou cas ignoré. Sous Node.js 26.13.1, `node --test tools/connected-bots/client.test.cjs` a réussi ses **10 tests**.
- Les cas nouveaux couvrent les cinq emblèmes et la durée du résultat, les archives anciennes, la confidentialité d’une interruption, le refus ou la redirection d’une téléportation de reconnexion et la comptabilisation au dépouillement. Le chemin de reconnexion est testé avec le vrai moteur et des doubles d’API Paper.
- `build/libs/Nocturne-1.0.0-dev.jar` contient le descripteur Paper, les classes d’entrée et de finale et le ZIP embarqué. SHA-256 `C059D2FDE0A026AC0E71BAD9589E9B8604E44F29413976F96821C5D9EBC85DC5`.
- `build/distributions/Nocturne-resource-pack.zip` contient 73 fichiers et fait 1 039 346 octets. Le ZIP distribué et celui du JAR sont identiques. SHA-1 `F252B25DAF9D35D2CA2234189A87299876F67D64`, SHA-256 `0F9EA08B6B622E5A0B9201DF3E01B655B769AF4492C20241FB59B6CFD83E504F`. Les 15 chaînes d’objets, de modèles et de textures se résolvent. Les 25 pistes ont livré un PCM non silencieux au décodage avec LWJGL/STB 3.4.3, la bibliothèque présente dans le client 26.3.

### Recette Paper et protocole Minecraft

Le JAR `C059D2FD…` a été testé sur Paper 26.3 build 242 dans des instances isolées en boucle locale. Un test a injecté le refus de la deuxième téléportation vers un siège et constaté le retour au lobby. Le départ suivant à six bots a réussi et la partie a atteint une victoire du Village après quatre nuits. Le même serveur a repris à 24 bots et un observateur. Dans cette composition standard, la treizième nuit était en cours quand le garde-fou du probe a imposé l’arrêt.

L’essai au délai étendu a terminé successivement deux parties sur le même processus Paper. À six bots, le Village a gagné en quatre nuits. À 24 bots et un observateur, le Village a gagné en vingt nuits avec onze Loups-Garous, douze Villageois et un Bouffon. Après chacune, le lobby est revenu à un seul observateur. Paper a rendu le code 0. En mouvement standard lors de la finale à six, le client de protocole a reçu le titre du Village, 87 paquets de particules, quatre paquets sonores et le bilan environ 1,60 s après le titre.

Un complément à 24 bots en profil scripté a fait accepter 24 votes de jour et a terminé par une élimination publique suivie d’une victoire naturelle de la Meute. En mouvement réduit, le client a reçu le résultat dans le chat, le bilan immédiat et trois notes de repli vanilla. Il a reçu zéro titre plein écran et zéro paquet de particules de finale. Le serveur est revenu à un observateur, puis Paper et le probe ont rendu le code 0.

Cette recette a révélé un défaut du pilote de bots sur le tour de la meute et l’élection du Capitaine. Paper envoie les points de suspension de ces titres dans une enveloppe NBT à clé vide. Avant correction, le pilote perdait ces caractères et refusait le clic à cause du titre différent. Après correction, les trois titres reçus dans la recette dédiée correspondent exactement aux titres côté Paper, y compris le titre intact du vote de jour. Un test de régression couvre le décodage et le clic avec contrôle du titre.

Avec le pilote corrigé, le profil scripté à 24 bots et un observateur a terminé sa partie par une victoire de la Meute en cinq nuits. Le serveur a accepté 37 votes de meute, dont huit la première nuit, et la sonde a relevé 22 votes acceptés pendant la phase d’élection. Les scrutins de jour ont éliminé quatre joueurs. Le résultat est identique avec la fenêtre de meute de cinq secondes prévue par le mode TCP accéléré et lors du premier rejeu avec la fenêtre expérimentale de douze secondes. Bilan immédiat en mouvement réduit, retour à un observateur unique et code de sortie 0 de Paper.

La recette finale, avec la composition et le comportement standard, a enchaîné les deux parties sur le même serveur après le refus de téléportation injecté. La Meute a gagné à six en trois nuits, puis le Village à 24 en onze nuits. À 24, la sonde a relevé 28 votes de meute, 22 votes pendant l’élection et des pouvoirs acceptés pour Cupidon, la Voyante, le Salvateur, la Sorcière, le Corbeau, le Loup Blanc et le Chasseur. Les deux parties ont atteint leur issue naturelle, envoyé un bilan et retrouvé un seul observateur au lobby. En mouvement standard, le bilan a suivi le titre de 1,60 s, avec 54 paquets de particules et trois notes de repli autour de la finale. En mouvement réduit, le bilan a accompagné l’annonce écrite, avec quatre notes et zéro paquet de particules de finale. Le probe et Paper sont sortis avec le code 0.

Sur ce même JAR, une tentative automatisée de reconnexion au siège a été refusée par Paper, puis réussie dans le même délai de grâce. Entre les deux, le joueur est resté vivant et déconnecté du moteur. L’arrêt administratif suivant a libéré le lobby sans transmettre de bilan ni de titre de victoire. Lors du premier essai, une tentative immédiate a échoué à la sauvegarde de l’état d’origine. Les données ont été conservées et l’erreur d’écriture ne s’est pas reproduite lors du nouvel essai. Sa cause reste indéterminée.

Un contrôle complémentaire de `ConfigService.atomicWrite` a effectué 300 remplacements dans le workspace et 300 dans `%TEMP%` sans erreur spontanée. Un verrou de lecture Windows empêchant le remplacement a reproduit un refus d’accès sur les deux chemins. Le fichier original est resté intact et l’écriture suivante a réussi après la libération du verrou.

Dans un essai audio isolé avec le même JAR, un client de protocole a téléchargé et contrôlé le ZIP, puis signalé le pack chargé. Il a reçu `nocturne:score.wolves`. Le second client a refusé le pack et a reçu le didgeridoo et les deux notes de basse vanilla. Les deux ont suivi le parcours sonore prévu par leur statut. Paper a rendu le code 0.

Le premier essai de préparation a écourté la génération du Val à cause d’un délai de 18 secondes. Le Val a ensuite été généré avec 24 sièges en environ 37 secondes. Une partie à 24 sur le JAR intermédiaire `FCD50A95…` a progressé jusqu’au garde-fou global de neuf minutes. Ces délais appartiennent au probe de recette.

Pendant la partie standard à 24 bots et un observateur, 40 prélèvements espacés de dix secondes ont relevé **19,23 à 20,00 TPS** sur une minute, **0,79 à 21,21 ms** pour le MSPT moyen et **399 à 698 Mio** de tas utilisé. Le CPU du processus Java a varié de **10,3 à 111 % d’un cœur logique**, avec des tâches multithread. Ces mesures ponctuelles incluent un chevauchement avec le démarrage d’autres instances isolées.

### Campagnes sur le moteur livré

Les campagnes `CampaignCli` ont utilisé la graine `20261203`, un thread, les 19 tailles de 6 à 24, deux familles de compositions, quatre comportements courants et la politique stratégique historique. Les cinq issues sont observées dans chaque campagne. Les durées du tableau sont virtuelles.

| Règles | Fins naturelles | Village | Meute | Loup Blanc | Amoureux | Nul | Durée maximale |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Normales | 10 000 / 10 000 | 3 892 | 5 167 | 837 | 48 | 56 | 2 612 s |
| Accélérées | 2 000 / 2 000 | 812 | 1 055 | 112 | 10 | 11 | 61 s |

Zéro exception et zéro dépassement des limites d’une partie. Les CSV figurent dans `build/reports/v8-final-classic-6f0510e/` et `build/reports/v8-final-express-6f0510e/`. Le comparatif d’équilibrage sur 100 000 parties, ci-dessous, reste une preuve historique. Les résultats des bots ne mesurent pas le comportement de groupes humains.

### Reproduire le parcours local

1. Construire le JAR et démarrer Paper avec `Lancer-serveur-test.bat` après avoir vérifié le Java 25, le JAR Paper de test et l’EULA de l’instance locale. L’instance dédiée écoute sur `127.0.0.1:25576` et n’utilise aucune donnée du serveur de production.
2. Lancer `Lancer-bots.bat`, puis préparer le Val fortifié ou l’Observatoire avec `/nocturne admin`. Attendre la disponibilité des 24 sièges.
3. Dans `/nocturne test`, utiliser un preset de six participants, puis un preset de 24 bots avec l’administrateur spectateur. Laisser chaque partie atteindre son issue, puis attendre que le lanceur ait déconnecté ses clients avant l’essai suivant.
4. Pour observer les fenêtres et l’annonce de fin, refermer le panneau indépendant de supervision. Pour vérifier la restauration, essayer un départ volontaire et une reconnexion dans le délai de grâce. Arrêter le serveur avec `stop` à la fin.

### Vérifications manuelles restantes

- Dans Minecraft Java Edition 26.3, lancer une partie sur le Val fortifié et une autre sur l’Observatoire. Observer les emblèmes depuis deux sièges opposés et en spectateur. Vérifier le cadrage et la lisibilité avec plusieurs tailles d’interface, le volume des pistes et le retour au lobby.
- Accepter puis refuser le pack pour contrôler les modèles d’objets et le repli vanilla. Vérifier aussi les effets à zéro, le mouvement réduit et l’ouverture manuelle du bilan depuis le Journal.
- Parcourir l’atelier de nuit, les compositions nommées, les distinctions et la relecture depuis le client officiel. Vérifier visuellement la révélation privée avec deux clients, dont un spectateur. La recette de protocole historique couvre déjà le ciblage des cartes et leur retrait à la pause.

Le lanceur 26.3 est installé sur le poste. Sa fenêtre est restée réduite ou a signalé une saisie locale lors des tentatives de reprise de la fenêtre. Aucune observation du rendu en partie n’a ainsi été obtenue. Le JAR est destiné à une installation locale de recette.

La durée globale d’une nuit peut donner des indices sur les actions disponibles, car les étapes sans cible légale sont sautées. Les cartes et les compteurs privés demeurent adressés aux joueurs concernés.

## Reprise V8 sous Windows

Référence `1362688`. Le code Java, les sources des bots et leurs verrous correspondent à ce commit. Avec Gradle 9.8.2 et JetBrains Runtime 25.0.4.1, `gradlew.bat --offline --no-daemon --console=plain build engineTest` a réussi. La suite Java compte **204 tests**, dont **149** dans la suite moteur. Les **9 tests Node** ont passé sous Node 26.13.1 après installation via pnpm 10.16.1 avec `--frozen-lockfile`. Aucun échec ni test ignoré.

Le JAR Nocturne compilé contient `plugin.yml`, `config.yml` et la classe d’entrée du plugin. Le JAR officiel Paper 26.3 build 242 est disponible localement dans `serveur-test/paper.jar`. Son SHA-256 correspond à celui de l’API Paper (`fc704a4510a2744bab90a6770336b202038e60333e37f24af8027ee948935d20`).

Le lanceur Windows a été vérifié avec Java 25 depuis `.tools` ou `JAVA_HOME`, y compris lorsqu’un Java 27 dans `.tools` doit être ignoré. Sans Java 25, il échoue avant de créer l’instance. `Lancer-serveur-test.bat` a préparé l’instance à 30 places sur `127.0.0.1:25576` et s’est arrêté après un refus de l’EULA.

### Recette Paper locale du 3 décembre 2026

Après accord sur l’EULA pour cette instance, Paper 26.3 build 242 a chargé le JAR Nocturne compilé sur `127.0.0.1:25576`. Java 25 a démarré le serveur avec `-Dnocturne.localOfflineBots=true -Dnocturne.acceleratedTest=true`. Le lanceur Node `--local` a annoncé 24 profils et la console a confirmé zéro connexion automatique. Un client automatisé a généré l’arène via le menu d’administration et la confirmation native. Les essais se sont déroulés en difficulté paisible, puis la difficulté initiale a été rétablie.

| Scénario sur Paper | Résultat observé |
| --- | --- |
| Partie classique, 11 bots et 1 opérateur en jeu | 12 connexions, votes et départage, victoire du Village à l’issue naturelle, retour à une seule connexion avant le scénario suivant. |
| Partie à 24 bots, opérateur spectateur | 25 connexions et début de la première nuit. Après arrêt volontaire du processus de bots en cours de partie, Nocturne a signalé leur perte, interrompu la partie et libéré le lobby. |
| Arrêt, redémarrage et reconnexion | Les deux arrêts Paper se terminent avec le code 0. Les 24 sièges sont présents au redémarrage. Un bot avec une entrée de récupération persistante s’est reconnecté, a quitté via `/nocturne leave` et son entrée a été effacée. |

Mesures ponctuelles de `spark tps`, médiane et 95e centile des durées de tick sur dix secondes. Au repos, 0,4 et 0,8 ms. À 12 connexions, 1,7 et 2,9 ms pour 20,0 TPS sur dix secondes. Au lancement à 25 connexions, 0,9 et 9,0 ms pour 19,71 TPS, avec un pic de 172,3 ms. La session s’est terminée sans instance Paper active.

Restent à vérifier dans cette recette le rendu et les sons dans le client officiel, la fin naturelle à 24 bots, la perte des bots avant le lancement et le refus de téléportation injecté sur Paper. Le refus de téléportation est déjà couvert par un test Java.

### Confidentialité de la révélation des rôles

Le JAR de `cb811b5` (SHA-256 `4DA49BA21A1B718BAA2E856C1643359FB12D478F22326616B0FD917E190F17A6`) a joué une révélation réelle sur Paper 26.3 build 242, instance isolée liée à `127.0.0.1:25586`. Six clients de protocole ont reçu chacun une carte privée distincte, ainsi qu’un même objet témoin public du type `ItemDisplay`. La pause au 36e tick a supprimé les six cartes avant leur expiration au 56e tick. Les six clients ont reçu le retrait de leur carte et Paper s’est arrêté avec le code 0. L’écoute et le rendu du client Minecraft officiel restent à vérifier.

## Évolution des stratégies et de l’expérience

La campagne autonome a terminé naturellement **100 000 parties sur 100 000**, sans exception ni dépassement des limites, en **105,806 s** sur deux threads. Les 190 groupes contiennent chacun 526 ou 527 parties, de 6 à 24 joueurs, avec des compositions équilibrées et aléatoires, les quatre comportements courants et le comportement stratégique historique. La graine de départ est `20261203`. Les résultats globaux comptent 36 866 victoires du Village, 52 844 de la Meute, 8 991 du Loup Blanc, 561 des Amoureux et 738 matchs nuls. La moyenne est de 853,4 secondes virtuelles, avec un maximum de 2 628 secondes.

| Indicateur, 20 000 parties stratégiques par version | V1 | V2 |
| --- | ---: | ---: |
| Village | 48,46 % | 17,09 % |
| Meute | 43,62 % | 63,77 % |
| Loup Blanc | 7,30 % | 15,76 % |
| Amoureux | 0,09 % | 2,39 % |
| Match nul | 0,55 % | 1,01 % |
| Durée virtuelle moyenne | 850,3 s | 785,6 s |

Dans 21 des 38 groupes stratégiques V2, la Meute dépasse le seuil d’attention de 65 %. Le cas le plus marqué est la composition équilibrée à 17 joueurs, avec **472 victoires de la Meute sur 526**, contre 264 sur 526 en V1. Les groupes appariés partagent des graines, et tous les sièges d’une partie emploient la même politique. Le contraste mesure la sensibilité du résultat aux comportements simulés. Il ne justifie à lui seul ni une modification des règles ni un classement de la force des stratégies en face-à-face. Les parties avec débat humain et les parties à politiques mixtes restent à étudier.

Le test d’invariants rejoue **264 parties moteur**, de 3 à 24 joueurs. Il vérifie les phases, les votes, les actions acceptées et refusées, les événements privés, les déconnexions et reconnexions, et l’isolation des parties successives. Le stockage des rapports est aussi testé avec une panne d’écriture et des écritures en attente pour le même identifiant.

La compilation finale et les suites passent avec Java 25, Gradle 9.8.2 et l’API Paper verrouillée. La suite Java passe de **189 à 204 tests**, dont **149** vérifiables avec le moteur seul. Les **9 tests Node** passent. Zéro échec et zéro test ignoré.

Pour isoler le coût de la trace, cinq lots appariés de 500 parties stratégiques V2 à 24 joueurs ont été mesurés sous Java 25 après échauffement. Désactiver la trace fait passer le temps CPU médian du thread de **2,0831 à 1,9315 ms par partie** (−7,3 %) et les allocations de **2 621,71 à 2 127,79 Kio par partie** (−18,8 %). Les issues et temps virtuels concordent pour les mêmes graines. Le laboratoire interactif continue de produire sa trace complète.

Les vérifications Paper de l’ancienne campagne restent historiques. Le rendu des titres, des sons, des menus et des hologrammes de cette évolution doit être vérifié dans le client officiel. Les comptes à rebours privés sont masqués dans l’interface commune. La durée totale de la nuit peut encore donner des indices puisque les tours sans action sont sautés.

Les commandes et les fichiers de résultats sont décrits dans [LABORATOIRE.md](LABORATOIRE.md).

## Préparation de la mise en production

L’instance de recette a été préparée dans `/workspace/scratch/nocturne-paper-242`, hors du dépôt. Elle est configurée pour Paper **26.3 build 242**, Java 25, `127.0.0.1:25576`, 30 connexions et un pont de bots local avec 24 profils. Le JAR Nocturne est placé dans son dossier `plugins/`. L’EULA a été acceptée pour cette instance.

| Niveau | Vérifications de ce cycle |
| --- | --- |
| Tests unitaires et moteur autonome | Règles, égalités, reconnexions, partie successive, lot de votes, replays anciens et nouveaux, retour des joueurs après un refus de téléportation simulé avec l’API Bukkit |
| Intégration de composants | Lecture et écriture YAML réelles, pont HTTP local et lanceur Node. Le serveur HTTP de test du lanceur modélise le pont. |
| Intégration Paper et clients Minecraft | **Bloquée**. Le proxy a refusé le téléchargement officiel sur `fill-data.papermc.io` avec HTTP 403. L’ajout de ce domaine et des domaines de démarrage Mojang n’a pas été approuvé. Il n’y a eu ni lancement de Paper ni mesure TPS, MSPT, mémoire ou CPU de Paper dans ce cycle. |
| Validation humaine | Vérifier la durée et la lisibilité réelles des titres, le rendu des menus et du pack, les sons, ainsi que l’expérience de reconnexion depuis le client officiel. |

`./gradlew --offline clean build engineTest` et `pnpm test` ont réussi. La suite Java passe de 186 à **189 tests**, dont **139** dans la suite autonome. Les campagnes de 1 000 et 10 000 parties de 6 à 24 joueurs ont été réexécutées. Les **9 tests Node** passent. Aucun échec et aucun test ignoré. La copie du JAR dans `plugins/` est identique à l’artefact compilé.

Dans la V8 livrée, les compteurs sont mis à jour au dépouillement, à raison d’un bulletin par votant et par scrutin comptabilisé. Les écritures restent groupées après cinq battements de l’horloge serveur. Une victoire, une récompense individuelle ou l’arrêt propre force la sauvegarde des votes en attente. Un arrêt brutal peut perdre le lot non encore écrit. Sur un fichier synthétique de 182 878 caractères (1 000 joueurs et 1 000 parties), la médiane de 25 lots sous Java 25 est de **393 ms CPU pour 24 sérialisations**, contre **27,7 ms pour une**. Ce microbenchmark historique mesure la sérialisation YAML seule.

Les nouveaux rapports écrivent `format-version: 2` et enregistrent la version de la stratégie des bots. Les rapports sans version et ceux au format 1 utilisent la stratégie `V1`. Si leurs anciens réglages omettent le mode accéléré, des durées incompatibles avec le mode normal permettent de le retrouver. Lorsque les durées conviennent aux deux modes, le mode normal reste le choix historique. Un format ou une version de stratégie inconnus sont signalés dans les logs et le fichier reste intact. Le rejeu applique la stratégie enregistrée et utilise le moteur et les scénarios du binaire courant.

Pour reprendre la recette, vérifier le SHA-256 officiel du serveur Paper avant le démarrage (`fc704a4510a2744bab90a6770336b202038e60333e37f24af8027ee948935d20`). Démarrer depuis le dossier isolé avec `java -Xms512m -Xmx2g -Dnocturne.localOfflineBots=true -Dnocturne.acceleratedTest=true -jar paper.jar --nogui`, puis lancer `node tools/connected-bots/nocturne-bots.cjs --local /workspace/scratch/nocturne-paper-242/bots.local.json` depuis le dépôt. Préparer l’arène en administrateur et lancer successivement les formats classique et 24 bots avec administrateur spectateur. Relever TPS et MSPT avec `spark tps`, le RSS et le CPU du processus Java à intervalles réguliers, et le tas avec `jcmd <pid> GC.heap_info`, au repos puis pendant une partie. Arrêter le processus de bots avant le lancement puis en pleine partie et vérifier la libération du lobby. Faire une tentative de départ avec un écouteur de test qui annule le déplacement vers un siège, puis vérifier la remise en place des joueurs et la réussite d’une nouvelle tentative.

## Stabilisation du 3 décembre 2026

Exécution sous Linux avec Java 25, Gradle 9.8.2 et l’API Paper 26.3 verrouillée. La référence correspond au commit `de9ffb8`. Tous les tests des deux exécutions ont passé, sans test ignoré.

| Vérification | Référence | Après corrections |
| --- | ---: | ---: |
| Suite Java complète | 169 | 186 |
| Suite autonome du moteur, incluse dans la suite Java | 135 | 139 |
| Suite Node du client connecté | 8 | 9 |

`./gradlew --offline clean build engineTest` a produit le JAR. Les campagnes de 1 000 et 10 000 parties couvrent les effectifs de 6 à 24 joueurs. Le rejeu d’un rapport YAML de 24 bots a reproduit le journal et les vainqueurs. Le pack a été régénéré à l’identique et son ZIP a passé le contrôle d’intégrité.

Les mesures Java 25 ont porté sur le moteur autonome. Le scénario à 24 joueurs sans action passe de 166,38 à 150,17 octets alloués par pas de simulation en médiane sur trois JVM par version. Pour des lots de 100 rapports de 651 lignes, les médianes du CPU appelant de `saveLater` passent de 1,25–1,33 ms à 1–2 µs par rapport. La médiane du lot complet, écritures comprises, passe d’environ 141 à 185 ms.

Les recettes Paper ci-dessous décrivent les campagnes précédentes. Ce cycle a utilisé l’API Paper pour compiler et tester le plugin. La recette en jeu reste à rejouer, notamment les reconnexions, les échecs de restauration et les cinématiques. Pendant cette recette, vérifier aussi qu’un objet tenu au curseur reste dans l’inventaire lors d’un `/nocturne join` et qu’un `/nocturne leave` dont la restauration échoue préserve l’inventaire en attente d’une nouvelle tentative.

## Synthèse de la validation locale (Paper 26.3 + Java 25)

Le projet compile intégralement et produit `build/libs/Nocturne-1.0.0-dev.jar` avec **Java 25** (Temurin `25.0.5+8` dans `.tools/`) et **Gradle 9.8.2** contre **Paper API `26.3.build.242-stable`** verrouillée par Gradle dependency locking.

Ce document distingue le code livré, les suites automatisées exécutées (Java, Node.js, serveur Paper 26.3 réel isolé avec clients protocolaires) et ce qui relève encore d'une vérification visuelle dans le client graphique officiel Minecraft.

| Vérification | État actuel |
| --- | --- |
| Compilation complète Java 25 + Paper `26.3.build.242-stable` | Opérationnelle (`.\gradlew.bat build engineTest`) ; `build/libs/Nocturne-1.0.0-dev.jar` généré sans erreur |
| Suite moteur autonome (`engineTest`, sans API Paper) | Opérationnelle : tests unitaires des règles, rôles, scrutins, conditions de victoire, politiques de bots, catalogue déterministe et campagnes de **1 000** et **10 000** parties simulées |
| Suite complète Java (`test`) | Opérationnelle : moteur + persistance YAML (`config.yml`, `roles.yml`, `stats.yml`, `player_state.yml`), protection d'arène, transport `BotBridge` et menus GUI |
| Suite client Node.js (`tools/connected-bots/client.test.cjs`) | Opérationnelle (`node --test`) : connexion à la demande, cycle de vie des profils `BOT1`–`BOT24` et protocole du pont local |
| Isolation sécurité production sur Paper 26.3 réel | Vérifiée : sans `-Dnocturne.localOfflineBots=true` et avec `connected-bots.enabled: false` par défaut, aucun port HTTP local n'est ouvert et aucun fichier `connected-bots-bridge.json` n'est créé |
| Recette E2E sur serveur Paper 26.3 isolé (`127.0.0.1:25576`) | Vérifiée : 0 auto-connexion au démarrage du worker 24 comptes, partie 12 joueurs (`1 admin + 11 bots`), maintien de `/nocturne admin` ouvert pendant les transitions, `/nocturne leave` + `/nocturne join`, annulation propre, `1 admin spectateur + 24 bots` (25 connexions sur 30 places), parties successives sans redémarrer Paper |
| Pack de ressources original (`Nocturne-resource-pack.zip`) | ZIP livré et vérifié (10 rôles + 2 modèles d'action `nocturne:vote` et `nocturne:power` liés lorsque le pack est chargé, repli vanilla sinon) |
| Rendu visuel dans le client graphique officiel Minecraft | À confirmer visuellement en jeu (Dialogs natifs, rendu 3D du pack et confort visuel des menus) |

---

## Périmètre fonctionnel et sécurité couvert (B1–B11)

- **Sécurité production et cycle de vie** :
  - `connected-bots.enabled: false` par défaut dans `config.yml` (suppression au démarrage de tout ancien `connected-bots-bridge.json`, extinction complète de l'`ExecutorService` HTTP dans `BotBridge.close()`).
  - Activation automatique sur l'instance locale de test via `Lancer-serveur-test.bat` (`-Dnocturne.localOfflineBots=true`).
  - Refus d'attribution ou de réutilisation d'un compte opérateur / `nocturne.admin` par les bots hors ligne, et garde-fou `allowsMainOffline` exigeant strictement `server-ip=127.0.0.1` sur le port `25565` (une liste blanche ne constituant jamais une authentification en mode `online-mode=false`).
  - Mode serveur dédié (`dedicated-auto-join: true`) ou multi-modes (`dedicated-auto-join: false`) avec `/nocturne <join|leave|admin|test>` (`join` et `leave` ouverts aux joueurs non-OP).
- **Correctifs vérifiés B1 à B11** :
  - **B1** : Connexion des bots locaux strictement à la demande (`BOT1`–`BOT24`), jusqu'à 24 bots + 1 administrateur spectateur sur serveur local à 30 connexions, nettoyage complet après fin ou annulation et relance sans redémarrage.
  - **B2** : Conditions de victoire (`WinConditionEvaluator`) distinguant camp et objectif personnel (priorité du couple d'Amoureux de camps opposés vivant, impasse `DRAW` du couple Loup Blanc + Loup-Garou ordinaire, au moins un loup loyal vivant requis pour `WOLVES`, `DRAW` si seul un neutre survit).
  - **B3** : Coordination du vote nocturne de meute (`PACK_VOTE`), protection du partenaire amoureux sur toutes les actions hostiles (dont `WHITE_KILL`), et utilisation effective de `POISON` par la Sorcière `STRATEGIC`.
  - **B4** : Préservation intégrale des durées de tours et de prompts (`SHOOT`, `SUCCESSOR`, révision de 8 s) après un `ABANDON` survenu pendant un tick, mode développement 3–24 joueurs, et seuils sûrs `withConnectedBotMinimums` pour les bots TCP accélérés.
  - **B5** : Saut automatique des tours nocturnes sans cible légale (dont `PACK` en duel Loup Blanc vs Loup-Garou) et reprise immédiate cohérente après `ABANDON`.
  - **B6** : Restauration atomique sécurisée (`GameController.restore`, `resetLobby`, `SnapshotStore`) évitant tout blocage en `SPECTATOR` après déconnexion d'un joueur mort et protégeant l'état d'origine en cas d'échec de téléportation.
  - **B7** : Menus d'administration indépendants (`GuiMenu.independent()`) restant ouverts aux changements de phase, confirmations liées à `sessionId`, paliers `presets` lus depuis `roles.yml`, et statistiques incluant les joueurs hors ligne (`StatsService.listAll`).
  - **B8** : Vote par clic sur avatar limité aux participants vivants assis, non-spectateurs et visibles (`canSee`).
  - **B9** : Affichage `Choix de : …` sur les cibles du vote nocturne de meute (`GameSession.voteBallots()`).
  - **B10** : Résolution par `uuid` de la victoire individuelle du Bouffon.
  - **B11** : Blocage complet du déplacement du Journal au lobby (touches `1–9` et curseur), modèles `nocturne:vote` / `nocturne:power` du pack et intégration complète de `messages_fr.yml`.

---

## Reproduire les vérifications sur Windows

Avec le JDK 25 local fourni dans `.tools/` (ou via `compiler.bat`) :

```powershell
$env:JAVA_HOME = (Resolve-Path ".\.tools\jdk-25.0.5+8").Path
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"

# Compilation complète + tests Java + moteur pur (incluant 1 000 et 10 000 parties simulées)
.\gradlew.bat build engineTest --rerun-tasks --console=plain

# Suite unitaire du lanceur Node.js
node --test tools\connected-bots\client.test.cjs
```

Les rapports XML détaillés sont générés sous `build/test-results/test/` et `build/test-results/engineTest/`, et le plugin compilé sous `build/libs/Nocturne-1.0.0-dev.jar`.

---

## Pack de ressources original

`build/distributions/Nocturne-resource-pack.zip` contient les dix rôles et les deux modèles d'action (`nocturne:vote` et `nocturne:power`). SHA-1 : `9209327a6fc1ebc0707eaace21b29a9baec1ad14` ; SHA-256 : `ea6c583c3670572c978af1116b7423027d893a01304bfff49bc3bd2a9b26a81e` (`pack.mcmeta` format `[97, 1]`). La liaison des modèles d'items n'est appliquée qu'après réception de l'événement `SUCCESSFULLY_LOADED` pour le joueur concerné, avec repli vanilla automatique dans tous les autres cas.

## Vérification finale recommandée avant une soirée publique

Avant une ouverture publique avec de vrais joueurs :
1. Vérifier visuellement depuis un client Minecraft Java 26.3 officiel l'ouverture des Dialogs natifs (`AdminDialogs`), la lisibilité des menus et, si activé, le téléchargement HTTPS du pack de ressources.
2. Ajuster `dedicated-auto-join` (`true` sur serveur dédié Nocturne, `false` sur serveur multi-modes) et conserver `connected-bots.enabled: false` en production.
3. Sur le serveur de test, appliquer l’effet `minecraft:health_boost` à un joueur et remplir ses points de vie au-delà de 20 avant son entrée dans Nocturne. Retirer l’effet pendant la session, puis quitter Nocturne. Vérifier que l’effet et les points de vie d’origine sont restaurés.
