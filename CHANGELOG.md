# Journal des changements

## 1.0.0 — 7 décembre 2026

Première version stable sur le périmètre activé de RC3 (`a961899`), après GO de la validation indépendante. Aucun changement de gameplay lors de la promotion. JAR, pack et distribution redistribuable : [notes complètes en français](docs/releases/1.0.0.md). Verrous et limites conservés ; expérience collective humaine et audit de sécurité non entièrement validés, Cloudflare reporté.

## 1.0.0-dev — Nocturne V8

- Le Val fortifié et l’Observatoire disposent de 24 places, d’une ambiance de phase et de pistes originales. Le Val propose un plan de visite. Les arènes intégrées conservent les anciennes cartes.
- Le Journal propose les ateliers de vote et de nuit, les préférences de mouvement et de son, les chroniques publiques et leur relecture, des statistiques par rôle et des distinctions cosmétiques.
- Les profils de soirée et compositions mémorisées préparent la partie. Les Veillées du Val proposent le débat ouvert, le Tribunal, les plaidoiries et des pouvoirs optionnels. Le profil classique garde ses règles habituelles.
- Les fins naturelles présentent un emblème et une musique propres au résultat sur les arènes intégrées. La relecture inclut l’issue publique. Un arrêt administratif préserve la confidentialité des cartes.
- La reconnexion d’un vivant reprend son rôle après confirmation du retour au siège. Les statistiques comptent une seule fois les bulletins présents au dépouillement, y compris quand le dernier bulletin clôt un scrutin express.
- Le pilote de bots lit les points de suspension des titres de menu, ce qui rétablit les clics automatisés de la meute et de l’élection du Capitaine.

## 1.0.0-dev — Stratégies de bots et expérience de jeu

- Le comportement stratégique combine les scrutins clos, les indices publics et les informations privées du rôle. Les tempéraments modifient la prise de risque et les choix restent reproductibles par graine.
- Le Journal détaille les pouvoirs et donne accès à la Chronique de fin de partie. Les comptes à rebours privés restent visibles par les seuls joueurs qui peuvent agir. Les cinématiques de phase s’ajustent aux délais de la partie.
- Les campagnes autonomes comparent les compositions, les comportements et les issues, puis exportent les durées et les résultats par rôle et camp en CSV.
- Le format de rapport 2 mémorise la politique des bots. Les rapports antérieurs sont rejoués avec la politique historique et le moteur courant.

## 1.0.0-dev — Fiabilité des parties et des replays

- Un second tour sans bulletin choisit le Capitaine parmi les finalistes encore en lice. Les notifications de connexion répétées ne rallongent pas le délai de grâce. Une nouvelle partie sur le même moteur repart de la graine initiale avec un audit distinct.
- La nuit, l’aube et le vote gardent une seule annonce par cycle. À la reconnexion, le rôle est rappelé en privé. Le Journal affiche le partenaire des Amoureux et réserve les stocks de potions à la Sorcière.
- Un fichier de récupération joueur illisible est conservé et bloque le démarrage du plugin. La restauration conserve les points de vie accordés par les effets. Une sortie dont la restauration échoue conserve la sauvegarde pour une nouvelle tentative.
- Les rapports de simulation conservent les règles accélérées et sont sérialisés en arrière-plan. Un agent de bots absent libère le lobby après le délai de grâce, même pendant les préparatifs.

## 1.0.0-dev — Stabilisation complète Paper 26.3, sécurité production et correctifs B1–B11

Compilation complète opérationnelle sous **Java 25** et **Paper 26.3** (`26.3.build.242-stable`), génération de `build/libs/Nocturne-1.0.0-dev.jar`, durcissement de sécurité pour les serveurs publics et campagne complète de stabilisation B1–B11 :

- **Sécurité production et pont de bots (`BotBridge` / `ConfigService` / `NocturnePlugin`)** :
  - Désactivation par défaut de `BotBridge` en production (`connected-bots.enabled: false` dans `config.yml`) : aucun port HTTP local n'est ouvert et aucun fichier `connected-bots-bridge.json` n'est conservé sur disque sans activation explicite.
  - Activation automatique et transparente pour le serveur local de test (`Lancer-serveur-test.bat` / `start-local.ps1`) grâce à `-Dnocturne.localOfflineBots=true`.
  - Fermeture complète de l'`ExecutorService` HTTP dans `BotBridge.close()`, refus d'usurpation de tout compte opérateur ou `nocturne.admin` en mode hors ligne, et restriction stricte de `allowOfflineBotsOnMainServer` aux instances liées à la boucle locale IPv4 (`server-ip=127.0.0.1`), sans jamais reposer sur une liste blanche en mode `online-mode=false`.
- **Commandes joueurs et serveurs multi-modes (`/nocturne <join|leave|admin|test>`)** :
  - Ajout de `dedicated-auto-join` (`true` par défaut pour serveur dédié ; `false` pour serveur multi-modes) et ouverture de `/nocturne join` et `/nocturne leave` (alias `/lg`) à tous les joueurs sans permission opérateur, tandis que `admin` et `test` restent protégés par `nocturne.admin` (avec repli de `/nocturne test` vers le laboratoire interne lorsque `BotBridge` est désactivé).
- **Correctifs B1 à B11** :
  - **B1** : Connexion à la demande des bots locaux (`BOT1` à `BOT24`, 0 auto-connexion au démarrage du worker), prise en charge de `1 admin + 11 bots` jusqu'à `1 admin spectateur + 24 bots` (serveur local configuré à 30 places, plafond strict de 24 participants en jeu), déconnexion propre et parties successives sans redémarrer Paper.
  - **B2** : Refonte de `WinConditionEvaluator` séparant camp et objectif personnel : priorité stricte du couple d'Amoureux de camps opposés tant qu'il est vivant, cas explicite d'impasse (`DRAW`) pour le couple Loup Blanc + Loup-Garou ordinaire, exigence d'au moins un loup loyal vivant pour la victoire de la meute, et égalité si seul un neutre survit.
  - **B3** : Enrichissement de `BotPolicy` : ralliement du vote nocturne de meute (`PACK_VOTE`), protection systématique du partenaire amoureux sur les actions hostiles (dont `WHITE_KILL`), et utilisation effective de la potion de mort par la Sorcière `STRATEGIC`, tout en préservant le déterminisme par graine.
  - **B4** : Intégrité des compteurs après `ABANDON` dans `GameSession.tick()` (aucune seconde retranchée aux nouveaux tours/prompts `SHOOT` et `SUCCESSOR` ni à une fenêtre de révision nouvellement ouverte), mode développement 3–24 joueurs (`GameRules.devRules`) et seuils sûrs `withConnectedBotMinimums` pour les bots TCP accélérés.
  - **B5** : Saut automatique des tours nocturnes sans cible légale (dont `PACK` lors d'un duel Loup Blanc contre Loup-Garou) et réévaluation immédiate des phases restaurées après un abandon.
  - **B6** : Restauration atomique sécurisée (`GameController.restore`, `resetLobby`, `SnapshotStore`) évitant toute perte de protection d'arène en cas d'échec et restituant fidèlement l'inventaire et le `GameMode` des joueurs déconnectés morts en `SPECTATOR` lorsqu'ils reviennent après la partie.
  - **B7** : Maintien de `/nocturne admin` ouvert pendant les transitions de phase (`GuiMenu.independent()`), confirmations liées à `sessionId`, chargement des `presets` de `roles.yml`, et affichage dans `AdminMenu` des statistiques des joueurs présents ainsi que hors ligne (`StatsService.listAll`).
  - **B8** : Filtrage des votes par clic sur avatar pour ignorer tout spectateur ou joueur invisible (`seated`, non-`SPECTATOR`, `canSee`).
  - **B9** : Affichage en temps réel des bulletins de meute (`Choix de : …`) sur les cibles de `PACK_VOTE` via `GameSession.voteBallots()`.
  - **B10** : Identification par `uuid` de la victoire individuelle du Bouffon.
  - **B11** : Verrouillage complet du Journal au lobby (touches numériques `1–9` et curseur), application des modèles `nocturne:vote` et `nocturne:power` du pack de ressources, et branchement complet des clés de `messages_fr.yml`.

Le détail des vérifications exécutées (suites `engineTest` et `test`, campagnes de 1 000 et 10 000 parties, tests Node.js et recette E2E sur serveur Paper 26.3 isolé) est consigné dans [VALIDATION.md](docs/testing/validation-history.md).

---

## Développement initial

Création originale de Nocturne dans un dépôt initialement vide : moteur de partie séparé de Paper, dix rôles, intentions nocturnes, votes, résolution des décès, victoires et interfaces Minecraft. Ajout de la génération d’arène dédiée, des réglages YAML, des messages français, de Dialogs d’administration natifs et d’un pack optionnel de douze icônes originales avec son générateur reproductible.

Les inspirations de gameplay de Léo Melki et Shytoos sont créditées. Aucun code Java ni asset de leur projet n'est réutilisé.
## 1.0.1 — candidat de correction

- Version du plugin portée à 1.0.1 sur la branche de finalisation.
- Administration : les bloqueurs réels de composition et l’état du pack sont visibles dans le GUI.
- Pack : distribution HTTPS publique facultative et empreinte SHA-1 vérifiée.
- Windows : lanceur `Nocturne.bat` avec console Paper interactive, contrôle du port local et verrou anti-double démarrage.
- Les verrous Petite Fille, Gitane/Spiritisme et Garde Champêtre/Événements restent explicitement documentés ; aucune fonctionnalité incomplète n’est présentée comme jouable.
