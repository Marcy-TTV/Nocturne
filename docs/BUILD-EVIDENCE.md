# Preuves de compilation et d'installation

Environnement réellement utilisé : Oracle JDK **25.0.5.0.3**, Gradle **9.8.2**, Linux x86-64.
Les archives et le wrapper Gradle ont été vérifiés avec leurs SHA-256 officiels. L'archive Oracle versionnée utilisée par `tools/setup-cloud.sh` a été téléchargée intégralement et vérifiée ; son SHA-256 correspond au JDK installé.

```sh
cd /workspace/Loup-Garou-Marcy
bash tools/setup-cloud.sh
```

La réexécution conserve les outils déjà installés, vérifie leurs versions, puis exécute les vérifications suivantes :

| Vérification réelle | Résultat |
|---|---|
| `./gradlew --version` | Gradle 9.8.2, Java 25.0.5.0.3 |
| `./gradlew engineTest` | 68 tests exécutés, 0 échec, 0 erreur, 0 ignoré |
| `./gradlew build` | Échec de résolution de `io.papermc.paper:paper-api:26.3.build.+` : HTTP 403 sur `repo.papermc.io` |

Le script termine donc avec un code **1**, provenant de la compilation complète bloquée. Les tests du moteur ont compilé et exécuté le vrai code Java indépendant de Paper. Ils ne valident pas les inventaires, dialogues, entités ni l'exécution Minecraft.

Les journaux complets locaux sont conservés dans `build/reports/setup-repeat.log` et `build/reports/paper-build-blocked.log` ; les rapports JUnit sont dans `build/test-results/engineTest/` et `build/reports/tests/engineTest/index.html`. Le dossier `build/` est ignoré par Git.

Aucun JAR de plugin ni faux JAR contenant des API simulées n'a été produit. Aucun serveur Paper n'a été démarré. La branche officielle `PaperMC/Paper` confirme Minecraft/API 26.3 avec le canal stable ; le numéro exact de l'artefact reste à résoudre et verrouiller après application des domaines Paper dans les paramètres de l'environnement.

Dernière validation après les corrections finales : `source tools/cloud-env.sh; ./gradlew engineTest --offline` a réussi avec **72 tests** (33 de session, 7 de résolution nocturne, 9 de votes, 14 de victoire, 9 d’allocation). Zéro échec, erreur ou test ignoré. Le moteur était gelé lors de cette exécution finale. Les résultats XML correspondants sont ceux présents dans `build/test-results/engineTest/`.
