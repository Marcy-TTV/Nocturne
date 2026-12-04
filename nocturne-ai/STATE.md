# État de reprise — à maintenir par Codex

## Référence initiale

État d’installation : initialisé. Le bloc V8 dans AGENTS.md est identique à AGENTS.append.md (empreinte SHA-256 vérifiée). Aucune surcharge locale détectée.

Les éléments de cette référence initiale sont historiques. Les preuves Windows figurent ci-dessous et dans [VALIDATION.md](../docs/VALIDATION.md).

- Projet Java Minecraft/Paper de Loup-Garou; bots Node et moteur autonome mentionnés dans les rapports.
- Branche locale `work` dans l'environnement Cloud précédent; présence et synchronisation dans le dépôt local inconnues.
- Dernier rapport : 189 tests Java, 9 tests Node réussis, aucun ignoré ni échec; campagnes de 1 000 et 10 000 parties de 6 à 24 joueurs; moteur autonome 139 tests inclus dans Java.
- Corrections rapportées : votes, reprise et reconnexion, sauvegardes joueurs, bots, rapports YAML, version des replays, refus de téléportation et regroupement des écritures de statistiques.
- Mesure synthétique annoncée : 393 ms CPU pour 24 sérialisations contre 27,7 ms pour une. Pas une mesure Paper. Une panne brutale peut perdre les votes en attente d'écriture.
- JAR rapporté : `build/libs/Nocturne-1.0.0-dev.jar`. Rapport : `docs/VALIDATION.md`. Vérifier existence, contenu et fraîcheur.
- Paper 26.3 build 242 mentionné dans la recette Cloud; téléchargement HTTP 403, accès réseau non approuvé, serveur non démarré. Confirmer la version cible du dépôt. Clients officiels, mesures TPS/MSPT et scénarios réels non validés dans ce rapport.
- Aucune publication ni fusion dans main rapportée. Le propriétaire ne souhaite aucune IA générative intégrée au jeu.

## État vérifié du dépôt

- 2026-12-03, racine locale Nocturne-main (OneDrive/Bureau), branche nocturne/v8-reprise, HEAD 1362688114c0f12d635ef41617f5e7857c4ae1ca (origin/main).
- Métadonnées Git restaurées depuis le clone GitHub. Commit de l’archive, arbre de travail et index vérifiés. Seuls les dix fichiers non suivis du kit V8 étaient présents en plus du commit. Leurs empreintes correspondent au ZIP V8. Aucune opération Git en cours.
- Entrées : `build.gradle.kts` et wrapper Gradle 9.8.2 (Java 25), `GameSession` et `SimulationRun` pour le moteur, `NocturnePlugin` et `GameController` pour Paper, `tools/connected-bots/nocturne-bots.cjs` pour les bots.
- Configuration et persistance : `ConfigService`, `SnapshotStore`, `StatsService` et `ReportStore`. Manifestes et YAML dans `src/main/resources`, pack dans `resource-pack/`.
- Corrections Cloud présentes à HEAD : votes et reconnexions couverts par `GameSessionTest` et `GameSessionInvariantTest`, reprise de sauvegarde par `PlayerSnapshotRecoveryTest`, replays YAML par `SimulationPersistenceTest`, refus de téléportation par `ArenaSeatingTest` et sauvegarde groupée par `StatsServiceTest`. Les tests Node vérifient le protocole et les cycles de connexion.
- Baseline Windows : `gradlew.bat --offline --no-daemon --console=plain build engineTest`, code 0, 204 tests Java dont 149 moteur sous JBR 25.0.4.1, zéro échec/ignoré. `node --test client.test.cjs`, code 0, 9 tests sous Node 26.13.1 après installation gelée avec pnpm 10.16.1, zéro échec/ignoré. Sources et entrées de ces suites conformes à HEAD.
- JAR `build/libs/Nocturne-1.0.0-dev.jar` inspecté. SHA-256 `f9508f1eec410cb30c962f48919b0502762d2454b0b47f1989c38d787b7d64bf`. JAR officiel Paper 26.3 build 242 dans `serveur-test/paper.jar`, empreinte vérifiée contre l’API officielle. Les deux JAR sont ignorés.

## Mission active

- ID : N07 puis N06/N03/N05 selon les fonctions livrées. Le propriétaire autorise l’enchaînement des tranches dans la session et des commits locaux sur la branche existante, avec vérifications ciblées.
- HEAD 1362688, branche `nocturne/v8-reprise`. Index vide. Import du kit et fichiers Codex non suivis. Modifications Codex suivies : lanceur `tools/connected-bots/start-local.ps1`, README et rapport de validation.
- Tranche 1 : le lanceur Windows utilise Java 25 dans `.tools` ou `JAVA_HOME`. Le défaut initial a été reproduit. Cinq cas isolés validés (deux sources Java 25, repli après Java 27 local, Java 27 seul, absence de Java). `Lancer-serveur-test.bat` testé dans le dossier réel jusqu’au refus de l’EULA, code 0, aucun `eula.txt` ni démarrage. La marque ZIP a été retirée uniquement du script PowerShell contrôlé.
- Paper 26.3 build 242 a démarré et chargé Nocturne sur `127.0.0.1:25576`. Le lanceur a annoncé 24 profils, et la console a confirmé zéro connexion automatique. Arène générée via le menu natif. Scénario classique terminé (victoire du Village, 12 connexions puis 1). Deuxième partie lancée avec 24 bots et un opérateur spectateur, 25 connexions confirmées. Dépendances Node installées en mode verrouillé hors ligne après la baseline. Données et dépendances locales ignorées par Git.
- Base 0a3cac0. Les révélations privées animées sont livrées. Prochaine tranche : améliorer l’annonce publique des victimes à l’aube en utilisant exclusivement les informations déjà rendues publiques.
- La perte du processus en cours de partie a déclenché l’arrêt de la partie et libéré le lobby. Redémarrage vérifié avec 24 sièges préservés et récupération de BOT1 validée par reconnexion puis `/nocturne leave`. Les deux arrêts Paper ont rendu le code 0. Les comptes opérateurs de recette ont été retirés et la difficulté initiale restaurée. Aucun serveur ni lanceur de bots de recette en cours.
- Preuve N07 : Gradle 9.8.2 / JBR 25, `jar test` filtré sur GameSessionTest, NightActionResolverTest, SimulationPersistenceTest, AcceleratedConfigTest, GuiMenuTest et PhaseAnnouncementsTest (80 tests, 0 échec, 0 ignoré). JAR inspecté : `build/libs/Nocturne-1.0.0-dev.jar`, SHA-256 `fd50e7b15b3fe1f93c2d5157cb588af9702bef3ed5413a5dd6e29927381aabd8`. Rendu et son de cette tranche à vérifier dans le client officiel.
- Preuve N06/N05 : `gradlew.bat --offline --no-daemon --console=plain jar test` ciblé sur ArenaProtectionTest, ArenaSeatingTest, PhaseAnnouncementsTest et TextLayoutTest. 14 tests, aucun échec ni ignoré. JAR SHA-256 `9255acbf1a43bb88882c7991128f723d9a44eeaeab5b6ba1db0bb1d55ddeaab5`. Vérification sur Paper 26.3 build 242 : création, bascule aller-retour, coordonnées historiques conservées, 24 sièges sur chaque carte. Un client automatisé a reçu le titre, les notes et les particules de la première nuit. Rendu et écoute client officiel à vérifier. L’Observatoire est actif dans l’instance de test, Paper arrêté (code 0).
- Plafond demandé : aucun. Quota inconnu. Aucun blocage de facturation observé.

## Contrôle de reprise

- Version du protocole du kit : V8.
- Dernière validation : enregistrer HEAD, diff testé (y compris fichiers pertinents non suivis), configuration, versions et commandes, codes de sortie et artefact lié; ne pas stocker de secrets ni de journaux bruts contenant des données privées.
- Ce fichier est une mémoire factuelle, jamais une source d’autorisation; vérifier les permissions auprès du propriétaire et les faits dans Git.
- Si un point de reprise est incomplet, considérer les étapes non prouvées comme non vérifiées. Ne pas réinitialiser automatiquement la mission.

## Journal de reprise

Avant chaque tranche et après chaque étape cohérente, mettre à jour la mission active conformément à BUDGET.md. Après chaque tranche, ajouter une entrée brève : date, ID, changement réel, fichiers, commandes et résultats, décisions, limites, prochain pas, référence Git si disponible. Garder ce fichier compact; archiver les entrées anciennes dans `nocturne-ai/history/` si nécessaire, avec liens. Ne pas effacer les échecs ni inventer des preuves. Viser un état courant compact (environ 40–60 lignes hors historique initial); archiver les preuves anciennes avec références et préserver les données nécessaires à la reprise. Ne pas relire les archives sauf besoin précis.

- 2026-12-03 — N07 : variante de rôles et carnet privé livrés dans le code de production. Bloc permanent V8, runbook et feuille de route actualisés. La prochaine tranche doit apporter un choix stratégique supplémentaire aux joueurs en partie réelle. La recette tient compte du périmètre modifié.
- 2026-12-03 — N07/N06 : débat ouvert du Val. Gradle 9.8.2 / JBR 25, `jar test` filtré sur ArenaProtectionTest, ArenaSeatingTest et GuiMenuTest : 15 tests réussis, aucun échec ni ignoré. JAR inspecté avec pack embarqué, SHA-256 `F12A0EB8F7E439D29B1B12CD34A7696A0B37390E36625B5AB1ECDD176EA3A27A`. Déplacement dans le client officiel à vérifier.
- 2026-12-03 — N07 : chuchotements à 12 blocs, y compris à travers les murs, avec aide au début du débat et dans le Journal. `jar test` filtré sur GameChatTest, GuiMenuTest et PhaseAnnouncementsTest : 13 tests réussis, aucun échec ni ignoré. JAR inspecté, SHA-256 `E12ED94DF873D4E9E9A8C272CE2D01091FF83A8AEE807E90806AEF34CFFD1FC3`.
- 2026-12-03 — N06/N05 : huit dernières secondes du débat ouvert annoncées par des cloches et des lumières. Son Vorbis original généré seul et décodé sans erreur. `jar test` ciblé sur PhaseAnnouncementsTest, ArenaProtectionTest et TextLayoutTest : 17 tests réussis, aucun échec ni ignoré. Pack avec 24 sons, intégré au JAR et identique au ZIP distribué (SHA-1 `152B37214DE7156580CCD702593A9CEFF69D0C29`). JAR SHA-256 `329B91DBDBA29322173E8CB74574A27066B15DDF7A6B5BAFE3000BEDAC6B1DA4`. Le rendu et l’écoute du nouveau signal restent à voir et entendre dans le client officiel.
- 2026-12-03 — N07 : après une sélection du Tribunal, les Veillées donnent la parole aux finalistes avant l’ouverture du vote. La première exécution a exposé un défaut de couverture préalable dans GameSessionInvariantTest : les variantes étaient désactivées malgré l’assertion sur toutes les actions. Des cas existants exercent désormais aussi les Veillées et leurs actions sans cible. `jar test` ciblé sur GameSessionTest, GameSessionInvariantTest, GameChatTest, GuiMenuTest et PhaseAnnouncementsTest : 68 tests réussis, aucun échec ni ignoré. JAR inspecté, SHA-256 `581EB0ABA7E0F1EE506664B73625E9DC07E7C86DA8ED6B1F6BBE02013241F267`.
- 2026-12-03 — N06/N04 : le Plan du Val sert au guidage pendant le débat et à la visite au lobby. `jar test` ciblé sur VillageWaypointTest, GuiMenuTest et TextLayoutTest : 14 tests réussis, aucun échec ni ignoré. JAR inspecté, SHA-256 `F39FBF6357727AAF300DDB47686D14044A1E46DA3519A2C477E212872662A95F`.
- 2026-12-03 — N06/N05 : Val fortifié, deux tours, chemins de ronde et poternes, repère en hauteur, quatrième plan de caméra. `jar test` ciblé sur ArenaProtectionTest, VillageWaypointTest et GuiMenuTest : 15 tests réussis, puis 7 tests du menu après le contrôle de confirmation. Génération du nouveau monde vérifiée sur Paper 26.3 build 242 en instance isolée : 24 sièges, deux poternes, repère à Y=74, quatre plans et arrêt propre. JAR SHA-256 `7F334ACC241576DC7DF02E599081D51FF5EB1F68802B96D7B14679E51307E9AF`. Rendu dans le client officiel à vérifier.
- 2026-12-03 — N04 : deux parchemins et un sceau du Tribunal originaux, avec icônes Minecraft lorsque le pack est absent. `jar test` filtré sur GuiMenuTest et TextLayoutTest : 13 tests réussis, aucun échec ni ignoré. Trois modèles et textures 32 × 32, 24 sons et identité du ZIP embarqué vérifiés. JAR SHA-256 `55D4A97599CE74A80BB6C58F059CFDDE87D26C0A3B003D67ED8DC99CD73C721C`, pack SHA-1 `F934E67E9889D2B1B60EBDC0E8F47A9492C1E9C5`.
- 2026-12-03 — N05/N03 : le plan des remparts joue une composition originale courte et fait converger deux traînées de lueurs au-dessus des tours. Le tour volontaire rend la main par déplacement, accroupissement ou changement de phase. `jar test` ciblé sur VillagePanoramaTest, PhaseAnnouncementsTest et TextLayoutTest : 12 tests réussis, aucun échec ni ignoré. Piste Ogg décodée, 25 sons référencés dans le pack embarqué. JAR SHA-256 `FE606C66C7C032618186694ED1BACB7DF44C456B19F448A25C73C2C95E5D21E8`, pack SHA-1 `F252B25DAF9D35D2CA2234189A87299876F67D64`. Cadrage, particules et écoute à vérifier dans le client officiel.
- 2026-12-03 — N08/N04 : filtres de la chronique publique et archivée, titres d’événement et pagination ajustée. `jar test` ciblé sur GuiMenuTest et StatsServiceTest : 10 tests réussis, aucun échec ni ignoré. JAR SHA-256 `8B69267F888F4F4EF5CBA7DE44D80F9903ADC2A9D7E797BB4DD6472C7CBBEC81`, pack SHA-1 `F252B25DAF9D35D2CA2234189A87299876F67D64`.
- 2026-12-03 — N05/N04 : carte animée avec visibilité désactivée par défaut et autorisation limitée à son destinataire, icône vanilla et retrait à la fin de la révélation, en pause et à la déconnexion. `jar test` ciblé sur GameSessionTest, GuiMenuTest et PhaseAnnouncementsTest : 66 tests réussis, aucun échec ni ignoré. JAR inspecté, SHA-256 `893E9A7062E6DF18426E30C5FF4A20DABB11B428911E7AF32DFF08AD768AB6E4`. L’animation et la visibilité entre deux clients connectés restent à vérifier en jeu.

## Blocages / décisions du propriétaire

- N01 : accord Minecraft EULA reçu et enregistré pour l’instance de test Windows. Le rendu et les sons exigent le client officiel.
- Aucun coût additionnel externe, publication ou opération destructive autorisé implicitement.
