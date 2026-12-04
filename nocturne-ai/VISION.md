# Vision produit — Nocturne

## Ambition

Créer un jeu de Loup-Garou mémorable dans Minecraft, jouable avec le client officiel dans la mesure des capacités de la version cible. Nocturne doit être reconnaissable par son identité, sa tension sociale, sa fluidité et sa finition. La technologie est au service des joueurs. Le propriétaire délègue la conception et le développement courants à des agents de code, pas l'exploitation du jeu à une IA générative.

## Principes non négociables

- Respect des règles existantes et de la confidentialité des rôles; toute extension de règles est optionnelle tant que sa pertinence n'est pas démontrée.
- Le jeu fonctionne sans IA générative en production. Les joueurs n'ont besoin d'aucune API d'IA, abonnement ou service payant obligatoire. Les bots servent à la recette et à l’équilibrage, avec des stratégies algorithmiques reproductibles. Le développement peut être assisté par des agents, mais n’exige aucun service d’IA à l’exécution du plugin, des parties ou du serveur.
- Aucune régression d'une fonctionnalité utile pour gagner en apparence. La lisibilité, l'accessibilité, le temps de jeu et les performances priment sur la multiplication d'effets.
- Compatibilité réelle avec les clients et serveurs officiellement ciblés; pas de promesse de caméra, shader, audio ou GUI impossible avec le client vanilla.
- Le jeu doit être utilisable lorsque le pack est absent ou refusé, si le design existant le permet; sinon expliquer la contrainte et proposer un parcours clair.

## Direction artistique proposée, évolutive

Médiéval sombre, mystérieux, élégant; nuit bleu ardoise, aube chaude, accents rouges réservés aux moments de danger. Iconographie originale, contrastes lisibles, sons sobres, symboles et texte en plus de la couleur. Ne pas imiter des jeux ou packs propriétaires. Un motif central récurrent (lune, lanterne, sceau) peut relier lobby, journal, menus et écran final. Vérifier l'identité existante avant d'adopter cette proposition.

## Parcours cible

- Lobby : comprendre en quelques instants comment rejoindre, configurer ou démarrer. Expliquer les erreurs au bon interlocuteur.
- Attribution : révélation privée, objectif et actions compréhensibles sans guide externe.
- Nuit : suspense, indications privées, choix confirmés, durée maîtrisée. Pas de fuite par timing, son, menu ou message public inutile.
- Aube : récit clair des événements publiables, rythme contrôlé, cohérence avec les décès réels.
- Discussion/vote : règles explicites, manipulation simple, gestion des égalités, décisions côté serveur.
- Élimination : passage propre à un mode spectateur sans fuite vers les vivants.
- Victoire : conclusion marquante, récapitulatif autorisé, retour rapide au lobby, seconde partie sans état résiduel.

## Continuité du développement

Le propriétaire pilote par le CLI. Une demande de continuation reprend la boucle autonome au point de reprise et enchaîne les livraisons jouables. Les décisions réversibles de conception sont déléguées. Les limites de BUDGET.md s’appliquent à chaque étape.

## Priorités de produit

P0 : une partie fiable, sans perte de données, sans information secrète exposée. P1 : une boucle classique exemplaire, cinématiques et menus cohérents. P2 : outils d'arène, variété, progression cosmétique, modes optionnels et replays utiles. P3 : extensions majeures uniquement après validation du noyau.

Évaluer chaque idée par son impact joueur, sa valeur de rejouabilité, sa complexité, le risque de régression et sa vérifiabilité. Préférer une tranche entièrement utilisable à cinq prototypes. Prioriser le confort et l’impact joueur mesurables avant l’ajout de complexité; les validations visuelles et les retours humains ne doivent pas être inventés. Les suggestions du propriétaire peuvent modifier cet ordre; conserver une trace des décisions, sans lui imposer de lire les fichiers.
