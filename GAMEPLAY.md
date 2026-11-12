# Jouer à Nocturne

## Rejoindre sans commande

À la connexion sur le serveur dédié, ouvrir le **Journal de Nocturne** par clic droit. Le lobby donne accès aux informations, aux participants, à l'état prêt et aux règles. Indiquer sa disponibilité, puis attendre le lancement par l'administrateur. Personne n'a besoin de taper une commande de jeu.

L'administrateur prépare une composition de 6 à 24 rôles. Chaque joueur reçoit secrètement un rôle, son objectif et les informations nécessaires. Les autres participants ne doivent pas voir cette annonce. Les personnages restent à leur emplacement ; ils peuvent orienter leur caméra.

## Déroulement

Le premier soir attribue les rôles, puis commence la nuit. Les tours des rôles absents ou morts sont ignorés. Le Journal n'offre que les actions encore autorisées. Le compte à rebours est affiché sans message de chat chaque seconde. Le bouton de passage permet de renoncer à son action.

Ordre nocturne : **Cupidon** la première nuit, **Salvateur**, **Voyante**, **meute**, **Loup Blanc** les nuits paires, **Sorcière**, **Corbeau**, puis résolution à l'aube. Les attaques sont des intentions : une cible n'est éliminée qu'à la résolution, après protection et sauvetage. Les morts, le chagrin des Amoureux, le Chasseur et la succession du Capitaine sont résolus avant la victoire.

Au premier jour, une élection désigne le Capitaine s'il reste au moins trois vivants. Viennent ensuite la discussion et le vote du village. Le cycle recommence jusqu'à un résultat final. Une pause administrative suspend les compteurs ; une reprise conserve le temps restant.

## Les dix rôles

| Rôle | Camp et objectif | Pouvoir et contraintes |
| --- | --- | --- |
| Villageois | Village | Débattre et voter ; aucun pouvoir nocturne |
| Loup-Garou | Meute | Voter chaque nuit pour une victime vivante extérieure à la meute ; une égalité persistante ne fait aucune victime |
| Voyante | Village | Observer une autre personne vivante, une seule fois par nuit ; le rôle exact est révélé uniquement à la Voyante |
| Sorcière | Village | Une potion de vie et une de mort pour toute la partie ; sauver la victime de la meute et/ou empoisonner une autre personne vivante |
| Salvateur | Village | Protéger un vivant, soi-même inclus, contre les attaques de la meute et du Blanc ; jamais deux nuits consécutives sur la même cible |
| Chasseur | Village | À sa mort, choisir un vivant à abattre dans le délai ; fonctionne après chagrin, pas après abandon administratif |
| Cupidon | Village au départ | La première nuit, unir deux personnes distinctes, lui-même inclus si souhaité ; chacune connaît l'identité de l'autre |
| Corbeau | Village | Marquer une autre personne vivante ; elle reçoit deux voix supplémentaires au prochain vote public, annoncées au début de ce vote |
| Loup-Garou Blanc | Objectif solitaire | Participe à la meute ; les nuits paires à partir de la deuxième, peut attaquer un autre Loup ; doit être le dernier survivant |
| Bouffon | Neutre | Gagner individuellement en étant éliminé par le vote public ; les autres continuent leur partie |

La protection du Salvateur n'empêche ni l'empoisonnement, ni le vote, ni le chagrin. Les deux potions de la Sorcière peuvent être utilisées la même nuit ; elle ne reçoit que l'information sur la victime désignée par la meute. Une potion utilisée reste consommée.

Les Amoureux meurent de chagrin si leur partenaire meurt. De même camp, ils peuvent gagner avec ce camp. De camps opposés, leur objectif spécial devient d'être les deux derniers survivants et remplace leur victoire de camp ordinaire.

## Voter et élire le Capitaine

Pendant les votes publics, sélectionner une personne vivante par l'interaction d'avatar ou par les têtes du menu. Sélectionner à nouveau la même personne annule son vote ; une nouvelle cible le remplace. Chaque vivant possède une voix normale. Le Capitaine n'a pas de voix double.

Avec le vote public, les totaux sont affichés ; avec le vote secret, les sélections des autres restent cachées jusqu'à la clôture. Les deux voix du Corbeau entrent dans le calcul avant tout départage.

Le Capitaine tranche une égalité du vote d'élimination parmi les candidats ex aequo. Sans Capitaine, l'égalité n'élimine personne. L'élection initiale autorise l'auto-vote : en cas d'égalité, un second vote restreint a lieu, puis un choix déterministe lié à la graine de partie si l'égalité demeure. À sa mort, le Capitaine désigne un successeur parmi les survivants ; l'absence de choix entraîne une sélection déterministe.

## Fin de partie

La résolution complète des morts précède l'évaluation :

1. Les deux Amoureux de camps opposés gagnent s'ils sont seuls survivants.
2. Le Loup Blanc gagne s'il est le seul survivant.
3. Le Village gagne si aucun Loup, Blanc inclus, ne vit encore.
4. La meute ordinaire gagne si un Loup normal survit, aucun Blanc ne conteste la victoire et les Loups sont au moins aussi nombreux que les Villageois vivants.
5. La partie continue sinon ; l'absence de survivants conduit à une égalité.

Les neutres ne comptent pas dans le seuil des camps ordinaires. La victoire déjà acquise d'un Bouffon est distinguée des vainqueurs du camp final. Le récapitulatif révèle les rôles à la fin, puis le lobby est réinitialisé.

## Morts, chat et connexions

Les morts passent spectateurs, ne votent plus et n'utilisent plus leurs pouvoirs ordinaires. Les messages des spectateurs restent séparés des vivants. La meute dispose d'un canal privé pendant son tour ; les autres vivants ne parlent pas publiquement pendant la nuit. Le chat du plugin ne contrôle ni les conversations Discord ni les autres logiciels.

Une déconnexion conserve rôle et place pendant le délai configuré, 60 secondes par défaut. La partie poursuit ses phases ; revenir à temps restitue la même identité. Une arrivée après le lancement rejoint les spectateurs. Après expiration du délai, l'abandon entraîne l'élimination sans tir du Chasseur.

Une coupure serveur ne reprend pas la nuit en cours. Le prochain démarrage doit ouvrir un lobby propre ; les statistiques déjà validées sont conservées. Le statut des vérifications de ces parcours figure dans [VALIDATION.md](docs/VALIDATION.md).
