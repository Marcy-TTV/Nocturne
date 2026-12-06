# RC2 — stabilisation du HUD et du départ

Date : 6 décembre 2026. Périmètre : QA-B01, QA-B03 et QA-B04.

## Preuves initiales et diagnostic

Les observations initiales proviennent du dossier indépendant `Nocturne - Validation QA`, de ses captures Minecraft et du correctif QA `d01cd4f939c4b99fa5548e7c9d568b954cbbf8a5`. Elles ne constituent pas une nouvelle recette interactive RC2.

| Anomalie | Cause confirmée dans le code RC1 | Correction RC2 |
| --- | --- | --- |
| QA-B01 — texte de simulation tronqué | Les noms complets de phase ajoutés à « Simulation » et au chronomètre dépassaient le budget du texte de statut. | Reprise du principe du correctif QA : noms courts et explicites, notamment « Capitaine » et « Débat ». Toutes les phases sont contrôlées avec un suffixe de trois chiffres. |
| QA-B03 — HUD de préparation et HUD de simulation concurrents | Le bossbar du lobby restait affiché alors que la simulation publiait son état dans l’actionbar, à proximité du chat. | Un bossbar de simulation remplace temporairement celui du lobby pour le seul pratiquant. L’état de simulation n’est plus publié périodiquement dans l’actionbar. Le lobby est restauré à la sortie si le joueur est toujours connecté et géré. |
| QA-B04 — départ visuellement proposé sans préconditions | L’apparence du bouton dépendait de la phase, alors que les validations n’étaient effectuées qu’au clic de lancement. | Aperçu des validations réelles, bouton gris sans action ni brillance si bloqué, raisons et nombre de joueurs prêts dans la description, puis bouton d’actualisation. Le lancement revalide toujours les conditions. |

Pour QA-B01, `Preuves/correctif-rouge.log` et `Preuves/correctif-vert.log` constituent la preuve indépendante avant/après du défaut de largeur. Les captures initiales d’administration, de départ refusé, de pratique et de débat servent de référence pour la comparaison visuelle RC2.

## Détails de la correction

- `SimulationLab` utilise des libellés courts sans changer les règles, les durées ou les messages de rôle.
- `PracticeHud` possède un cycle de fermeture idempotent. Il ne modifie pas le bossbar partagé et ne masque pas celui des autres joueurs. Après fermeture, les anciennes mises à jour sont ignorées.
- `GameSession.startProblems` partage les validations du vrai départ : profil, cartes disponibles, réserves, minimum configuré, présence et préparation. La lecture n’attribue aucun rôle, ne change aucune phase et n’émet aucun événement.
- `GameController.startProblems` utilise les règles et la composition courantes ainsi que les contrôles d’arène du vrai lancement, y compris les sièges. Le contrôle lit les emplacements existants ; il ne génère pas de carte.
- `AdminMenu` n’attache aucune action au bouton indisponible. Les protections de permission, d’identité de session et de phase au clic restent actives.
- Les cartes verrouillées restent verrouillées. Aucun module ou rôle supplémentaire n’est activé.

## Vérifications automatisées effectuées

Commande exécutée dans le worktree RC2 avec le runtime Java local existant :

```powershell
.\gradlew.bat test `
  --tests '*PracticePhaseLabelTest' `
  --tests '*PracticeHudTest' `
  --tests '*GameStartProblemsTest' `
  --tests '*AdminSessionControlTest' `
  --tests '*TextLayoutTest' `
  --tests '*GuiMenuTest'
```

Résultat : **BUILD SUCCESSFUL**, 26 secondes, **59 tests réussis**, zéro échec, zéro erreur et zéro test ignoré, d’après les six rapports XML de `build/test-results/test/`.

| Classe | Tests | Preuve apportée |
| --- | ---: | --- |
| `PracticePhaseLabelTest` | 1 | Chaque phase conserve un libellé compréhensible et tient dans `TextLayout.STATUS` avec « · 999 s ». |
| `PracticeHudTest` | 2 | Un seul bossbar pour le pratiquant, voisin inchangé, absence d’écriture actionbar, restauration unique, aucune restauration après perte du joueur. |
| `GameStartProblemsTest` | 5 | Lecture sans effet de bord, lobby vide, joueur non prêt ou déconnecté, minimum en mode développement, carte verrouillée et réserve officielle du Voleur. |
| `AdminSessionControlTest` | 2 | État gris et désactivé avec toutes les raisons ; départ valide, pause et reprise conservés. |
| `TextLayoutTest` | 6 | Largeur, accents, styles, Unicode, annonces et durées de présentation existantes. |
| `GuiMenuTest` | 43 | Non-régression des menus existants, rôles, pouvoirs, confidentialité, règles et descriptions. |

Les dix nouveaux tests ciblent les corrections. Les 49 tests préexistants sélectionnés vérifient les mécanismes voisins. `git diff --check` ne signale aucune erreur d’espacement sur le périmètre.

Les avertissements de compilation observés concernent des API dépréciées et le paramétrage Gradle préexistants ; aucun n’a interrompu la compilation. Cette exécution ciblée ne remplace pas la compilation de livraison ni la suite globale.

## Recette réelle à effectuer sur l’installation isolée RC2

Ces points restent à confirmer dans le véritable client officiel ; les doubles `Audience` des tests ne prouvent ni le rendu Minecraft ni le confort à plusieurs échelles de GUI.

1. Ouvrir l’administration avec moins de six participants : constater le bouton gris « Départ indisponible », son absence de brillance, le compteur de joueurs prêts et les raisons. Cliquer ne doit rien lancer.
2. Répéter avec des joueurs non prêts, une composition invalide, puis une arène ou un siège invalide. Corriger la condition, actualiser et vérifier que le départ redevient disponible uniquement lorsque toutes les conditions sont remplies.
3. Lancer une pratique humaine. Vérifier les phases Capitaine, Débat et Vote : seul le bossbar de simulation doit être visible pour le pratiquant. Le lobby d’un autre joueur doit rester normal. Ouvrir le chat et le journal pour contrôler la lisibilité.
4. Arrêter la pratique, puis recommencer et se déconnecter : vérifier la restitution du bossbar du lobby et l’absence d’ancien bossbar de simulation à la reconnexion.
5. Reprendre les vues de référence en 1920 × 1080 et 2560 × 1440, aux échelles de GUI usuelles, en conservant une capture avant/après des phases concernées.

La validation des profils Classique, Thiercelieux et Village dans Paper, les mesures de performances et les captures RC2 appartiennent à la recette d’intégration. Aucun de ces résultats n’est déduit des 59 tests unitaires ci-dessus.
