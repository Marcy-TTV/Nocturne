# Administration

Ouvrir `/nocturne admin`, ou `/lg admin`, avec `nocturne.admin` (opérateur par défaut). Le panneau n'est pas nécessaire pour les joueurs ordinaires. Un administrateur qui participe ne doit pas utiliser ses droits pour rechercher les identités secrètes : la supervision expose la préparation et l'état public.

## Préparer un lobby

L'ordre conseillé est : arène, participants prêts, composition, paramètres, diagnostics, lancement. Les modifications de règles sont prévues pour le prochain lobby ; pendant une partie, conserver la configuration utilisée au lancement.

Le panneau principal de 54 cases regroupe :

| Case | Section |
| --- | --- |
| 10 | Gestion des joueurs |
| 12 | Rôles et présélections |
| 14 | Durées et déroulement |
| 16 | Ambiance |
| 28 | Arène |
| 30 | Vote public ou secret |
| 32 | Statistiques |
| 34 | Diagnostics |
| 45 | Retour |
| 49 | Lancer, mettre en pause ou reprendre |
| 53 | Fermer |

Les confirmations utilisent les Dialogs natifs Minecraft, avec choix explicites « Confirmer » et « Annuler ». Le bouton « Cases à cocher » du menu des règles ouvre un dialogue regroupant vote public, révélation des morts et sons. Maj + clic ouvre un curseur natif pour les durées et les réglages numériques généraux (minimum de participants, grâce de reconnexion, intensité des effets) ; les clics ordinaires conservent la modification par pas. Ces interfaces sont codées mais leur compilation et leur affichage client restent à vérifier : consulter [VALIDATION.md](docs/VALIDATION.md).

## Composer les rôles

Les quantités doivent totaliser le nombre exact des participants. Une composition invalide bloque le lancement avec un diagnostic. Les rôles spéciaux sont uniques ; plusieurs Villageois et Loups ordinaires sont autorisés. Le Blanc exige au moins un Loup ordinaire.

Dans la configuration des rôles : clic gauche pour ajouter une unité, clic droit pour en retirer ; avec Maj, le pas est de cinq. Les quantités sont bornées et la composition reste modifiable avant le lancement.

| Participants | Composition proposée |
| --- | --- |
| 6 | 1 Loup, 1 Voyante, 1 Salvateur, 3 Villageois |
| 8 | 2 Loups, 1 Voyante, 1 Sorcière, 4 Villageois |
| 12 | 3 Loups, Voyante, Sorcière, Salvateur, Chasseur, Cupidon, 4 Villageois |
| 16 | 4 Loups, Voyante, Sorcière, Salvateur, Chasseur, Cupidon, Corbeau, 6 Villageois |
| 20 | 5 Loups, Blanc, Voyante, Sorcière, Salvateur, Chasseur, Cupidon, Corbeau, Bouffon, 7 Villageois |
| 24 | 6 Loups, Blanc, Voyante, Sorcière, Salvateur, Chasseur, Cupidon, Corbeau, Bouffon, 10 Villageois |

Pour une taille intermédiaire, l'ajustement porte sur les Villageois en conservant les contraintes des rôles spéciaux. Vérifier les diagnostics après une modification manuelle.

## Durées et présentation

Les valeurs par défaut sont dans `config.yml`, sous `timers` : révélation 12 s, transition nocturne 8 s, tours individuels généralement 15 s, meute 30 s, Sorcière 20 s, aube 8 s, élection 45 s, discussion 120 s, vote 75 s, départage 20 s, Chasseur et succession 15 s, célébration 20 s.

Les réglages d'interface respectent les bornes adaptées aux phases : pouvoirs 5–60 s, discussion 30–300 s, vote 20–180 s et transitions 3–30 s. Un compteur est affiché dans la présentation du jeu ; une pause ne doit pas continuer à consommer le temps restant.

Les paramètres généraux incluent le nombre minimal de participants, le délai de reconnexion, les sons, l'intensité des effets et la révélation des rôles des morts. Le vote public affiche les totaux ; le mode secret les réserve à la clôture. Le pack reste facultatif et requiert une URL HTTPS et un SHA-1 valides.

## Arène

La génération crée `nocturne_arena` et jusqu'à 24 places autour de la place centrale. Elle procède en lots sur le scheduler. Attendre la confirmation avant de lancer. Le monde principal n'est pas la cible du générateur, et un monde existant ne doit pas être écrasé automatiquement.

Pour une carte personnalisée, placer les points avec le menu d'arène depuis les positions voulues. Prévoir un point par joueur, sans chevauchement, dans le même monde chargé. Les coordonnées sont sauvegardées dans `arenas.yml`.

## Partie en cours

Le panneau permet de mettre en pause et de reprendre. Les actions de fin forcée et de réinitialisation demandent une confirmation explicite. La reprise revient à la phase et au compteur suspendus ; elle ne réattribue pas les rôles.

Le départ d'un vivant conserve sa réservation pendant le délai configuré. Ne pas le remplacer manuellement par une nouvelle identité : les rôles et les données utilisent les UUID.

Les statistiques du menu sont issues de `stats.yml`. Les parties terminées et les victoires sont enregistrées séparément des choix individuels de vote ; une fin forcée ne doit pas inventer de vainqueur. La victoire individuelle du Bouffon est enregistrée dès son élimination publique, avec une marque d’attribution qui évite un double comptage à la fin. Les tirages déterministes du Capitaine sont conservés dans un audit interne, puis enregistrés sous `games` après le résultat ; la graine n’est pas exposée aux joueurs ni aux menus de supervision.

## Vérifier avant une soirée

Réaliser une partie complète sur un serveur de test avec plusieurs clients : rôle privé, cycle nocturne, potion de vie, votes par avatar et GUI, décès, spectateur, déconnexion puis retour, pause/reprise et seconde partie sans redémarrage. Les tests unitaires du moteur vérifient les règles ; ils ne remplacent pas cette vérification des interfaces et événements Paper.
Les [parties avec des clients Minecraft automatisés](docs/BOTS-CONNECTES.md) s’ouvrent avec `/nocturne test` et la permission `nocturne.admin`. Le bouton **Diagnostics du moteur** donne accès au [laboratoire de règles](docs/LABORATOIRE.md).
