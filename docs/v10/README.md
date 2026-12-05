# Dossier de conception Nocturne V10

La V9.1 reste le mode **Classique** inchangé ; le profil **Thiercelieux** est séparé. Cette livraison est une conception, pas une version jouable : aucun code de jeu ni test V10 n’a été exécuté.

Commencez avec le [catalogue interactif, révision 3](catalogue.html). Recherchez parmi les **36 personnages**, leurs pouvoirs, camps, conditions de victoire, interactions et adaptations Minecraft ; filtrez les fiches et annotez-les dans votre navigateur. Il s’ouvre hors ligne. La recherche dans l’interface ne sollicite que les documents de conception locaux.

Les **8 arbitrages** en attente sont les seuls choix de gameplay pour le propriétaire : référence des éditions, transfert Servante, ordre autour des verdicts, croisements entre pouvoirs, victoires concurrentes, adaptation de la Petite Fille, modules Village/Spiritisme et choix humains sans réponse. Les deux profils ne sont pas en question. Les faits explicites du livret français 25 ans ne sont pas soumis à nouveau à validation.

Documents principaux : [sources](sources.md), [interactions](interactions.md) (52 obligations et 15 fixtures proposées), [architecture](architecture.md), [expérience](experience.md), [compositions](compositions.md), [plan de validation](validation-plan.md) (36 contrats et 52 groupes de scénarios futurs), [plan d’implémentation](implementation-plan.md), [décisions](decisions.md), [revue indépendante](reviews/independent-review.md), [ADR](../adr/adr-0001-moteur-modulaire-v10.md) et [plan versionné](plan/index.html).

`arbitrages.json` fournit la source de données de la page et de `decisions.md`. Après édition des tableaux Markdown ou des arbitrages, régénérez le catalogue avec `node docs/v10/build-catalogue.mjs`. Ce script contrôle les 36 IDs, les 52 interactions, les fixtures et leur association avant d’écrire la page. Si les champs approuvables de `plan/review.json` changent, incrémentez sa révision et réutilisez le constructeur de la skill `evidence-led-game-development` pour publier la page de plan et son archive immuable.

Les recherches officielles déjà téléchargées restent dans `build/v10-research/`, ignoré par Git. Les livrets et illustrations propriétaires ne sont pas intégrés au dépôt. Les textes complets Spiritisme restent à vérifier avant le module Gitane. La validation du catalogue, son ouverture dans un navigateur et une syntaxe valide ne sont pas des tests de jeu.
