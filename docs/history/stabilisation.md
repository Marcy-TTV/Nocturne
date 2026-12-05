# Stabilisation avant RC1

Checkpoint Git : `7626ef3`. Le JAR conserve la version `1.0.0-dev`.

| Correction | Fichiers |
| --- | --- |
| Recherche de la dimension Paper 26.3 et réparation non destructive du village | `ArenaManager.java`, `ArenaProtection.java`, `AdminMenu.java`, `GameListener.java` |
| Isolation de l’accélération, conservation des durées et des anciens réglages | `GameRules.java`, `ConfigService.java`, `ConnectedBots.java` |
| Révision des scrutins, notifications privées et rafraîchissement du menu ouvert | `GameSession.java`, `GameController.java`, `PlayerMenu.java`, `GuiMenu.java`, `SimulationLab.java`, `MessageService.java`, `messages_fr.yml` |
| Visibilité pendant une interruption nocturne, restauration avec sauvegarde conservée sur refus | `GameSession.java`, `GameController.java`, `PlayerSnapshot.java`, `SnapshotStore.java` |
| Tests | `GameRulesTest.java`, `GameSessionTest.java`, `AcceleratedConfigTest.java`, `ArenaProtectionTest.java`, `PlayerSnapshotRecoveryTest.java` |
| Documentation et suivi Git des nouveaux fichiers de géométrie | `ADMIN.md`, `GAMEPLAY.md`, `docs/BOTS-CONNECTES.md`, `.gitignore` |

Le monde existant est chargé avec la clé `minecraft:nocturne_arena`. Le sol généré se trouve à Y=64 dans le disque de rayon 22. La protection couvre son contour, diagonales comprises, de Y=64 à Y=74. Une réparation remplit les trous d’air au niveau du sol et préserve les constructions. Elle signale les dangers qui nécessiteraient de toucher à un bloc existant. Les joueurs gérés en aventure ou survie qui tombent sous le village sont redirigés vers le centre. Le bouton de réparation est disponible dans **Administration → Arène → Sécuriser le village existant**.

## Recette

- `gradlew.bat build engineTest` : 128 tests dans la suite complète, 111 dans la suite autonome, sans échec. Les suites incluent la campagne de 1 000 simulations.
- `node --test tools/connected-bots/client.test.cjs` : 5 tests réussis.
- Paper 26.3, build 242, isolé sur la boucle locale : génération d’une nouvelle arène, double réparation d’une copie du monde existant, vérification des côtés et d’un coin, d’un trou comblé, d’un coffre préservé et de l’espace libre au-dessus d’un siège. Redémarrage avec 24 places et barrières persistantes. Le retour au centre après chute a été constaté par le client protocolaire.
- Partie avec 11 clients bots et un administrateur protocolaire, avec les minima des durées normales : victoire naturelle, pouvoirs et scrutins acceptés, déconnexion des 11 bots. La discussion a duré 30 secondes et le vote nocturne était configuré à 5 secondes.
- Une deuxième partie normale, avec la seed 781 et une composition de recette fixe, s’est terminée par la victoire du Village après 401 secondes. Les bots ont aussi exécuté une succession du Capitaine, puis les 11 clients se sont déconnectés.
- Partie avec les mêmes effectifs et le mode accéléré : victoire naturelle et déconnexion des 11 bots. Les paramètres personnalisés de 6 secondes pour le vote nocturne et 4 pour la discussion ont été observés dans les événements du serveur.
- Les journaux des recettes montrent l’avertissement attendu du mode hors ligne et le message de mise à jour Paper. Le diagnostic de démarrage ne signale plus d’emplacements d’arène ignorés sur la copie rechargée.

Le rendu des barrières et les menus n’ont pas été inspectés avec un client graphique officiel. Le cas de téléportation annulée est couvert par un test automatisé de la décision de restauration. Une coupure brutale au milieu d’une restauration Paper avec inventaire réel reste à rejouer. Aucun monde ni serveur de l’utilisateur n’a été remplacé.
