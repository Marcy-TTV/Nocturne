# NOCTURNE | LOUP-GAROU

Plugin Minecraft de déduction sociale automatisé en français pour serveur dédié Paper (1.21.x / 26.3, Java 25) : parties de 6 à 24 participants, dix rôles originaux, interactions complètes par menus graphiques et zéro commande requise pour les joueurs.

Chaque joueur interagit via son **Journal de Nocturne** (boussole). Les administrateurs disposent du panneau `/nocturne admin` pour configurer et lancer la partie, et de `/nocturne test` pour exécuter des tests de validation avec des clients Minecraft simulés.

---

## Fonctionnalités Principales

- **Moteur de règles pur Java :** Entièrement déterministe, reproductible avec graine (seed), testable sans dépendance à Minecraft.
- **10 Rôles complets :** Villageois, Loup-Garou, Voyante, Sorcière (potions de vie et de mort), Salvateur, Chasseur, Cupidon, Corbeau, Loup-Garou Blanc et Bouffon.
- **Système de vote interactif :** Vote de jour public par clic gauche direct sur l'avatar du joueur ou via l'interface du Journal, avec départage par le Capitaine en cas d'égalité.
- **Vote nocturne de la meute :** Partage en temps réel des votes entre les membres de la meute dans leur inventaire privé.
- **Gestion d'arène dédiée :** Génération automatique par lots du village dans un monde dédié (`nocturne_arena`) sans altérer le monde principal, ou utilisation d'emplacements personnalisés.
- **Préservation des états :** Sauvegarde et restitution atomique de l'inventaire, de la vie, de la faim et des effets de chaque joueur avant et après la partie.
- **Pack de ressources optionnel :** Modèles 32×32 pixel art inclus, avec repli automatique sur les items vanilla pour les joueurs sans pack.

---

## Prérequis et Installation

### Prérequis
- **Serveur Minecraft :** Paper 26.3+ (Minecraft 1.21.x).
- **Java :** JDK 25 LTS ou supérieur.
- **Aucune dépendance externe requise :** Pas besoin de ProtocolLib, Citizens, WorldGuard ou PlaceholderAPI.

### Installation
1. Compilez le projet ou récupérez le fichier JAR produit dans `build/libs/Nocturne-1.0.0-dev.jar`.
2. Déposez le fichier `.jar` dans le dossier `plugins/` de votre serveur Paper (serveur éteint).
3. Démarrez le serveur.
4. Connectez-vous avec les permissions d'administration (`nocturne.admin` ou opérateur) et tapez `/nocturne admin`.
5. Dans l'onglet **Arène**, générez le village Nocturne (`nocturne_arena`) ou définissez vos propres emplacements.
6. Invitez vos joueurs à rejoindre le lobby !

---

## Compilation et Tests

Le projet utilise **Gradle** (Kotlin DSL) avec Java 25.

```powershell
# Exécuter les tests du moteur pur (indépendants de Bukkit)
.\gradlew.bat engineTest

# Exécuter l'ensemble de la suite de tests (104 tests)
.\gradlew.bat test

# Compiler le plugin et produire le JAR
.\gradlew.bat build
```

Pour les utilisateurs Windows disposant du JDK local dans `.tools/`, le script utilitaire `compiler.bat` configure automatiquement l'environnement et lance la compilation.

---

## Configuration et Fichiers

Les données et réglages sont stockés dans le dossier `plugins/Nocturne/` :

| Fichier | Description |
|---|---|
| `config.yml` | Règles de jeu, durées des phases, affichage et ambiance |
| `roles.yml` | Distribution et effectifs de chaque rôle |
| `messages_fr.yml` | Textes, annonces et descriptions en français (format MiniMessage) |
| `arenas.yml` | Configuration du monde et des coordonnées des sièges |
| `stats.yml` | Statistiques globales par joueur (parties, victoires, votes) |
| `player_state.yml` | Sauvegarde atomique des inventaires pour restauration sécurisée |

---

## Documentation Complète

- [Architecture et organisation des packages](ARCHITECTURE.md)
- [Guide de développement (Ajouter un rôle, un pouvoir, une règle)](DEVELOPMENT.md)
- [Règles du jeu et spécification des rôles](GAMEPLAY.md)
- [Guide d'administration](ADMIN.md)
- [Laboratoire de simulation et bots connectés](docs/BOTS-CONNECTES.md)
- [Historique des versions](CHANGELOG.md)
