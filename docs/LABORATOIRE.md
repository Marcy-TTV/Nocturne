# Diagnostics du moteur Nocturne

Ouvrir `/nocturne test` ou `/lg test` dans Minecraft avec `nocturne.admin` et choisir **Diagnostics du moteur**. Pour jouer avec des clients Minecraft dans la vraie arène, consulter le [guide des bots connectés](BOTS-CONNECTES.md).

La simulation rapide démarre avec huit bots et des délais courts. Le catalogue permet de lancer une situation précise. Le bouton **Tests automatisés** parcourt les 16 scénarios du catalogue et conserve un rapport par scénario, y compris lorsqu’un scénario échoue.

## Presets

| Modèle | Exécution |
| --- | --- |
| Simulation classique | Huit bots standard avec les délais normaux |
| Simulation rapide | Huit bots standard avec des délais courts et une horloge accélérée |
| Test de tous les rôles | Partie à 20 participants, puis scénarios couvrant les dix rôles |
| Test des conditions de victoire | Partie configurable, puis scénarios de victoire |
| Scénarios extrêmes | Partie configurable, puis scénarios d’égalité, de refus d’action et de résolution |
| Simulation avec joueur humain | Votre compte et sept bots avec les menus du Journal |

Sélectionner un modèle pour modifier ses effectifs, durées, vitesse, seed, nombre de parties, comportement, composition, suite et politique d’arrêt. Enregistrer le modèle crée un preset personnalisé. Un preset personnalisé peut être renommé, dupliqué, supprimé ou réinitialisé. Les boutons de rôle permettent de changer les quantités ou de basculer le rôle avec Majuscule. Le diagnostic de composition utilise les mêmes restrictions que le moteur. Une seed vide produit une nouvelle seed à chaque lancement. Les parties et scénarios suivants d’un lot reçoivent chacun une seed dérivée.

Les scénarios conservent les effectifs et durées nécessaires à leurs assertions. Dans un preset de suite, les réglages de composition et de vitesse s’appliquent à la partie avec bots qui précède la suite.

## Mode avec joueur

Lancer le preset humain pendant que votre compte est dans le lobby et qu’aucune partie réelle n’est en cours. Utiliser le Journal de Nocturne ou le bouton **Votre journal de joueur** dans la supervision. Le mode interactif ouvre les menus d’action lorsqu’ils sont disponibles. Même à vitesse accélérée, une fenêtre d’action humaine s’écoule en temps réel. Pour le vote et les pouvoirs, utiliser les cibles du Journal.

Les bots sont des participants virtuels du moteur. Ils n’ont ni avatars dans le monde ni objets Bukkit `Player`. Cette simulation permet de tester les interfaces et les décisions. Elle ne teste pas les interactions physiques, les positions d’arène ni le vote par clic sur un avatar. La simulation ne renseigne pas les statistiques réelles. Un lot avec joueur réserve le lobby jusqu’à sa fin. Un lot entièrement virtuel peut tourner pendant une partie réelle.

## Supervision et rapports

La supervision affiche les rôles, les survivants, les actions en attente, le journal et le dernier rapport. Les rôles confidentiels et les traces complètes restent dans l’interface administrative. La pause suspend l’horloge. **Avancer une phase** applique le délai du moteur pour la fenêtre actuelle, ce qui peut faire expirer une décision humaine. Un lot interactif sans joueur démarre en pause. Le moteur reste libre de résoudre les transitions immédiates liées à une action.

Le laboratoire exécute un lot à la fois. Un rapport peut être **réussi**, **échoué**, **interrompu** ou **non exécuté**. Une partie qui dépasse 40 nuits sans résultat est signalée en échec. Un arrêt ou une déconnexion de l’opérateur interrompt l’exécution active. Les scénarios restants sont marqués comme non exécutés. Les rapports conservent la seed et la configuration. **Relancer avec la même seed** rejoue un scénario ou une partie de bots depuis le rapport. Une partie avec joueur se relance depuis son preset et attend de nouvelles décisions humaines.

Les fichiers sont sous `plugins/Nocturne/simulation-presets.yml` et `plugins/Nocturne/simulation-reports/`. L’historique en jeu affiche les 100 dernières exécutions. Un rapport plus ancien s’ouvre avec l’identifiant correspondant à son nom de fichier. Les rapports sont écrits en arrière-plan. Un arrêt normal du serveur attend les écritures en cours. Un arrêt brutal peut interrompre une écriture ou une simulation encore en mémoire.

## Fichiers de l’implémentation

- Simulation et bots : `simulation/SimulationLab.java`, `simulation/engine/{SimulationRun,BotPolicy}.java`.
- Presets et rapports : `simulation/preset/{SimulationPreset,PresetStore,PresetYaml}.java`, `simulation/report/{SimulationReport,ReportStore}.java`.
- Scénarios : `simulation/scenario/{ScenarioCatalogue,ScenarioExecution}.java`.
- Interface et branchement : `gui/SimulationMenu.java`, `gui/{GuiMenu,AdminDialogs,PlayerMenu}.java`, `listener/GameListener.java`, `game/GameController.java`, `bootstrap/NocturnePlugin.java` et `src/main/resources/plugin.yml`.
- Tests : `SimulationRunTest`, `SimulationPresetTest`, `SimulationPersistenceTest` et `ScenarioCatalogueTest`. La configuration Gradle et les verrous incluent les tests YAML sous Paper sans ajouter Paper au test autonome du moteur.
- Documentation : `ADMIN.md`, `ARCHITECTURE.md` et ce guide.

## Vérification

`gradlew.bat build engineTest` passe avec Java 25. La suite complète compte 89 tests, dont les tests de persistance YAML. La suite autonome du moteur compte 86 tests. Les 16 scénarios du catalogue sont vérifiés sur trois seeds de test, avec reproduction d’une trace de départage.

Un client protocolaire Minecraft 26.3 connecté à un serveur Paper isolé a vérifié le refus d’accès sans permission, l’ouverture du laboratoire avec `/nocturne test` et `/lg test`, la navigation, la confirmation et son annulation, la pause, l’avance, la reprise, une fin de partie avec bots, l’ouverture du rapport et l’exécution des 16 scénarios depuis le menu. Le même client a joué un vote humain via le Journal et le rapport interrompu a conservé ce vote. Le lobby réel n’a affiché aucun bot et son fichier de statistiques est resté identique. Le JAR final a été chargé via le dossier de mise à jour de Paper. Un preset enregistré par dialogue natif a conservé le comportement de bot choisi après redémarrage. Le rendu visuel dans le client officiel et une partie complète avec plusieurs joueurs humains restent à vérifier.
