# Architecture Technique — Loup-Garou Nocturne

Ce document détaille l'organisation des packages, les responsabilités de chaque module et les principes directeurs de conception du plugin **Nocturne**.

---

## 1. Principes Directeurs

### Découplage strict entre Moteur et Plateforme Minecraft
Le cœur logique du jeu ne dépend d'aucune classe Bukkit ou Paper. Il est isolé dans les packages `game` (hors `GameController`), `role`, `player.Participant`, `game.action`, `game.vote` et `game.win`. Cette séparation permet :
- L'exécution de tests unitaires ultra-rapides sans charger de mock lourd de serveur (`engineTest`).
- Le déterminisme total via une graine pseudo-aléatoire (`seed`), permettant de rejouer exactement une partie.
- L'exécution de simulations et de scénarios de test avec des bots sans lancer de serveur Paper.

### Validation par Jetons d'Action (`ActionToken`)
Toute interaction initiée par un joueur (depuis un menu ou un clic dans le monde) est validée par un `ActionToken(sessionId, revision)`. Si la phase change ou si le tour expire, le token devient instantanément invalide, empêchant toute action hors délai ou désynchronisée.

---

## 2. Organisation des Packages

```
fr.marcy.nocturne/
├── bootstrap/            # Cycle de vie Paper (onEnable, onDisable)
│   └── NocturnePlugin
├── command/              # Exécution et auto-complétion des commandes
│   └── NocturneCommand
├── listener/             # Écouteurs d'événements Bukkit (clics, chat, mouvements)
│   └── GameListener
├── game/                 # Moteur de règles et pont Bukkit
│   ├── GameSession       # Moteur déterministe central (Headless)
│   ├── GameController    # Adaptateur Paper (Scheduler, HUD, Spectateurs, Téléportation)
│   ├── GamePhase         # États du cycle de jeu
│   ├── PhaseController   # Machine à états finis des phases
│   ├── GameRules         # Configuration immuable de session
│   ├── NightTurn         # Séquençage des tours nocturnes
│   ├── ActionToken       # Jeton de validité d'action
│   ├── ActionType        # Types d'actions autorisées
│   ├── GameEvent         # Événements privés et publics émis par le moteur
│   ├── action/           # Résolution des pouvoirs de nuit et causes de mort
│   │   ├── NightActionResolver
│   │   └── DeathCause
│   ├── vote/             # Gestionnaire de bulletins et majorités
│   │   └── VoteManager
│   └── win/              # Évaluation des conditions de victoire
│       ├── WinConditionEvaluator
│       └── GameResult
├── role/                 # Définition des rôles et algorithme de distribution
│   ├── Camp              # Camps (VILLAGE, WOLVES, NEUTRAL)
│   ├── Role              # Définition immuable d'un rôle
│   ├── RoleId            # Identifiants des dix rôles
│   ├── RoleRegistry      # Registre officiel des rôles
│   └── RoleAssignmentService # Validation et tirage déterministe
├── player/               # Modèles de joueurs et sauvegarde d'état
│   ├── Participant       # État en partie d'un joueur (rôle, vie, potions, votes)
│   ├── PlayerSnapshot    # Instantané de l'état vanilla (inventaire, vie, faim)
│   └── SnapshotStore     # Persistance disque YAML des inventaires sauvegardés
├── gui/                  # Interfaces graphiques et menus inventaires
│   ├── GuiMenu           # Conteneur d'inventaire interactif sécurisé
│   ├── PlayerMenu        # Journal de Nocturne et choix de cibles
│   ├── AdminMenu         # Panneau de configuration administrateur
│   ├── AdminDialogs      # Dialogues de confirmation et curseurs
│   ├── RolePresentation # Icônes et cosmétiques visuels des rôles
│   ├── SimulationMenu    # Interface du laboratoire de test
│   └── ConnectedBotMenu  # Interface de gestion des bots connectés
├── world/                # Gestion des mondes et arènes
│   └── ArenaManager      # Génération délimitée et emplacements de sièges
├── presentation/         # Affichage textuel, titres et localisation
│   └── MessageService    # Traduction MiniMessage et Adventure
├── persistence/          # Statistiques et traces d'audit
│   └── StatsService      # Enregistrement des victoires et audits de tirage
├── config/               # Gestion des configurations YAML
│   └── ConfigService     # Chargement et sauvegarde atomique
├── connected/            # Liaison avec les clients Minecraft automatisés
│   ├── ConnectedBots     # Gestionnaire des connexions bots
│   ├── BotBridge         # Protocole local de communication
│   └── preset/           # Profils et configurations des bots
└── simulation/           # Laboratoire de simulation et scénarios
    ├── SimulationLab     # Orchestrateur du lab
    ├── engine/           # Moteur d'exécution simulé
    ├── preset/           # Sauvegarde des presets de simulation
    ├── report/           # Rapports d'exécution
    └── scenario/         # Catalogue de scénarios déterministes
```

---

## 3. Flux de Données et Cycle de Jeu

### Cycle d'une Session de Jeu
```mermaid
stateDiagram-v2
    [*] --> LOBBY : Initialisation
    LOBBY --> ROLE_REVEAL : Start (Vérification effectif & rôles)
    ROLE_REVEAL --> NIGHT_TRANSITION : Fin du reveal
    NIGHT_TRANSITION --> NIGHT_ACTIONS : Nuit tombe
    NIGHT_ACTIONS --> DAWN : Tous les acteurs ont agi ou timeout
    DAWN --> DEATH_RESOLUTION : Résolution des attaques
    DEATH_RESOLUTION --> MAYOR_ELECTION : Nuit 1 (si >= 3 vivants)
    DEATH_RESOLUTION --> DAY_DISCUSSION : Nuits suivantes
    MAYOR_ELECTION --> DAY_DISCUSSION : Élection validée
    DAY_DISCUSSION --> DAY_VOTE : Fin de discussion
    DAY_VOTE --> TIE_BREAK : Égalité (si Capitaine vivant)
    DAY_VOTE --> DEATH_RESOLUTION : Condamné désigné
    TIE_BREAK --> DEATH_RESOLUTION : Choix du Capitaine
    DEATH_RESOLUTION --> NIGHT_TRANSITION : Pas de vainqueur
    DEATH_RESOLUTION --> GAME_END : Condition de victoire satisfaite
    GAME_END --> LOBBY : Restauration et retour lobby
```

### Sécurité et Intégrité des Données
1. **Restauration de l'état vanilla :** Lorsqu'un joueur rejoint la partie, son inventaire, sa barre de faim, sa vie, ses niveaux et ses effets sont sauvegardés dans `player_state.yml` avant de vider son inventaire. À la sortie ou en cas d'interruption du serveur, cet état est fidèlement restauré dès sa prochaine connexion.
2. **Confidentialité des informations :**
   - Les identités secrètes ne sont envoyées qu'au joueur concerné (`GameEvent` avec `recipient` nominatif).
   - Les votes de meute ne sont diffusés qu'aux membres vivants de la meute.
   - Les menus d'administration n'affichent jamais les rôles secrets pendant une partie active.
