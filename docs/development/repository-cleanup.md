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

Les résultats de compilation depuis un clone vierge, des suites de tests et des contrôles des lanceurs sont consignés ici après exécution, avant l’intégration dans `main`.
