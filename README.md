# NOCTURNE | LOUP-GAROU

**Mise à jour du 4 novembre 2026 :** compilation Windows réussie avec Java 25 et Paper API `26.3.build.242-stable`. JAR : `build/libs/Nocturne-1.0.0-dev.jar`. Les 72 tests passent dans chacune des suites `test` et `engineTest`. Pour recompiler sur ce poste, lancer `compiler.bat`. Les mentions de compilation bloquée ci-dessous décrivent l'ancien environnement cloud ; le chargement sur serveur et le multijoueur restent à vérifier.

Plugin de déduction sociale en français pour un serveur Minecraft Java dédié : une partie à la fois, de 6 à 24 participants, dix rôles et des interactions par menus. Le joueur utilise son **Journal de Nocturne**. Les administrateurs ouvrent `/nocturne admin` pour gérer la partie et `/nocturne test` pour [jouer avec des clients Minecraft automatisés](docs/BOTS-CONNECTES.md).

Cette version **1.0.0-dev** vise **Paper 26.3 et Java 25**, avec Gradle Kotlin DSL et JUnit 5. **72 tests du moteur passent ; le plugin Paper complet n’est pas encore compilé**, car le dépôt de dépendances est bloqué par la politique réseau. Aucun JAR installable ni essai serveur n’est livré comme validé. La disponibilité de cette version de Paper, la résolution de son API et l'exécution sur serveur sont des vérifications distinctes : consulter [les résultats de validation](docs/VALIDATION.md) avant d'installer. Une compilation ou des tests du moteur ne constituent pas une validation multijoueur.

## Première partie

1. Préparer un serveur Paper correspondant à la version effectivement prise en charge et le lancer avec Java 25.
2. Compiler avec `./gradlew clean build` (Windows : `gradlew.bat clean build`), puis copier le JAR de `build/libs/` dans `plugins/`. Le serveur doit être arrêté pendant le remplacement du JAR.
3. Redémarrer le serveur, se connecter comme administrateur et ouvrir `/nocturne admin`.
4. Dans **Gestion de l'arène**, générer le monde dédié `nocturne_arena`, ou sélectionner les emplacements d'une carte personnalisée. Attendre la fin de la génération.
5. Faire connecter les joueurs. Ils ouvrent leur Journal par clic droit, consultent les règles et indiquent qu'ils sont prêts.
6. Choisir une présélection correspondant au nombre de participants. Vérifier la somme des rôles et les diagnostics, puis lancer depuis le panneau.
7. Les rôles sont privés. Les nuits, pouvoirs, élections et votes s'enchaînent automatiquement. Le Journal donne accès aux actions disponibles ; pendant les votes publics, le clic sur un avatar dispose d'une alternative par menu.

Pour le détail : [installation](INSTALLATION.md), [règles et rôles](GAMEPLAY.md), [administration](ADMIN.md), [architecture](ARCHITECTURE.md), [changements](CHANGELOG.md).

## Configuration et données

Le plugin utilise `plugins/Nocturne/` :

| Fichier | Contenu |
| --- | --- |
| `config.yml` | Règles générales, durées et présentation |
| `roles.yml` | Quantités de chaque rôle |
| `messages_fr.yml` | Messages français modifiables |
| `arenas.yml` | Monde et emplacements |
| `stats.yml` | Statistiques par UUID et audit des tirages après la fin |
| `player_state.yml` | États Minecraft d’origine réservés à la restauration |

Les réglages qui influencent une partie se préparent au lobby. Sauvegarder ce dossier avant une mise à jour. Une partie en cours n’est pas reprise après un arrêt du serveur : les joueurs repartent d’un lobby propre. L’état Minecraft d’origine est enregistré avant de remplacer l’inventaire ; après une interruption, la prochaine connexion tente sa restauration avant l’entrée au lobby. Ne pas supprimer `player_state.yml` tant que des états restent à restituer.

## Développement

Java 25 et l'accès aux dépôts Maven déclarés dans `build.gradle.kts` sont nécessaires. Le wrapper utilise sa distribution Gradle avec vérification de somme de contrôle. Les tests du moteur sont indépendants de Bukkit et n'ont pas besoin d'un serveur Minecraft.

```sh
./gradlew test
./gradlew build
```

Le dépôt n'a pas besoin de Citizens, WorldGuard, ProtocolLib, PlaceholderAPI ou d'un plugin vocal. Folia n'est pas pris en charge. Aucune intégration Discord ne coupe les microphones ; organiser le vocal séparément si souhaité.

## Ressources et inspirations

Un [pack facultatif original](resource-pack/README.md) fournit les dix icônes de rôles, le vote et le pouvoir en pixel art 32 × 32, avec aperçu. Le ZIP est livré sous `build/distributions/Nocturne-resource-pack.zip` et se reconstruit par `python3 tools/build-resource-pack.py`. Son format déclaré est 97.1 ; le chargement client reste à tester. Les modèles de rôle ne sont proposés qu’après confirmation de chargement du pack ; les objets et textes vanilla restent le repli. Voir [la validation](docs/VALIDATION.md).

L'expérience de Léo Melki et Shytoos sur [LoupGarou](https://github.com/leomelki/LoupGarou) constitue une inspiration de gameplay et d'ergonomie. L'architecture, les textes et le code de ce dépôt sont développés séparément : aucun code Java ni ressource de ce projet de référence n'est redistribué ici. Sa licence CC BY-NC ne confère pas une licence à ce nouveau dépôt ; aucune nouvelle licence de distribution n'est choisie dans ce travail.
