# Dépôt public V9.1

Le nettoyage part de `3c67f4c6e35f8ee3aa0f45b6c4c195fd4a2350f7`, la livraison V9.1. Il porte sur la présentation, les guides et le suivi Git. Les sources de production, les ressources du plugin, les fichiers Gradle et le pack restent identiques à cette référence. Un test conserve ses assertions et lit désormais `server.example.properties` au lieu du fichier privé `server.local.properties`.

## Organisation

- `src/` : plugin et tests Java.
- `resource-pack/` : icônes et bande-son embarquées.
- `gradle/`, `gradlew`, `gradlew.bat` : compilation reproductible par wrapper et dépendances verrouillées.
- `tools/` : générateurs de ressources et worker de clients Minecraft, avec exemples de configuration.
- `docs/guides/`, `docs/development/`, `docs/testing/` : guides actuels.
- `docs/history/`, `docs/v9/`, `docs/v9.1/` : preuves et décisions historiques conservées.
- `docs/images/` : captures de jeu utilisées sur la page d’accueil et leurs crédits.

## Ce qui reste local

Les raccourcis Windows propres au poste, leurs scripts de préparation, les configurations locales des bots, les anciens prototypes d’arène et le kit de suivi du mainteneur ne sont plus suivis. Ils sont conservés sur disque à leurs emplacements d’origine et couverts par `.gitignore`. Le wrapper `gradlew.bat` reste suivi.

Une copie indépendante des fichiers retirés, accompagnée de leurs empreintes SHA-256, a été faite dans le répertoire utilisateur du mainteneur avant leur retrait de l’index. Le suivi de reprise `nocturne-ai/STATE.md` est conservé et actualisé localement. Une nouvelle installation utilise les guides publics, sans dépendre de ces outils privés.

Les serveurs locaux, comptes, jetons et mondes restent hors dépôt. La carte Lemon-Fox n’est ni ajoutée au dépôt ni incluse dans le JAR. Aucun changement de licence ou de visibilité n’est effectué. L’historique et les anciennes branches sont conservés ; le retrait de fichiers de l’arbre actuel ne les efface pas des anciens commits.

## Validation

Validation exécutée avant intégration dans `main`, depuis un clone Git local indépendant (`git clone --no-local`), sans lanceurs ni configurations privées. Référence testée : `303f616` ; les seules modifications suivantes concernent ce compte rendu.

| Contrôle | Résultat |
|---|---|
| `gradlew.bat --no-daemon --console=plain build engineTest` | Réussi, Gradle 9.8.2 / JBR 25.0.4.1. Dépendances résolues avec le cache utilisateur Gradle existant. |
| Suite Java `test` | 240 tests, aucun échec, erreur ou cas ignoré. |
| Suite autonome `engineTest` | 157 tests, aucun échec, erreur ou cas ignoré. Ce sous-ensemble réexécute des tests du moteur. |
| `pnpm install --frozen-lockfile` puis `node --test client.test.cjs` dans le clone | pnpm 10.16.1, Node 26.13.1 ; 10 tests réussis, aucun ignoré. |
| Liens Markdown locaux | Toutes les cibles correspondent à des fichiers suivis. |
| Fichiers privés conservés | Empreintes identiques pour les 71 fichiers archivés hors STATE ; STATE actualisé séparément. |
| Lanceur V9.1 authentifié et lanceur V9.1 de test | Préparation réelle des deux `.bat` avec `-PrepareOnly`, répertoire utilisateur isolé ; démarrage de leur script PowerShell inchangé sur les ports 25605 et 25606, puis arrêt `stop`, code 0. |
| Instances personnelles existantes | Serveurs sur 25598 et 25599 laissés actifs ; aucun remplacement de leur JAR ou configuration. |
| Périmètre du jeu | Aucun diff dans `src/main/`, les assets du pack ou les fichiers Gradle par rapport à la livraison V9.1. |
| Secrets et cartes | Aucun secret détecté par recherche de signatures de clés privées et jetons courants dans les fichiers suivis ; aucune sauvegarde de carte ni archive de monde suivie dans l’arbre livré. |

Le JAR du clone est `build/libs/Nocturne-1.0.0-dev.jar`, SHA-256 `e740df768067604139dcaa2bb288b53be80dd2498c1986e8065cacd899ba92d5`. Ses classes sont identiques à celles du JAR V9.1 précédemment validé. Les différences de ressources se limitent aux fins de ligne CRLF/LF du checkout, y compris dans le pack embarqué : les 73 entrées du pack sont équivalentes après normalisation des fins de ligne. Les sons et textures n’ont pas changé. Le JAR n’est donc pas présenté comme une reproduction binaire identique.

Le premier build du clone avait exposé un test dépendant de `server.local.properties` (239 tests réussis sur 240). Le modèle a été conservé publiquement sous `server.example.properties` et le chemin du test adapté, sans retirer ni affaiblir ses assertions. La suite complète ci-dessus a ensuite réussi.

Les lanceurs fixent déjà leurs paramètres Runtime et Port : une première tentative de les surcharger a été refusée avant démarrage. La recette finale utilise donc la préparation des `.bat` dans un répertoire utilisateur isolé, puis leur script pour le démarrage sur des ports libres. Un chemin de recette trop long pour la copie Windows des bibliothèques Paper a aussi été remplacé par un chemin court. Les fichiers des lanceurs n’ont pas été modifiés.

Les captures existantes et les [preuves de jeu V9.1](../v9.1/validation.md) restent les références pour le gameplay et le rendu. Ce nettoyage ne rejoue pas une recette visuelle ni une partie multijoueur : il valide la compilation publique et le fonctionnement des lanceurs préservés. Les journaux techniques et les copies de serveurs de cette recette restent locaux.
