# Essai personnel du candidat V10

Ce guide concerne un **candidat intermédiaire testable**, pas une V10 complète. Consulter le [suivi d’implémentation](implementation-status.md) et la [matrice des 52 interactions](critical-interaction-execution.md) pour les preuves acquises et restantes. Les recettes techniques jusqu’à 24 clients ne remplacent pas une partie entre amis sur le client officiel. Aucune fusion dans `main` avant l’essai du propriétaire.

## Préparer et lancer

1. Sur une copie de test du serveur **arrêté**, installer `build/libs/Nocturne-1.0.0-dev.jar` dans `plugins/`. Ce nom historique est stable ; relever l’empreinte du JAR effectivement essayé. Utiliser **Java 25, Paper 26.3 build 242 et Minecraft Java officiel 26.3**. Conserver la copie autorisée de la carte existante et le pack correspondant au candidat ; la carte propriétaire n’est pas fournie par ce guide.
2. En jeu, ouvrir `/nocturne admin` avec la permission `nocturne.admin` (opérateur par défaut), puis **Préparer la partie → Règles et durées**. Cliquer sur **Profil : Classique V9.1** ou **Profil : Thiercelieux** pour basculer. En Thiercelieux, **Village : oui/non** active ou désactive les métiers et logements pour la prochaine partie. Ces choix se font au lobby.
3. Revenir à **Préparer la partie → Composition** : choisir une **Présélection** adaptée ou **Ajuster aux présents** après les inscriptions. Un clic gauche ajoute un rôle, un clic droit en retire un ; le total doit correspondre aux participants. **Compositions nommées** permet d’enregistrer et de charger une distribution du profil choisi. Garder l’arène habituelle et vérifier son état dans **Arène**.
4. Chaque ami utilise `/nocturne join`, puis `/nocturne journal` et **Je suis prêt**. Avec 6 à 24 participants prêts et une composition acceptée, l’administrateur revient à **Administration → Démarrer la partie**. En cours de jeu, le Journal propose l’action du moment et **Mon rôle** ; **Aide → Almanach des rôles** présente les rôles disponibles du profil. **Mettre en pause** et **Reprendre** sont dans Administration.

## Recette humaine à renseigner

Noter pour chaque ligne **réussi**, **échec** ou **non essayé**, avec l’heure et les points de vue concernés. Un résultat ci-dessous est attendu ; il ne constitue pas une validation déjà acquise.

| Essai | Manipulation | Résultat attendu | Résultat observé |
|---|---|---|---|
| Classique V9.1 | Jouer une partie de contrôle avec la composition habituelle, jusqu’au bilan et au retour au lobby. | Règles classiques et Bouffon d’origine conservés ; carte, ambiance et cinématiques habituelles. | À remplir |
| Thiercelieux | Au lobby, choisir ce profil, Village désactivé, puis une composition proposée. Consulter l’Almanach. | Composition séparée du Classique ; rôles et descriptions lisibles, aucun choix verrouillé distribuable. | À remplir |
| Village | Refaire une partie Thiercelieux avec **Village : oui**. Ouvrir **Journal → Métiers et logements** ; exercer les actions proposées au bon moment. | Logements et métiers publics cohérents ; confirmations compréhensibles ; effets logiques sans altération des blocs de la carte. | À remplir |
| GUI | Annuler une confirmation, rouvrir le Journal, essayer un double clic et Échap ; utiliser les boutons de retour et de page lorsqu’ils sont proposés. | Aucun usage dépensé par une annulation, aucune double action, aucun rôle ou bouton tronqué. | À remplir |
| Secrets | Comparer séparément l’écran d’un joueur concerné et celui d’un non-allié/observateur : Journal, chat, titres, infobulles et Chronique. | Seules les informations autorisées sont visibles ; découvertes privées et échanges de meute restent dans leur audience. Respecter les révélations publiques prévues par les règles. | À remplir |
| Audio et scènes | Observer une nuit et ses transitions avec le pack, puis vérifier le repli sans pack lors d’un autre essai. | Sons, musique et cinématiques surviennent au bon moment, sans révéler une identité secrète à une autre audience. Le plugin ne contrôle pas un vocal externe. | À remplir |
| Pause et reconnexion | Mettre en pause pendant une décision, reprendre, puis reconnecter un participant dans le délai prévu. Essayer un ancien menu conservé. | Temps de décision suspendu, état conservé, ancien choix devenu invalide refusé ; aucune capacité consommée rendue à nouveau disponible. | À remplir |
| Fin de partie | Consulter **Bilan**, revenir au lobby, puis comparer inventaire et position avec l’entrée en partie. | Résultat et gagnants cohérents ; restitution correcte, aucune scène ou action nocturne résiduelle. | À remplir |

## D06 et fonctions encore indisponibles

La **Petite Fille reste exclue de la distribution normale**. La recette suivante est réservée à un candidat de recette dédié lorsqu’il sera fourni : vérifier un aperçu réellement partiel pendant l’éveil collectif de la meute, un geste de découverte qui vise effectivement l’indice, l’absence de liste gratuite des Loups, l’exclusion de l’éveil individuel de la Mère et la fermeture de la scène lors d’une pause ou de sa fin. Comparer les vues Petite Fille, Loup et observateur. Le présent guide ne fournit aucun déverrouillage et ne déclare pas D06 validé.

**Gitane/Spiritisme** et **Garde Champêtre avec cartes Événement** restent indisponibles tant que les textes exacts requis ne sont pas vérifiés et leurs raccords terminés. Ne pas les forcer dans une composition. La livraison complète dépend encore des obligations ouvertes du suivi, notamment D06, ces règles manquantes, les preuves Paper finales et l’audit Cloudflare `security-audit` actuellement indisponible dans l’environnement.

Pour un incident, relever : date, empreinte du JAR, profil, état de Village, composition, nombre de participants, phase, action exacte, résultat attendu/obtenu et extrait horodaté du journal serveur. Garder toute capture de rôle dans un compte rendu privé, après la partie.
