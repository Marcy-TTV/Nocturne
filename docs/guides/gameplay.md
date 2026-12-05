# Jouer à Nocturne

## Rejoindre le village

Sur un serveur dédié (`dedicated-auto-join: true`, par défaut), l'arrivée sur le serveur place directement dans le lobby Nocturne : il suffit d'ouvrir le **Journal de Nocturne** par clic droit, sans aucune commande de jeu. Sur un serveur multi-modes (`dedicated-auto-join: false`), chaque joueur peut entrer et sortir à tout moment avec `/nocturne join` et `/nocturne leave` (ou `/lg join` et `/lg leave`), en retrouvant intégralement son inventaire et sa position d'origine à la sortie. Le Journal reste verrouillé dans l'inventaire au lobby (y compris face aux touches numériques `1–9` et au curseur).

Le lobby donne accès aux informations, aux participants, à l'état prêt et aux règles. Indiquer sa disponibilité, puis attendre le lancement par l'administrateur.

L'administrateur prépare une composition de 6 à 24 rôles. Chaque joueur reçoit secrètement un rôle, son objectif et les informations nécessaires. Les autres participants ne doivent pas voir cette annonce. Les personnages restent à leur emplacement ; ils peuvent orienter leur caméra.

## Déroulement

Le premier soir attribue les rôles, puis commence la nuit. Les tours des rôles absents, morts ou dépourvus de cible valide (par exemple le tour de meute lorsqu'il ne reste que des loups en duel, ou le Loup Blanc seul loup survivant) sont automatiquement sautés. Le Journal n'offre que les actions encore autorisées. Le compte à rebours est affiché sans message de chat chaque seconde. Le bouton de passage permet de renoncer à son action.

Le Journal conserve votre identité et, si Cupidon vous a lié à quelqu’un, le nom de votre partenaire. La Sorcière y retrouve l’état de ses deux potions. Une reprise après pause continue le compte à rebours sans rejouer la cinématique de la phase.

La barre commune indique que le village dort. Le délai d’un pouvoir nocturne ou d’une dernière volonté apparaît au-dessus de la barre d’inventaire de la personne qui peut agir. L’**Almanach des rôles**, dans les règles du Journal, permet de consulter les pouvoirs avant de se déclarer prêt.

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

Les Amoureux meurent de chagrin si leur partenaire meurt. De même camp, ils peuvent gagner avec ce camp (à l'exception du couple Loup Blanc + Loup-Garou ordinaire dont les objectifs solitaires et de meute s'excluent mutuellement et aboutissent à une égalité s'ils restent les deux derniers vivants). De camps opposés, leur objectif spécial devient d'être les deux derniers survivants, remplace leur victoire de camp ordinaire et empêche toute victoire prématurée du Village ou de la meute tant que le couple est en vie.

## Carnet nocturne et interactions nocturnes

Pendant la partie, ouvrez **Journal → Carnet nocturne** pour relire vos indices privés par nuit. Une observation de la Voyante, un lien d’Amoureux et les potions utilisées y restent consultables même après une reconnexion. Le carnet se vide au retour au lobby.

L’administration peut activer **Interactions nocturnes** dans **Distribution des rôles** avant la partie. Lorsqu’une protection repousse l’attaque de la meute, la Sorcière en est informée en privé et conserve sa potion de vie si elle en dispose. Le poison fonctionne toujours. Le Salvateur reçoit un indice lorsqu’il a repoussé une attaque. La cible du Corbeau reçoit un présage privé à l’aube si elle est encore en jeu. Durant le scrutin décisif, elle peut renoncer à son bulletin par **Contester le présage** pour annuler les deux voix du Corbeau.

## Voter et élire le Capitaine

Avec le **Tribunal**, activable dans **Administration → Distribution des rôles**, un vote secret précède le scrutin à partir de quatre vivants. Les deux cibles les plus désignées et les ex æquo sont finalistes. S’il manque une deuxième cible désignée, tous les vivants restent éligibles. La personne marquée par le Corbeau rejoint les finalistes et reçoit ses deux voix au scrutin décisif. Les nominations se font dans le Journal.

La **Chronique publique** du Journal permet aussi aux spectateurs de retrouver les décès annoncés, les Capitaines et les décisions du Tribunal. Le bouton de filtre affiche tous les événements, les décès ou le conseil et les scrutins. Les mêmes filtres sont disponibles dans les chroniques archivées.

Dans le **Livre des nuits**, ouvrez la chronique d’une partie jouée et choisissez **Revoir les annonces**. Les scènes reprennent les événements publics enregistrés. Vous pouvez suivre la lecture automatique, mettre en pause ou choisir une annonce dans la frise.

Le **Livre des nuits** indique aussi vos parties terminées et vos victoires pour chaque rôle. Le détail des anciennes parties est repris à partir de vos archives encore disponibles.

Au lobby, **Journal → Règles et tutoriel → Atelier de nuit** permet d’essayer la Voyante, le Salvateur et la Sorcière dans un village fictif. Choisissez une cible, confirmez le pouvoir ou passez votre tour pour voir le résultat de la nuit d’exercice.

Sur le Val de la Lune, les spectateurs peuvent ouvrir **Tour du Val** dans le Journal pendant les phases publiques. Trois points de vue se succèdent au-dessus de la place, de la cathédrale et des cryptes. Un déplacement ou un changement de phase interrompt le tour.

Le **Livre des nuits** regroupe vos douze dernières parties terminées et vos distinctions cosmétiques. Ouvrez une partie récente pour relire sa chronique publique dans l’ordre des événements. Cliquez sur une distinction débloquée pour l’afficher dans le chat public du village. Le réglage **Mouvement réduit** remplace les cinématiques par leurs annonces écrites et coupe les particules d’ambiance pour votre client.

Avant la partie, le **Plan du Val** dans le Journal permet de rejoindre les six principaux lieux du village. Aux Chandelles, la place prend des couleurs de crépuscule et le halo violet accompagne le scrutin.

Le panneau **Profils de soirée** sélectionne en un clic **Classique**, **Tribunal**, **Veillées du Val** ou **Nuit express** pour la prochaine partie. Les joueurs peuvent essayer le fonctionnement du bulletin via **Journal → Règles et tutoriel → Atelier du vote**.

Dans **Administration → Distribution des rôles → Compositions nommées**, mémorisez la distribution actuelle ou chargez une distribution enregistrée. Le menu indique si son effectif diffère du lobby. Un clic droit ouvre la confirmation de suppression de la composition.

Dans les **Veillées du Val**, si les nominations départagent le village, seuls les finalistes ont la parole publique pendant une courte plaidoirie. Chaque finaliste peut se défendre dans le chat avant l’ouverture du scrutin. Les nominations individuelles restent secrètes.

Avec **Débat ouvert dans le Val**, les vivants peuvent se déplacer dans le village pendant la discussion. Ils regagnent leurs sièges avant les nominations et le scrutin. Le profil **Veillées du Val** active cette option sur la grande carte.

Pendant ce débat, tapez `~ votre message` pour chuchoter aux autres vivants à 12 blocs ou moins, y compris de l’autre côté d’un mur. Le chat ordinaire reste public. Les chuchotements sont réservés à la durée du débat ouvert.

Le **Plan du Val** dans le Journal affiche la direction et la distance d’un lieu choisi pendant le débat. Le repère reste individuel et disparaît à l’arrivée ou quand le débat se ferme.

Le **Val fortifié** se génère depuis **Administration → Arène et emplacements**. Au sud du pont, l’escalier mène aux deux tours et au chemin de ronde. Deux poternes relient les flancs sous la terrasse. Le panorama spectateur montre les remparts depuis les airs, avec un envol de lueurs et sa propre musique.

Au début de la partie, votre carte apparaît brièvement devant vous pendant la révélation. Seul son destinataire la voit. Le texte privé reste disponible avec le mouvement réduit.

À l’aube, le village nomme les victimes annoncées pendant la nuit. Dans les arènes générées, des lueurs s’élèvent de leurs sièges. La scène respecte le mouvement réduit et la durée de l’aube.

Huit secondes avant la fin, les cloches du conseil retentissent et des lueurs convergent vers la place. Le rappel s’affiche aussi dans le chat.

Les **Veillées du Val** font alterner des journées ordinaires et des événements annoncés à l’ouverture du débat. Aux **Chandelles**, le scrutin garde les voix secrètes jusqu’à la clôture. Sous la **Grâce du village**, une condamnation requiert les bulletins d’au moins un tiers des vivants. Les voix du Corbeau modifient le classement sans compter dans ce quorum. Le **Tempo express** raccourcit les temps forts depuis le menu de distribution.

Pendant les Veillées, le Capitaine peut **accorder un sursis** à une autre personne en vie depuis le Journal pendant le débat. Il dispose d’un seul sceau pour la partie. Le choix reste secret entre eux jusqu’au verdict. Si le village devait condamner la personne protégée ce jour-là, le sceau lui sauve la vie et la nuit commence.

Pendant les votes publics, sélectionner une personne vivante visible par l'interaction d'avatar (les spectateurs n'interceptent jamais le clic) ou par les têtes du menu. Sélectionner à nouveau la même personne annule son vote ; une nouvelle cible le remplace. Chaque vivant possède une voix normale. Le Capitaine n'a pas de voix double.

Avec le vote public, les totaux sont affichés ; avec le vote secret, les sélections des autres restent cachées jusqu'à la clôture. Les deux voix du Corbeau entrent dans le calcul avant tout départage.

Au tour de la meute, seuls ses membres reçoivent les sélections, modifications, annulations et abstentions, et chaque cible affiche en direct dans le menu les loups qui l'ont choisie (`Choix de : …`). Une fois toutes les réponses reçues, il reste jusqu’à huit secondes pour les revoir. Retirer un bulletin sans s’abstenir rétablit le temps restant du compteur initial. Remplacer une cible garde la fenêtre de révision en cours.

Le Capitaine tranche une égalité du vote d'élimination parmi les candidats ex aequo. Sans Capitaine, l'égalité n'élimine personne. L'élection initiale autorise l'auto-vote : en cas d'égalité, un second vote restreint a lieu, puis un choix déterministe lié à la graine de partie si l'égalité demeure. À sa mort, le Capitaine désigne un successeur parmi les survivants ; l'absence de choix entraîne une sélection déterministe.

## Fin de partie

La résolution complète des morts précède l'évaluation :

1. Les deux Amoureux de camps opposés gagnent s'ils sont seuls survivants (et le couple Loup Blanc + Loup-Garou ordinaire conduit à une égalité).
2. Le Loup Blanc gagne s'il est le seul survivant.
3. Si aucun Loup, Blanc inclus, ne vit encore et qu'aucun couple d'Amoureux de camps opposés n'est encore vivant, le Village gagne s'il subsiste au moins un membre loyal du Village (sinon égalité, par exemple si seul un Bouffon survit).
4. La meute ordinaire gagne si au moins un Loup loyal survit, qu'aucun Blanc ni couple d'Amoureux de camps opposés ne conteste la victoire, et que les Loups loyaux vivants sont au moins aussi nombreux que les membres loyaux du Village vivants.
5. La partie continue sinon ; l'absence de survivants conduit à une égalité.

Les neutres et les Amoureux de camps opposés ne comptent pas dans le seuil des camps loyaux. La victoire déjà acquise d’un Bouffon est distinguée des vainqueurs du camp final. À l’issue naturelle, le bilan révèle les rôles et reste accessible dans le Journal jusqu’au retour au lobby. Dans une arène intégrée, un emblème et une musique propres au résultat accompagnent la conclusion. Le bilan s’ouvre après les effets visibles, ou immédiatement en mode mouvement réduit et dans les conclusions très courtes. La relecture archivée se termine sur le résultat public, tandis qu’un arrêt administratif clôt la partie sans révéler les rôles.

## Morts, chat et connexions

Les morts passent spectateurs, ne votent plus et n'utilisent plus leurs pouvoirs ordinaires. Les messages des spectateurs restent séparés des vivants. La meute dispose d'un canal privé pendant son tour ; les autres vivants ne parlent pas publiquement pendant la nuit. Le chat du plugin ne contrôle ni les conversations Discord ni les autres logiciels.

Une déconnexion ou `/nocturne leave` en cours de partie conserve rôle et place pendant le délai configuré, de 60 secondes par défaut. La partie poursuit ses phases. En revenant à temps, vous retrouvez votre siège et votre identité, rappelée en privé. Si Paper refuse le retour au siège, réessayez avec `/nocturne join` pendant le délai restant. Si la partie s’achève pendant votre absence, la reconnexion restaure votre mode de jeu et votre inventaire d’origine. Une arrivée après le lancement rejoint les spectateurs. Après expiration du délai, l’abandon entraîne l’élimination sans tir du Chasseur.

Une coupure serveur ne reprend pas la nuit en cours. Le prochain démarrage doit ouvrir un lobby propre ; les statistiques déjà validées sont conservées. Le statut des vérifications de ces parcours figure dans [VALIDATION.md](../testing/validation-history.md).
