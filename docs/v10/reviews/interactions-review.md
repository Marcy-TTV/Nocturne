# Revue indépendante des interactions

Lecture documentaire effectuée sur la V9.1 `dd895a0` et la proposition [architecture](../architecture.md), avec le livret français du Pacte, le livret anglais Personnages en miroir, l’article officiel des 25 ans et le livret français officiel des 25 ans, retrouvé directement auprès du studio après la version anglaise. Aucune modification de code, aucun build, profilage ou test de jeu exécuté.

L’architecture proposée couvre les besoins identifiés : état de carte et appartenance séparés, causes multiples, fenêtres causales, effets temporaires, file de réactions et projection privée. Les mécanismes existants de token et de revalidation doivent être gardés. La conservation de toutes les causes est nécessaire ; dédupliquer seulement les morts sans conserver les causes ne suffirait pas pour Ancien, Colosse, Marionnettiste et Chevalier.

Les points suivants doivent être levés avant les lots concernés :

- Les objectifs n’ont pas tous le même instant de victoire. L’Ange et le Joueur de Flûte interdisent une unique vérification finale « après toute la nuit » ; l’inverse, une vérification à chaque mutation technique, pourrait arrêter avant une chaîne obligatoire. Les points de contrôle nommés proposés sont justifiés.
- La copie d’une carte ne copie ni ses états personnels ni tous ses secrets. Les réserves de Comédien/Gitane et les ressources de la nouvelle capacité n’ont pas le même propriétaire. Servante + infection + nouveau rôle est un scénario central.
- Le livret officiel des 25 ans lève des incertitudes initiales : Singe éliminé immédiatement avant Voyante/meute, Mère après meute avant Sorcière, Colosse en fin de nuit après Sorcière (annonce de l’attaque et réveil conjoint de Colosse et Loups), réserve du Comédien limitée et carte déjà publique non prenable par la Servante. Il faut appliquer ces précisions plutôt que conserver les réserves issues du seul article. Les croisements avec les personnages absents de la boîte (Ancien, Infect, Gitane, objectifs solitaires) restent à documenter ; un pipeline technique ne doit pas trancher ceux-ci à leur place.
- Le voisinage est une donnée de règle, pas la position des avatars. Il faut néanmoins prévoir les changements de place du module Village lorsqu’un Vagabond obtient un bâtiment ; « rang immuable toute la partie » serait trop restrictif pour cette extension.
- La règle de départage du Capitaine et celle du Bouc Émissaire réclament une priorité approuvée. Un `switch` bien découpé ne résout pas le conflit de règle.
- Une neutralisation de pouvoir ne doit pas effacer automatiquement amour, objectifs, appartenance, charmes et connaissance. La Mère préserve explicitement l’amour ; infection conserve certains pouvoirs et annule des objectifs spécifiques.
- Le contrat d’interruption proposé, retour au lobby après redémarrage, est cohérent avec V9.1. Une reprise durable d’une nuit à réactions multiples serait un chantier supplémentaire, non autorisé par le présent plan.

Les 52 obligations et les 15 fixtures de [la matrice](../interactions.md) sont des spécifications de conception. Elles n’établissent pas la réussite d’une future implémentation. La suite doit les transformer en scénarios reproduisibles, puis en observations sur Paper et en essais entre humains pour la compréhension et le rythme.
