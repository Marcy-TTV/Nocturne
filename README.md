# NOCTURNE | LOUP-GAROU

Plugin Minecraft de déduction sociale automatisé en français pour serveur Paper **26.3** (Java **25**) : parties de 6 à 24 participants, dix rôles originaux, interactions complètes par menus graphiques et intégration aussi bien sur serveur dédié que sur serveur multi-modes.

Sur un serveur dédié (`dedicated-auto-join: true`, valeur par défaut), chaque joueur rejoint automatiquement le lobby à la connexion et interagit via son **Journal de Nocturne** (boussole), sans aucune commande requise. Sur un serveur multi-modes (`dedicated-auto-join: false`), les joueurs entrent et sortent librement via `/nocturne join` et `/nocturne leave` (ou `/lg join` / `/lg leave`). Les administrateurs (`nocturne.admin`) disposent de `/nocturne admin` pour configurer et superviser la partie, et de `/nocturne test` pour lancer les diagnostics du moteur ou des parties avec clients Minecraft automatisés.

## Nocturne V9.1 sur Windows

- **Visite et partie locale authentifiée** avec `Lancer-Nocturne-V9.1.bat`, sur `127.0.0.1:25598`.
- **Essai en solo avec des clients de test**, dans une instance distincte, avec `Lancer-Nocturne-V9.1-Test.bat`, sur `127.0.0.1:25599`. Tapez `op VOTRE_PSEUDO` dans la console puis `/nocturne test` en jeu.

Le Journal s’ouvre avec la boussole. En mode Spectateur, utilisez `/nocturne journal`. Les deux lanceurs utilisent une copie de la sauvegarde approuvée de Lemon-Fox. Consultez les [coordonnées, conditions d’utilisation et instructions d’installation de l’arène](docs/v9/epic-medieval-village.md).

Le [rapport de validation V9.1](docs/v9.1/validation.md) identifie le JAR livré et les scénarios joués sur Paper.

---

## Fonctionnalités Principales

- **Moteur de règles pur Java :** Entièrement déterministe, reproductible avec graine (seed), validé de façon autonome sans dépendance à Minecraft ainsi que par des campagnes de simulation de 1 000 et 10 000 parties.
- **10 Rôles complets :** Villageois, Loup-Garou, Voyante, Sorcière (potions de vie et de mort), Salvateur, Chasseur, Cupidon, Corbeau, Loup-Garou Blanc et Bouffon.
- **Système de vote interactif :** Vote de jour public par clic gauche direct sur l'avatar d'un participant vivant visible ou via l'interface du Journal, avec départage par le Capitaine en cas d'égalité.
- **Vote nocturne de la meute :** Partage en temps réel des sélections entre les membres de la meute dans leur menu privé (`Choix de : …`) et fenêtre de révision collective.
- **Gestion d'arène dédiée :** Génération automatique par lots du village dans un monde dédié (`nocturne_arena`) avec sécurisation par barrières invisibles, sans altérer le monde principal, ou utilisation d'emplacements personnalisés.
- **Préservation atomique des états :** Sauvegarde et restitution durable de l'inventaire, du mode de jeu, de la vie, de la faim et des effets de chaque joueur (`player_state.yml`), y compris après déconnexion en cours de partie.
- **Sécurité de production :** Pont HTTP de bots connectés désactivé par défaut en production (`connected-bots.enabled: false` : aucun port local ouvert ni jeton écrit sur disque), activé automatiquement sur l'instance locale de test via `Lancer-serveur-test.bat` (`-Dnocturne.localOfflineBots=true`).
- **Pack de ressources optionnel :** Modèles 32×32 pixel art inclus (10 rôles + modèles d'actions `nocturne:vote` et `nocturne:power`), avec repli automatique sur les items vanilla pour les joueurs sans pack.

---

## Commandes et Permissions

| Commande | Alias | Permission | Description |
|---|---|---|---|
| `/nocturne join` | `/lg join` | Tous les joueurs | Rejoindre le lobby Nocturne (ou reprendre sa place) |
| `/nocturne leave` | `/lg leave` | Tous les joueurs | Quitter Nocturne et restaurer son inventaire et son monde d'origine |
| `/nocturne journal` | `/lg journal` | Joueurs rattachés à Nocturne | Retrouver le Journal, y compris en mode Spectateur |
| `/nocturne admin` | `/lg admin` | `nocturne.admin` (OP par défaut) | Ouvrir le panneau d'administration (reste ouvert pendant les transitions de phase) |
| `/nocturne test` | `/lg test` | `nocturne.admin` (OP par défaut) | Ouvrir le lanceur de bots connectés (si activé) ou le laboratoire de diagnostics |

---

## Prérequis et Installation

### Prérequis
- **Serveur Minecraft :** Paper **26.3** (`26.3.build.242-stable` ou compatible).
- **Java :** JDK **25** LTS ou supérieur.
- **Aucune dépendance externe requise :** Pas besoin de ProtocolLib, Citizens, WorldGuard ou PlaceholderAPI.

### Installation
1. Compilez le projet (`compiler.bat` ou `.\gradlew.bat build`) afin d'obtenir `build/libs/Nocturne-1.0.0-dev.jar`.
2. Déposez le fichier `.jar` dans le dossier `plugins/` de votre serveur Paper (serveur éteint).
3. Démarrez le serveur. Sur un serveur multi-modes, passez `dedicated-auto-join: false` dans `plugins/Nocturne/config.yml`.
4. Connectez-vous avec la permission `nocturne.admin` (ou opérateur) et exécutez `/nocturne admin`.
5. Dans l'onglet **Arène**, générez le village Nocturne (`nocturne_arena`) ou définissez vos propres emplacements.
6. Invitez vos joueurs à rejoindre le lobby (automatiquement à la connexion, ou via `/nocturne join`) !

---

## Compilation et Tests

Le projet utilise **Gradle** (Kotlin DSL) avec Java 25.

```powershell
# Exécuter les tests du moteur pur (indépendants de Paper/Bukkit)
.\gradlew.bat engineTest

# Exécuter l'ensemble de la suite Java (moteur, campagnes 1 000 & 10 000 parties, YAML, transport, GUI)
.\gradlew.bat test

# Compiler le plugin et produire build/libs/Nocturne-1.0.0-dev.jar
.\gradlew.bat build
```

Sous Windows, double-cliquez sur `Lancer-serveur-test.bat`, puis rejoignez `127.0.0.1:25576` dans Minecraft Java 26.3. Le lanceur cherche Java 25 dans `.tools/`, `JAVA_HOME`, `PATH` et les environnements Java des installations JetBrains. Dans la console, tapez `op VOTRE_PSEUDO` pour accéder à `/nocturne admin`. Pour un essai avec des bots, lancez également `Lancer-bots.bat` et utilisez `/nocturne test`. L’instance locale accepte 30 connexions, dont jusqu’à 24 bots et un administrateur spectateur. Pour compiler depuis un JDK 25 local dans `.tools/`, utilisez `compiler.bat`.

---

## Configuration et Fichiers

Les données et réglages sont stockés dans le dossier `plugins/Nocturne/` :

| Fichier | Description |
|---|---|
| `config.yml` | Mode d'entrée (`dedicated-auto-join`), pont de test (`connected-bots.enabled`), règles, durées et ambiance |
| `roles.yml` | Distribution active et paliers `presets` configurables (6 à 24 joueurs) |
| `messages_fr.yml` | Textes, canaux de chat, annonces et descriptions en français (format MiniMessage) |
| `arenas.yml` | Configuration du monde et des coordonnées des sièges |
| `stats.yml` | Statistiques globales par joueur (présents et hors ligne) et audit interne des tirages |
| `player_state.yml` | Sauvegarde atomique des états joueurs pour restauration sécurisée |

---

## Documentation Complète

- [Architecture et organisation des packages](ARCHITECTURE.md)
- [Guide de développement (Ajouter un rôle, un pouvoir, une règle)](DEVELOPMENT.md)
- [Règles du jeu et spécification des rôles](GAMEPLAY.md)
- [Guide d'administration](ADMIN.md)
- [Laboratoire de simulation et bots connectés](docs/BOTS-CONNECTES.md)
- [État de validation et recette](docs/VALIDATION.md)
- [Historique des versions](CHANGELOG.md)
