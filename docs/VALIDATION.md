# État de validation

## Compilation locale Windows du 4 novembre 2026

La compilation complète a réussi avec Temurin Java 25.0.5+8 et Gradle 9.8.2 : `gradlew.bat build engineTest --write-locks`. Paper API `26.3.build.242-stable` est résolu et verrouillé. Le filtre du dépôt Paper inclut désormais `net.md-5`, requis par sa dépendance BungeeCord Chat. Le JAR est disponible sous `build/libs/Nocturne-1.0.0-dev.jar`. Les suites `test` et `engineTest` passent chacune leurs 72 tests. Aucun chargement sur serveur ni test multijoueur n'a été effectué. Les blocages de compilation décrits ci-dessous concernent l'environnement cloud précédent.

Pour recompiler sur ce poste : `compiler.bat` utilise le JDK local dans `.tools/`.

Ce document distingue le code livré, les vérifications exécutées et les vérifications encore nécessaires. Un état « non exécuté » n'est pas un succès.

## Cible et compilation

- Cible demandée : Minecraft Java / Paper **26.3**, Java **25**.
- La branche officielle `PaperMC/Paper` indique `mcVersion=26.3`, `apiVersion=26.3` et le canal `STABLE`. La documentation officielle consultée via ses sources GitHub confirme les coordonnées demandées.
- La version initiale `26.3.build.+` n’a toutefois pas été résolue : aucun artefact exact n’a été obtenu ni validé. Elle ne constitue pas un verrou de dépendance reproductible.
- JDK installé : Oracle **25.0.5.0.3**, build `25.0.5.0.3+1-LTS-2`, avec SHA-256 officiel vérifié, sous `/workspace/.tools/jdk-25.0.5.0.3`. Gradle **9.8.2** et le wrapper disposent de leurs sommes de contrôle officielles vérifiées.
- L'environnement disposait initialement seulement d'un runtime Java 21 et d'un dépôt vide.
- Les accès à `repo.papermc.io`, `docs.papermc.io`, `fill.papermc.io` et `artifactory.papermc.io` étaient refusés par la politique réseau ; les ajouts ont été enregistrés dans le brouillon de configuration, sans preuve d’application au runtime.
- Les champs `install_script` et `start_skill` ont également été sauvegardés. Le résultat confirme la persistance du brouillon et exige sa publication ; il ne confirme ni application réseau ni publication. Les preuves du script rejoué figurent dans [BUILD-EVIDENCE.md](BUILD-EVIDENCE.md).

| Vérification | Résultat actuellement documenté |
| --- | --- |
| Installation du JDK 25 et de Gradle | Réussie : Oracle 25.0.5.0.3 et Gradle 9.8.2 |
| Référence officielle à Paper 26.3 | Confirmée dans la branche officielle ; artefact non téléchargé |
| Résolution et verrouillage de Paper API | Bloqués : HTTP 403 du proxy vers `repo.papermc.io` |
| `source tools/cloud-env.sh; ./gradlew engineTest` | Réussite : **72 tests**, 0 échec, 0 ignoré, compilation moteur Java 25 |
| `./gradlew test` | Non exécuté séparément ; la résolution Paper bloque le build complet |
| `source tools/cloud-env.sh; ./gradlew build` | Échec à `:compileJava` : résolution de Paper refusée, HTTP 403 |
| JAR installable obtenu | Aucun : compilation complète bloquée |
| Chargement sur serveur Paper réel | Non exécuté à ce stade |
| Partie complète avec huit clients | Non exécutée |
| Restauration persistante après interruption | Code `SnapshotStore` et `player_state.yml` livré, capture durable avant remplacement d’inventaire ; parcours Paper non exécuté |
| Dialogs natifs Minecraft | Code intégré pour confirmations, cases à cocher et curseurs des durées et paramètres généraux ; compilation/API et client non vérifiés |
| Pack de ressources original 97.1 | ZIP livré ; intégrité ZIP, JSON, 12 PNG 32 × 32 et aperçu 128 × 128 vérifiés, reconstruction identique ; client non testé |

## Pack original

`build/distributions/Nocturne-resource-pack.zip` contient les dix rôles et deux actions. SHA-1 : `9209327a6fc1ebc0707eaace21b29a9baec1ad14`. Deux reconstructions donnent le même SHA-256 : `ea6c583c3670572c978af1116b7423027d893a01304bfff49bc3bd2a9b26a81e`. Les JSON et PNG ont été contrôlés ; `pack.mcmeta` déclare `[97, 1]` comme limites minimale et maximale. La liaison des modèles de rôle est codée seulement après l’événement `SUCCESSFULLY_LOADED`, avec repli vanilla autrement. Ni l’API Paper de cette liaison ni son rendu client n’ont été vérifiés par compilation complète ou test serveur.

## Vérifications reproductibles

Depuis la racine du dépôt, avec Java 25 (dans cet environnement cloud, exécuter d’abord `source tools/cloud-env.sh`) :

```sh
./gradlew engineTest
./gradlew test
./gradlew clean build
```

`engineTest` compile et exécute les tests du moteur sans résoudre l'API Paper. Il ne valide ni l'adaptateur Minecraft ni le JAR du plugin. Les rapports se trouvent dans `build/test-results/engineTest/` et `build/reports/tests/engineTest/`. Les rapports de `test` utilisent les répertoires correspondants sous `test`.

La tâche de compilation complète nécessite Paper et toutes ses dépendances. Une dépendance inaccessible n'autorise pas à remplacer Paper par des classes factices ou à déclarer le plugin compilé. Une API provenant d'une autre version ne prouverait pas la compatibilité 26.3.

## Recette serveur à effectuer

Avec un serveur Paper de la version validée et des clients compatibles :

1. Vérifier l'activation sans exception et la création des fichiers YAML.
2. Ouvrir l'administration et générer l'arène ; contrôler les 24 points distincts.
3. Connecter huit joueurs, ouvrir leurs Journaux et les déclarer prêts sans commandes.
4. Appliquer la présélection huit joueurs et lancer.
5. Contrôler la confidentialité des rôles et du chat nocturne, puis jouer une nuit avec victime de meute et potion de vie.
6. Vérifier aube, élection, vote par avatar et menu, égalité et pouvoirs de mort.
7. Vérifier un spectateur tardif, une déconnexion suivie d'un retour dans le délai et une expiration du délai.
8. Mettre en pause, constater l'arrêt effectif du compteur, puis reprendre.
9. Terminer la partie, inspecter résultats et statistiques, puis lancer une seconde partie sans redémarrer.
10. Arrêter le plugin et vérifier le nettoyage des interfaces, entités et joueurs.

La dernière exécution confirmée a couvert **72 tests** : 33 scénarios de session, 7 de résolution nocturne, 9 de votes, 14 de conditions de victoire et 9 de rôles/présélections. Elle inclut un cycle complet de huit joueurs jusqu’à la victoire du Village et au retour au lobby, ainsi qu’un scénario moteur utilisant les dix rôles. Ces scénarios appellent le moteur directement, sans clients Minecraft : ils vérifient les règles mais pas les interfaces. Les XML sous `build/test-results/engineTest/` donnent le détail de cette exécution ; aucun test n’est ignoré.

## Limites de cette livraison

Tant que les vérifications ci-dessus ne sont pas confirmées, le projet est une version de développement. Il ne doit pas être présenté comme validé pour une soirée en production. Les clients, Dialogs, interactions d’avatars, effets, chat et restauration d’inventaire exigent une vérification Paper réelle en plus des tests purs. L’attente de durabilité disque lors de la capture/restauration doit aussi être mesurée sur le serveur cible. Le numéro exact de l’API Paper reste à verrouiller après résolution ; la livraison ne satisfait donc pas encore la recette d’une version 1.0 installable.
