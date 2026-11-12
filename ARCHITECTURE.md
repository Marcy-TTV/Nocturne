# Architecture

## Séparer règles et Minecraft

Le moteur est du Java indépendant de Bukkit : `game`, `role` et `player.Participant`. `GameSession` porte une partie, sa graine, ses participants, sa phase, ses intentions et son résultat. Le contrôleur Paper transforme les événements du moteur en menus, annonces et changements du monde. Il cadence le moteur par le scheduler du serveur ; les opérations sur Bukkit restent sur son thread principal.

| Composant | Responsabilité |
| --- | --- |
| `bootstrap.NocturnePlugin` | Création des services, commande administrative, activation et arrêt |
| `game.GameSession` | Session identifiée, actions, cycle et connexions |
| `game.PhaseController` | Transitions et compteur suspendable |
| `game.vote.VoteManager` | Sélections remplaçables, annulations, totaux et égalités |
| `game.action.NightActionResolver` | Intentions nocturnes, protection et victimes à l'aube |
| `game.win.WinConditionEvaluator` | Priorités de victoire après résolution complète |
| `role.RoleRegistry` | Métadonnées et capacités des dix rôles |
| `role.RoleAssignmentService` | Validation de composition et attribution déterministe avec graine |
| `player.Participant` | UUID, rôle, vie, consommables, état de connexion |
| `game.GameController` | Adaptation du moteur au serveur et au scheduler |
| `gui.GuiMenu`, `PlayerMenu`, `AdminMenu` | Inventaires identifiés, journal et administration |
| `world.ArenaManager` | Monde dédié, génération en lots et emplacements |
| `player.PlayerSnapshot`, `SnapshotStore` | Capture et restauration de l’état Minecraft, copie durable dans `player_state.yml` avant remplacement d’inventaire |
| `presentation.MessageService` | Composants Adventure et messages français |
| `config.ConfigService` | Chargement YAML, bornes et sauvegardes sérialisées |
| `persistence.StatsService` | Statistiques par UUID et enregistrement des résultats |

## Actions et informations privées

Une action transporte un jeton de session et de révision. Le moteur vérifie à nouveau la phase, l'acteur, le rôle, la cible et la disponibilité du pouvoir. Un ancien menu ne confère donc pas le droit d'agir après une transition. Les choix visuels ne sont jamais la seule source de vérité du jeu.

Le registre sépare les rôles et leurs contraintes de l'orchestration. Les attaques de nuit restent des intentions jusqu'à l'aube. Une file gère les morts et leurs conséquences ; l'idempotence empêche une double mort ou une double activation. Les choix du Chasseur et du successeur sont des sous-étapes de résolution avant la victoire.

Les événements privés du moteur sont envoyés à leurs destinataires, les événements publics au village. La présentation distingue vivants, meute active et spectateurs. Le résultat final peut révéler les rôles une fois la partie terminée.

## Monde, persistance et cycle de vie

La génération ne vise que le monde Nocturne. Les emplacements et les réglages sont mémorisés dans le dossier du plugin. Les données YAML sont sérialisées sur le thread serveur, puis les chaînes immuables sont écrites dans l'ordre par un seul exécuteur. Le remplacement utilise un fichier temporaire et un déplacement atomique si le système le permet. Pour l’état original des joueurs, une barrière attend la fin de l’écriture avant la mutation d’inventaire et avant de supprimer la copie restaurée : c’est une attente disque ponctuelle à l’entrée/restauration, à mesurer sur le serveur cible. Elle privilégie la conservation de l’état à une capture uniquement en mémoire.

Les entités d'affichage et les tâches sont temporaires. La fin et l'arrêt nettoient la présentation et restaurent les joueurs. Les processus du serveur, ses tâches et les objets en mémoire ne sont pas persistés par le snapshot d'environnement. Un redémarrage ouvre un nouveau lobby plutôt que de reconstruire une nuit incomplète. `SnapshotStore` conserve les états des joueurs hors ligne ; leur prochaine connexion restaure la copie avant de capturer l’état du nouveau lobby. Les rôles et descriptions de présentation sont centralisés dans les entrées YAML de `MessageService`.

Les événements de tirage déterministe sont gardés dans un audit du moteur sans envoyer la graine aux clients. `StatsService` écrit cet audit dans les résultats de `stats.yml` après la fin. Une victoire individuelle déjà acquise est enregistrée immédiatement et marquée pour empêcher sa double attribution.

## Laboratoire

Le menu principal de `/nocturne test` prépare une partie avec des clients Minecraft authentifiés. `ConnectedBots` surveille le vrai lobby et attend les connexions et les confirmations du Journal avant d’appeler `GameController.startConnectedTest`. Le lancement utilise l’arène, le scheduler, les événements et les menus du contrôleur Paper. Seule la comptabilisation des statistiques habituelles est désactivée pour cette partie.

Le pont local transmet des consignes au processus de clients 26.3. `PlayerMenu` associe des identifiants internes à ses boutons habituels. Le bot choisit dans ses actions légales et clique par le protocole Minecraft. La validation du menu et du moteur reste la même pour les bots et les joueurs. L’administrateur peut fournir une décision à la place de la politique du bot, dans les limites de son tour et de ses actions légales.

Le menu **Diagnostics du moteur** conserve le parcours suivant.

`SimulationRun` possède un `GameSession` et une horloge simulée. Un bot reçoit les actions et cibles légales de son participant, les événements publics et ses événements privés. Il renvoie une décision que le moteur valide à nouveau. Le laboratoire cadence ce moteur sur le thread du serveur. Le mode avec joueur adapte le Journal existant au moteur simulé sans passer par les opérations d’arène ou de statistiques du contrôleur réel.

Le catalogue de scénarios pilote ce même moteur avec des séquences déterministes. Les presets sont des configurations immuables pendant l’exécution. Les rapports sauvegardent une copie du preset, la seed et la trace, dans des fichiers séparés des données réelles. Voir [le guide du laboratoire](docs/LABORATOIRE.md).

## Vérification

Les tests JUnit 5 ciblent les règles sans serveur. La tâche `engineTest` peut fonctionner sans résoudre Paper ; `test` et `build` couvrent l'ensemble du projet et nécessitent la dépendance Paper. Voir [VALIDATION.md](docs/VALIDATION.md) pour distinguer les résultats obtenus des parcours serveur non exécutés.
