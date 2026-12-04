# Epic Medieval Village — arène Nocturne V9

Dans Minecraft Java 26.3, ouvrir **Solo → Epic Medieval Village - Nocturne V9 (Lemon-Fox)**. La visite démarre en Créatif, sur le sentier ouest près du moulin. La sauvegarde porte le nom de dossier **Nocturne-V9-Epic-Village-Arene**. La copie de comparaison **Epic Medieval Village - Original (Lemon-Fox)** est également disponible dans la liste Solo.

## Carte et droits

Carte originale publiée par **Lemon-Fox**, avec **cocofox3, Splekh, Mikki4000 et Monraelis12**. La fiche autorise l’utilisation avec un lien d’attribution et interdit la remise en ligne et l’appropriation. Elle ne fournit pas d’autorisation distincte de redistribuer une version modifiée. Cette adaptation est installée pour la visite locale. L’archive et les sauvegardes restent en dehors du dépôt. [Publication originale](https://www.planetminecraft.com/project/epic-medieval-village--download--3465028/) · [Miroir désigné par l’auteur](https://www.mediafire.com/download/4gjvkzh031cv6kf/LemonFox%27s_Medieval_Village.zip)

L’archive téléchargée contient une sauvegarde Anvil de 2015, compatible avec l’époque Java 1.8, avant le champ DataVersion. La sous-version exacte ne peut pas être déduite du fichier. Le client officiel a créé une sauvegarde avant conversion et les deux mondes de visite ont été relus en 26.3, DataVersion 5023.

Si une distribution devient nécessaire, **Medieval/Baroque Town** de Seegras propose un bourg meublé avec des échoppes et un port. La fiche indique CC BY-SA et signale que la cathédrale visible est exclue du schéma pour des raisons de licence. Le schéma et la version précise de la licence seraient à confirmer avant adoption. [Fiche de Seegras](https://www.planetminecraft.com/project/medievalbaroque-town/)

## Parcours et coordonnées

Le conseil est implanté dans le champ à l’est du moulin. Ce choix préserve les bâtiments et les étals, tout en donnant la place à 24 sièges et à deux accès. Deux rangées de gradins bas regardent vers le nord, vers le conseil et le moulin. Le chemin d’origine relie le champ au bourg. Les quatre panneaux et les 19 lanternes ponctuent les carrefours et les accès.

| Emplacement | X, Y, Z | Usage visé |
|---|---|---|
| Accueil près du moulin | 107, 129, −1297 | Arrivée, attente et orientation |
| Conseil des champs | 132, 127, −1283 | Débat collectif, vote et annonce du résultat |
| Gradins sud | 132, 127, −1268 | Visite et observation du conseil. Accès séparé par le sud |
| Bancs à l’ouest | 105, 129, −1318 | Discussion en petit groupe en retrait de l’axe du marché |
| Place du marché | 138, 130, −1335 | Discussion ouverte près des étals |
| Carrefour des maisons | 135, 129, −1314 | Rassemblement à l’aube ou appel des joueurs |
| Chemin nord | 143, 130, −1354 | Départ de veillée ou transition de nuit |

Le plugin place les joueurs aux sièges lors du lancement, les spectateurs aux gradins et le lobby à l’accueil. Le Journal ouvre le plan des sept repères. Dans les instances locales V9, le débat permet de circuler et d’afficher un repère, puis replace les joueurs au conseil. La nuit et l’aube emploient les heures de scène et des effets publics près du chemin de veille et du carrefour. Les quatre vues constituent le tour des spectateurs pendant les phases autorisées.

### Cadrages cinématographiques

Les cinq nombres sont X, Y, Z, lacet et inclinaison, à utiliser en mode Spectateur pour les points en hauteur.

| Vue | Coordonnées |
|---|---|
| Village et moulin, depuis le sud | 120.5 164 −1260.5 180 29 |
| Conseil, gradins et moulin dans le même cadre | 142.5 142 −1263.5 155 31 |
| Marché et axe de la tour | 137.5 132 −1334.5 205 7 |
| Vue depuis les gradins | 132.5 127 −1268.5 180 0 |

## Vérifications

- Reconnaissance dans le client officiel des champs, du moulin, des voies nord et ouest, du marché, des maisons orientales et de la tour, avec des inspections au sol et à l’intérieur. Les captures sont des fichiers F2 intacts de Minecraft 26.3 sans shaders ni pack tiers.
- Contrôle dans Minecraft, 24 blocs d’assise. Sur la sauvegarde écrite, six destinations atteignables depuis l’accueil avec un modèle de collision et dix-neuf lanternes présentes. Les quatre panneaux ont un texte clair sur les deux faces.
- Comparaison de l’emprise centrale avec la copie originale, 802 emplacements du plan retrouvés. Un panneau conserve une autre orientation, compensée par ses deux faces lisibles. Hors du plan, seules des évolutions de terre, d’herbe, de culture, de champignon ou de liane ont été observées. La comparaison n’a relevé aucune modification de blocs d’architecture dans cette emprise.
- Les modifications ont été appliquées une fois avec des commandes vanilla bornées à la copie. L’outil temporaire a été retiré après sauvegarde. La visite se fait avec le client officiel seul.
- Après intégration, la comparaison des états de blocs entre la sauvegarde approuvée et la copie Paper arrêtée a couvert 1 622 016 positions dans l’emprise centrale. Elle a relevé zéro différence.

## Lancer la V9 sur Paper

Les lanceurs préparent une instance locale à partir d’un JAR déjà compilé, de Paper 26.3 et de la sauvegarde approuvée. La copie de carte reste dans le répertoire utilisateur. Les lancements suivants la réutilisent.

| Mode | Lanceur | Connexion Minecraft Java 26.3 | Répertoire local |
|---|---|---|---|
| Authentifié | `Lancer-Nocturne-V9.bat` | `127.0.0.1:25592` | `%LOCALAPPDATA%\Nocturne-V9-Paper` |
| Essai avec le worker de bots existant | `Lancer-Nocturne-V9-Test.bat` | `127.0.0.1:25596` | `%LOCALAPPDATA%\Nocturne-V9-Test` |

Pour administrer la partie, tapez `op VOTRE_PSEUDO` dans la console et ouvrez `/nocturne admin`. Dans l’instance de test, `/nocturne test` permet de demander jusqu’à 24 bots. Tapez `stop` dans la console pour fermer Paper proprement.

Les paramètres `-PaperSource` et `-ArenaSave` indiquent au lanceur une autre installation Paper 26.3 et une autre copie locale autorisée. Pour démarrer sur une installation Paper existante, arrêtez-la, placez les données de l’Overworld approuvé dans `<level-name>/dimensions/minecraft/nocturne_epic_village/`, puis sélectionnez `world: nocturne_epic_village`, `generated: false` et `spawns: []` dans `plugins/Nocturne/arenas.yml`. Nocturne vérifie les sièges avant d’accepter un lancement. Pour un serveur distant qui dispose des droits nécessaires sur la carte, fournissez une URL HTTPS et le SHA-1 du pack dans `config.yml`.

## Recette de livraison du 4 décembre 2026

### Contrôles automatisés

| Vérification | Résultat |
|---|---|
| Gradle et clients connectés | `build engineTest` réussi. 235 tests Java, 157 exécutions du sous-ensemble moteur et 10 tests Node. |
| Paper 26.3 build 242, 6 joueurs et un observateur | Trois nuits, victoire de la Meute, cinématique avec titre, son et particules, ouverture différée du bilan et retour au moulin. |
| Paper, 24 joueurs et un observateur | Onze nuits, victoire du Village. Les 24 joueurs occupent les sièges attendus. Le bilan en mouvement réduit s’ouvre immédiatement. |
| Paper, 24 joueurs avec variantes | Neuf nuits, victoire du Village. Tribunal avec nominations et défense, pause et reprise, sursis et défi du Corbeau confirmés. |
| Actions de partie | Les trois parties TCP ont couvert les 13 types d’action du moteur, dont le vote, les pouvoirs, le tir et la succession. |
| Reconnexion et arrêt | Téléportation de départ refusée puis retour au lobby, reconnexion refusée puis réintégration au même siège, arrêt forcé du test et récupération du lobby. |
| Arène et pack | Sept téléportations de repère, quatre cadrages libres, premier plan du panorama joué, bascules nuit/aube, pack servi avec le bon SHA-1, refus facultatif accepté. |

Les recettes Paper utilisent de véritables clients TCP sans rendu, des chronos accélérés et une instance de test en boucle locale. Les journaux Paper de la recette sont dans `build/paper-v9-acceptance/`, `build/paper-v9-variants/` et `build/paper-v9-reconnect/`.

### Contrôles et vérifications manuelles

Le client officiel Java 26.3 s’est connecté à l’instance authentifiée, a chargé le pack puis ouvert le Journal, son plan et le conseil. Les vues du conseil de jour et de nuit sont des captures F2 de cette instance, conservées dans `%LOCALAPPDATA%\Nocturne-V9-Paper\recette`. La partie classique lancée via le second lanceur avec un joueur humain et onze bots s’est achevée sur une victoire de la Meute, puis le joueur a retrouvé l’accueil. Le refus du pack a permis d’exercer le repli vanilla.

Une session réunissant 24 personnes et l’écoute subjective de toute la bande-son sur leurs postes restent à vérifier.
