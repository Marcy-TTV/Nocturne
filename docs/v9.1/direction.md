
# Direction proposée pour Nocturne V9.1

La boussole ouvre un Journal court. Son centre donne le prochain geste utile, avec le nom de l’action. Les accès secondaires occupent les mêmes positions entre les phases. Au lobby, le joueur peut se déclarer prêt, consulter les participants et visiter le village. En phase d’action, il retrouve le vote ou son pouvoir privé. Les préférences, l’aide et les archives restent disponibles à la demande. Pour un spectateur, le Journal reçoit la vue publique et le panorama lorsque la V9 l’autorise.

Deux structures ont été étudiées. Un Journal en dialogues rendrait les libellés immédiatement visibles, mais obligerait à retrouver une grille au moment de choisir parmi 24 personnes. Un Journal en inventaire garde les repères de Minecraft et peut passer directement à une grille de cibles. C’est l’option prototypée. Les dialogues natifs servent aux confirmations déjà présentes ou aux formulaires, avec Annuler à gauche, Confirmer à droite et Échap sans validation.

Le papier chaud, le titre brun et les matériaux vanilla reprennent la palette du village. Un seul bouton dominant guide le geste courant. Les rangées libres séparent les fonctions. Les icônes sont distinctes par leur silhouette et accompagnées de libellés courts. Une sélection indique son état en texte, avec un accent visuel en complément. Le pack V9 est proposé tel quel. Le prototype se lit également en le refusant.

| Situation | V9 | V9.1 proposée |
|---|---|---|
| Arrivée | La partie et Je suis prêt coexistent. La Partie ouvre parfois une horloge sans action. | Je suis prêt au centre. Le bouton devient Prêt et permet d’annuler. |
| Vote simple | Le Journal ouvre la liste d’actions. Voter ouvre la grille, puis le joueur clique une cible. | Voter donne directement les cibles et l’abstention. Une cible est réversible selon les règles du scrutin. |
| Pouvoir | Le Journal et la carte de rôle mènent vers le même écran d’actions. Les pouvoirs ajoutent cibles puis confirmation. | Une action unique mène directement aux cibles. Un choix reste affiché quand deux pouvoirs sont autorisés. La Sorcière montre le second cas. |
| Observation | Chronique, état de la partie et panorama apparaissent selon plusieurs chemins. | Les accès publics sont rassemblés. Les notes privées et les cibles n’entrent pas dans cette vue. |
| Chronique et bilan | Plusieurs registres, filtres et vues de résultats sont dispersés. | Un parcours public et une archive du joueur. Le bilan donne le résultat, les rôles révélés au moment autorisé et la chronique. |
| Administration | Menu général dense et tâches voisines réparties entre plusieurs commandes. | Une action de session au centre, la préparation à droite, puis les outils d’essai dans une entrée distincte. |

Cette proposition suit la V9 pour les choix revisables, les confirmations et l’éligibilité. Le prototype emploie des scénarios détachés. Les greffes d’intégration devront conserver les délais, les droits de vote, les variantes, les règles de révélation et les actions posthumes. Face à une fenêtre expirée, le Journal présente le nouvel état et aucune action ancienne ne peut être exécutée. Une invitation contextuelle remplace les réouvertures ordinaires proposées. Les gestes urgents restent à arbitrer avec la validation des parcours, en particulier le Chasseur et la succession.

Après validation, l’ordre proposé est le suivant.

1. Fixer les cas rouges du Journal et des fenêtres d’action, y compris la permission, le jeton de phase, le mode secret et le routage worker, avant de modifier PlayerMenu ou GameController.
2. Migrer les parcours joueur par tranches, en gardant la présentation des sons et des cinématiques intacte. Vérifier les actions de nuit, la double cible et le repli de reconnexion avant de retirer une ouverture automatique.
3. Migrer l’administration par fonction. Préserver autorisations, valeurs enregistrées et actions existantes. Confiner la supervision et ses données à l’essai.
4. Appliquer la [recette](recette.md), comparer les paquets par destinataire et vérifier les enchaînements réels jusqu’à 24 joueurs sur Paper, puis recompiler le candidat. La [classification complète](audit.md) détermine la destination de chaque écran V9.

Pour essayer sur Windows, lancer `Comparer-Nocturne-V9.1.bat` puis rejoindre `127.0.0.1:25597` dans Minecraft Java 26.3. Dans une nouvelle copie, accorder l’opérateur au profil local depuis la console. La commande `/ux` ouvre le comparateur. Ouvrir un thème, puis choisir le livre V9 à gauche ou le livre V9.1 à droite. Pour revenir d’un écran V9, fermer le menu et relancer `/ux`. Les raccourcis `/ux avant vote`, `/ux apres vote`, `/ux apres vote-secret` et `/ux apres expire` donnent accès à des cas précis.

Le comparateur ouvre le vrai rendu V9 sur ce banc d’essai. Les actions de l’administration V9 s’appliquent à cette instance locale séparée. Les nouveaux menus utilisent un scénario fictif par visiteur. La galerie côte à côte rassemble exclusivement des fichiers F2 originaux dans `%LOCALAPPDATA%/Nocturne-V91-UX/recette/comparaison.html`.
