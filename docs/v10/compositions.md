# Compositions proposées

Propositions de conception, pas des distributions implémentées ni un équilibrage démontré. Les compositions enregistrées V9.1 et leurs identifiants restent inchangés. Une soirée réunit des humains ; les clients automatisés restent des instruments de recette.

Le profil **Classique Nocturne V9.1** conserve exactement les paliers existants 6, 8, 12, 16, 20 et 24 de `src/main/resources/roles.yml`, y compris le Bouffon aux grands effectifs. Le profil **Thiercelieux** est séparé, conformément à la demande du propriétaire : le Bouffon n’y est pas remplacé silencieusement par l’Idiot, ni le Capitaine actuel par une fonction aux règles différentes. Les conventions à approuver sont précisées dans [decisions.md](decisions.md).

Les éditions officielles présentent leurs propres plages d’effectif. Le palier six reste une adaptation Nocturne, pas une composition attribuée au livret officiel. La limite du produit reste 24 humains même si Le Pacte permet davantage de joueurs sur table.

## Exemples pour le profil Thiercelieux

Le Simple Villageois complète volontairement une grande partie de chaque table. Les liens sociaux et la discussion gardent leur place ; un effet inédit ne justifie pas de remplacer chaque Villageois.

| Humains | Distribution proposée | Intention et limite |
|---|---|---|
| 6 | 1 Loup-Garou, 1 Voyante, 1 Salvateur, 3 Simples Villageois | Reprise du petit effectif Nocturne ; adaptation hors plage habituelle des livrets. |
| 8 | 2 Loups-Garous, 1 Voyante, 1 Sorcière, 4 Simples Villageois | Base lisible, sans transformation. |
| 10 | 2 Loups-Garous, 1 Voyante, 1 Sorcière, 1 Salvateur, 5 Simples Villageois | Première protection récurrente. |
| 12 | 3 Loups-Garous, 1 Voyante, 1 Sorcière, 1 Salvateur, 1 Chasseur, 5 Simples Villageois | Introduire une action posthume. |
| 14 | 3 Loups-Garous, 1 Voyante, 1 Sorcière, les 2 Sœurs, 1 Renard, 6 Simples Villageois | Information collective et voisinage logique. |
| 16 | 4 Loups-Garous, 1 Voyante, 1 Sorcière, 1 Salvateur, les 2 Sœurs, 1 Montreur d’Ours, 6 Simples Villageois | Présage public et identités communes. |
| 18 | 4 Loups-Garous, 1 Voyante, 1 Sorcière, 1 Salvateur, les 3 Frères, 1 Chevalier à l’Épée Rouillée, 7 Simples Villageois | Communication privée et conséquence retardée. |
| 20 | 4 Loups-Garous, 1 Infect Père des Loups, 1 Voyante, 1 Sorcière, 1 Salvateur, les 2 Sœurs, 1 Ancien, 1 Servante Dévouée, 8 Simples Villageois | Transformations et perte de pouvoirs ; groupe déjà expérimenté. |
| 22 | 5 Loups-Garous, 1 Infect Père des Loups, 1 Voyante, 1 Sorcière, 1 Salvateur, les 2 Sœurs, 1 Renard, 1 Juge Bègue, 9 Simples Villageois | Test de composition étendue ; durées à mesurer entre humains. |
| 24 | 6 Loups-Garous, 1 Voyante, 1 Sorcière, 1 Salvateur, les 2 Sœurs, 1 Chasseur, 1 Renard, 1 Montreur d’Ours, 10 Simples Villageois | Table large sans cumul de transformations et de victoires personnelles. |

Pour découvrir les quatre nouveautés des 25 ans, une **alternative de recette à 24** serait : 5 Loups-Garous, 1 Puissante Mère des Loups, 1 Voyante, 1 Sorcière, 1 Salvateur, 1 Singe Savant, 1 Colosse, 1 Marionnettiste, les 2 Sœurs, 1 Chasseur et 9 Simples Villageois. Elle sert à couvrir les interactions ; sa charge d’apprentissage et son équilibre doivent être appréciés par des humains avant d’en faire un profil conseillé.

Pour les nombres intermédiaires, l’organisateur part d’une composition proche et ajuste ses Villageois ou un rôle de meute. Le validateur contrôle la table réelle, sans prétendre qu’un ratio universel garantit l’équilibre. Aucune conversion automatique de composition au changement de version.

## Personnalisation et contrôles

La distribution conserve son écran d’administration actuel. Le catalogue devient paginé, avec le même ordre stable et la même navigation ; les catégories servent au choix de l’organisateur, jamais à révéler la distribution secrète après attribution. La fiche d’un personnage indique son nombre de cartes et les prérequis de son édition. Le joueur ne reçoit que sa propre fiche dans le Journal.

Le contrôle se fait à l’édition, au chargement d’une composition, puis de nouveau au lancement. Une erreur bloquante désigne le personnage et une correction possible. Un avertissement distingue une table autorisée mais complexe ou non évaluée d’une règle impossible.

| Contrôle | Réponse proposée |
|---|---|
| Nombre total différent de l’effectif, dépassement de 24, quantité négative, identifiant inconnu | Bloquer ; aucune attribution partielle. |
| Doublon d’un rôle unique | Bloquer selon le catalogue de l’édition ; Villageois et Loups simples restent multiples. |
| Une seule Sœur, ou un/deux Frères | Bloquer : deux et trois cartes respectivement. Le nombre d’identités n’est pas le nombre de sièges. |
| Voleur sans ses deux cartes supplémentaires, Comédien sans sa réserve de trois personnages autorisés | Bloquer ; les cartes de réserve ne consomment aucun siège joueur. La composition inclut explicitement cette réserve. |
| Pyromane sans module des bâtiments ; Gitane sans cartes d’événements disponibles | Bloquer ce personnage dans ce profil. Les modules nécessaires restent optionnels pour les autres compositions. |
| Garde Champêtre sans module d’événements, métier sans modèle de bâtiment actif | Ne pas proposer la fonction ou le métier ; ne pas réinterpréter cela en personnage secret. |
| Bouffon JESTER dans profil officiel ; personnage officiel nouveau chargé dans un serveur V9.1 | Refuser la combinaison de profil ou la rétrocompatibilité promise ; préserver le fichier et expliquer la différence. |
| Meute déjà gagnante selon le profil choisi, aucun chemin de victoire possible | Bloquer les cas démontrables. Ne pas appliquer la majorité V9.1 à un profil dont la victoire demande une élimination complète. |
| Puissantes conversions, beaucoup d’objectifs solitaires, capacité d’information élevée | Avertir ; aucun score d’équilibre inventé. |
| Règle physique ou interaction non arbitrée dans le dossier | Désactiver la combinaison concernée jusqu’à accord explicite, avec la raison précise ; ne pas inventer de pouvoir de remplacement. |

La contrainte « au moins un Loup-Garou ordinaire » du validateur V9.1 est conservée pour son profil. Pour le nouveau profil, déterminer la présence réelle de la meute à partir de la carte et des choix initiaux (par exemple le Chien-Loup), plutôt que d’ajouter chaque nouvelle carte à une suite de conditions. Un choix initial encore indéterminé doit avoir un traitement de composition documenté et validé.

Voir [architecture](architecture.md), [interactions](interactions.md) et [plan de validation](validation-plan.md). Tous les exemples restent à approuver avant implémentation.
