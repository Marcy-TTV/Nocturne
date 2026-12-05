# Administration

Pour protéger un village déjà généré, ouvrir **Arène → Sécuriser le village existant**. Le serveur ajoute les barrières dans les espaces libres autour de l’îlot et dans les trous du sol. Les constructions, les décorations et les sièges sont conservés. Le journal signale les obstacles ou dangers qui nécessitent une intervention manuelle. La protection peut être relancée.

Ouvrir `/nocturne admin`, ou `/lg admin`, avec `nocturne.admin` (opérateur par défaut). Le panneau d'administration est indépendant des menus de jeu : il reste ouvert pendant les transitions de phase (`ROLE_REVEAL`, `NIGHT_ACTIONS`, `DAWN`, etc.) afin de faciliter la supervision en direct. Un administrateur qui participe ne doit pas utiliser ses droits pour rechercher les identités secrètes : la supervision expose uniquement la préparation et l'état public.

## Commandes et mode serveur dédié ou multi-modes

La commande `/nocturne` (alias `/lg`) propose quatre sous-commandes :

- `/nocturne join` et `/nocturne leave` : accessibles à **tous les joueurs** (sans permission `nocturne.admin`). Permettent de rejoindre le village Nocturne ou d'en sortir proprement en récupérant son monde, son `GameMode` et son inventaire d'origine.
- `/nocturne admin` : réservé à `nocturne.admin` ; ouvre le panneau principal de configuration et de supervision.
- `/nocturne test` : réservé à `nocturne.admin` ; ouvre **Parties avec bots** lorsque le pont de clients connectés est activé, ou bascule automatiquement sur le **Laboratoire de diagnostics internes** lorsque `connected-bots.enabled: false`.

Dans `config.yml` :
- `dedicated-auto-join: true` (par défaut) place automatiquement chaque joueur connecté dans le lobby Nocturne (serveur dédié).
- `dedicated-auto-join: false` laisse les joueurs libres sur le serveur principal à leur arrivée (tout en restaurant automatiquement tout état issu d'une partie terminée pendant leur absence ou en les rattachant à une partie active en cours) ; ils entrent et sortent alors à la demande avec `/nocturne join` et `/nocturne leave`.
- `connected-bots.enabled: false` (par défaut) garantit qu'en production aucun port HTTP local n'est ouvert et qu'aucun fichier `connected-bots-bridge.json` n'est présent sur disque. Sur le serveur de test local (`Lancer-serveur-test.bat`), `-Dnocturne.localOfflineBots=true` active automatiquement le pont sans modifier `config.yml`.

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
| 32 | Statistiques (joueurs présents et hors ligne) |
| 34 | Diagnostics |
| 45 | Retour |
| 47 | Terminer la partie (avec confirmation) |
| 49 | Lancer, mettre en pause ou reprendre |
| 51 | Réinitialiser le lobby (avec confirmation) |
| 53 | Fermer |

Les confirmations utilisent les Dialogs natifs Minecraft, avec choix explicites « Confirmer » et « Annuler », liés à l'identifiant de session (`sessionId`) afin qu'un avancement de tour ou de compteur n'invalide pas une confirmation ouverte par l'administrateur. Le bouton « Cases à cocher » du menu des règles ouvre un dialogue regroupant vote public, révélation des morts et sons. Maj + clic ouvre un curseur natif pour les durées et les réglages numériques généraux (minimum de participants, grâce de reconnexion, intensité des effets) ; les clics ordinaires conservent la modification par pas. Consulter [VALIDATION.md](../testing/validation-history.md) pour le périmètre exact des vérifications serveur et client.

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

Ces paliers sont lus depuis la section `presets` de `roles.yml` (avec repli sur la présélection intégrée si un palier est absent). Pour une taille intermédiaire, le plus grand palier inférieur ou égal est complété par des Villageois en conservant les contraintes des rôles spéciaux. Vérifier les diagnostics après une modification manuelle.

## Durées et présentation

Les valeurs par défaut sont dans `config.yml`, sous `timers` : révélation 12 s, transition nocturne 8 s, tours individuels généralement 15 s, meute 30 s, Sorcière 20 s, aube 8 s, élection 45 s, discussion 120 s, vote 75 s, départage 20 s, Chasseur et succession 15 s, célébration 20 s.

Les réglages d'interface respectent les bornes adaptées aux phases : pouvoirs 5–60 s, discussion 30–300 s, vote 20–180 s et transitions 3–30 s. Un compteur est affiché dans la présentation du jeu ; une pause ne doit pas continuer à consommer le temps restant.

Les paramètres généraux incluent le nombre minimal de participants, le délai de reconnexion, les sons, l'intensité des effets et la révélation des rôles des morts. Le vote public affiche les totaux ; le mode secret les réserve à la clôture. Le pack reste facultatif et requiert une URL HTTPS et un SHA-1 valides.

## Arène

Dans **Arène**, choisissez **Ouvrir le Val de la Lune** pour générer le grand village, ou **Ouvrir l’Observatoire** pour créer la carte compacte. Chacune comprend 24 sièges. Après la génération, utilisez **Visiter le centre**. Le menu affiche aussi les cartes archivées et restaure leurs sièges à la sélection. La création procède par lots dans des mondes dédiés.

La nuit, l’aube, l’élection, le débat, le scrutin et le verdict ont chacun leur motif sonore et leur palette. Les motifs utilisent les sons de Minecraft. Les commandes existantes d’ambiance règlent les sons et l’intensité des particules.

Pour une carte personnalisée, placer les points avec le menu d'arène depuis les positions voulues. Prévoir un point par joueur, sans chevauchement, dans le même monde chargé. Les coordonnées sont sauvegardées dans `arenas.yml`.

## Partie en cours

Le panneau permet de mettre en pause et de reprendre. Les actions de fin forcée et de réinitialisation demandent une confirmation explicite. La reprise revient à la phase et au compteur suspendus ; elle ne réattribue pas les rôles.

Le départ d'un vivant conserve sa réservation pendant le délai configuré. Ne pas le remplacer manuellement par une nouvelle identité : les rôles et les données utilisent les UUID.

Les statistiques du menu sont issues de `stats.yml` et regroupent aussi bien les joueurs présents au lobby que les joueurs hors ligne enregistrés lors des soirées précédentes (triés par victoires, puis parties jouées, puis pseudo, sans requête réseau bloquante de skin pour les joueurs absents). Les parties terminées et les victoires sont enregistrées séparément des choix individuels de vote ; une fin forcée ne doit pas inventer de vainqueur. La victoire individuelle du Bouffon est enregistrée par UUID dès son élimination publique, avec une marque d’attribution qui évite un double comptage à la fin. Les tirages déterministes du Capitaine sont conservés dans un audit interne, puis enregistrés sous `games` après le résultat ; la graine n’est pas exposée aux joueurs ni aux menus de supervision.

## Vérifier avant une soirée

Réaliser une partie complète sur un serveur de test avec plusieurs clients : rôle privé, cycle nocturne, potion de vie, votes par avatar et GUI, décès, spectateur, déconnexion puis retour, pause/reprise et seconde partie sans redémarrage. Les tests unitaires du moteur vérifient les règles ; ils ne remplacent pas cette vérification des interfaces et événements Paper.
Les [parties avec des clients Minecraft automatisés](../testing/connected-bots.md) s’ouvrent avec `/nocturne test` et la permission `nocturne.admin`. Le bouton **Diagnostics du moteur** donne accès au [laboratoire de règles](../testing/laboratory.md).
