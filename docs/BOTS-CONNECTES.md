# Parties de test avec des clients Minecraft

`/nocturne test` et `/lg test` ouvrent **Parties avec bots** avec la permission `nocturne.admin` lorsque le pont de clients connectés est actif (ou redirigent directement vers **Diagnostics du moteur** en informant l'administrateur lorsque le pont externe est désactivé en production). Le preset **Partie classique** réserve onze places pour les clients automatisés et une pour toi (12 participants). Les autres modèles sont **Partie personnalisée**, **Test d’un rôle**, **Test des interactions**, **Partie contrôlée** et **Bots autonomes** (jusqu’à 24 bots + administrateur spectateur). Tous les modèles peuvent servir de base à une copie personnalisée.

## Sécurité par défaut en production et activation

Par mesure de sécurité sur les serveurs publics, le pont HTTP local (`BotBridge`) est **désactivé par défaut** dans `config.yml` (`connected-bots.enabled: false`) :
- En production, aucun port HTTP local n’est ouvert et aucun fichier `connected-bots-bridge.json` n’est écrit (tout descripteur résiduel est également supprimé au démarrage).
- Sur le serveur de test Windows ([Lancer-serveur-test.bat](../Lancer-serveur-test.bat) / `tools/connected-bots/start-local.ps1`), la propriété JVM `-Dnocturne.localOfflineBots=true` active automatiquement le pont sur `127.0.0.1:25576` sans modifier `config.yml`.
- Sur un serveur en ligne dédié aux tests avec comptes Microsoft authentifiés (`Lancer-serveur.bat`), passer `connected-bots.enabled: true` dans `plugins/Nocturne/config.yml` puis redémarrer Paper.
- En mode hors ligne, Nocturne interdit strictement à tout bot d’usurper ou de piloter un compte opérateur ou détenteur de `nocturne.admin`, et restreint `allowOfflineBotsOnMainServer` (port `25565`) exclusivement aux instances liées à la boucle locale IPv4 (`server-ip=127.0.0.1`), car une liste blanche (`white-list=true`) ne constitue jamais une authentification en mode `online-mode=false`.

## Démarrer sur le serveur de test Windows

Pour jouer sans autoriser de comptes Microsoft, lancer [Lancer-serveur-test.bat](../Lancer-serveur-test.bat), attendre **Done**, puis ouvrir [Lancer-bots.bat](../Lancer-bots.bat). Le lanceur prépare jusqu’à 24 profils (`BOT1` à `BOT24`) **sans les connecter automatiquement au lobby**, puis connecte uniquement à la demande les bots requis par la partie choisie dans `/nocturne test` (par exemple 11 bots avec l’administrateur joueur pour **Partie classique** à 12 participants, ou 24 bots avec l’administrateur spectateur — soit 25 connexions sur le serveur local configuré à 30 places dans `server.local.properties`, tout en respectant le plafond de 24 participants actifs). Dans la console de ce serveur, saisir `op VOTRE_PSEUDO` avec le pseudo de ton client. En jeu, choisir un preset dans `/nocturne test`, le lancer, puis se déclarer prêt dans le Journal si une place humaine est réservée.

Cette instance utilise `serveur-nocturne-local/` pour son monde et ses données. Elle écoute exclusivement sur `127.0.0.1`. Le serveur authentifié conserve ses données dans `serveur-test/` et son lanceur `Lancer-serveur.bat`. Après une partie locale ou une annulation, les bots se déconnectent proprement et libèrent leurs places ; lancer un autre preset les reconnecte sans redémarrer Paper.

### Mode de test accéléré (Développement & Intégration)
Pour exécuter des campagnes de tests automatisés rapides de bout en bout sur le serveur Paper avec des bots connectés sans attendre les durées normales des phases (12s, 120s, 75s...) :
- **Activation explicite par JVM** : ajouter `-Dnocturne.acceleratedTest=true` aux arguments Java du serveur Paper.
- **Activation explicite par configuration** : définir `accelerated-test: true` dans le `config.yml`.
- **Durées personnalisées et seuils sûrs TCP** : renseigner `accelerated-timers` avec les mêmes clés que `timers`, par exemple `accelerated-timers: {pack: 6, day-discussion: 4}`. Chaque valeur doit être un entier de 1 à 600 secondes. Pour les clés non surchargées explicitement dans `accelerated-timers`, `ConfigService.connectedTestRules()` applique automatiquement des durées minimales adaptées aux séquences multi-clics TCP des bots (`witch >= 6 s`, `mayor-election >= 6 s`, `day-vote >= 6 s`, `cupid >= 5 s`, `pack >= 5 s`, pouvoirs individuels `>= 4 s`, `day-discussion >= 3 s`, transitions `>= 2 s`). Le minimum de participants et la grâce de reconnexion restent ceux du serveur.
- Si un ancien fichier activait l’accélération avec des valeurs courtes dans `timers`, ces valeurs sont reprises dans `accelerated-timers` lorsque la nouvelle section est absente. Les bornes normales restent appliquées à `timers`.
- **Périmètre** : ces réglages s’appliquent aux parties lancées par le menu des bots connectés. Les parties normales conservent les durées de `timers` et leur fenêtre de révision. En mode accéléré, le scrutin se clôt lorsque tous les votants ont choisi une cible ou se sont abstenus.

## Démarrer avec des comptes authentifiés

1. Indique les onze pseudonymes Java exacts dans `accounts` dans [config.json](../tools/connected-bots/config.json). Pour une nouvelle installation, utilise [config.example.json](../tools/connected-bots/config.example.json).
2. Lance [Autoriser-bots.bat](../Autoriser-bots.bat). Suis la connexion Microsoft pour chaque compte. Chaque bot doit avoir son propre profil Minecraft Java avec une licence. Les codes et les sessions restent sur ton ordinateur.
3. Active `connected-bots.enabled: true` dans `serveur-test/plugins/Nocturne/config.yml`, puis démarre [Lancer-serveur.bat](../Lancer-serveur.bat). Si la liste blanche est active, ajoute chaque compte avec `whitelist add PseudoDuBot` depuis la console du serveur.
4. Depuis une console, lance `Lancer-bots.bat --online` et laisse sa fenêtre ouverte. En jeu, ouvre `/nocturne test`. **Comptes de bots** doit afficher les comptes configurés.
5. Choisis **Partie classique**, puis **Lancer la partie**. Déclare-toi prêt depuis le Journal de Nocturne. Les bots rejoignent le serveur et se déclarent prêts avec des clics dans leur Journal. La supervision affiche les comptes, joueurs humains et préparatifs d’arène encore attendus.
6. Quand le roster est complet et prêt, Nocturne démarre la partie dans son arène. Les phases utilisent les durées du serveur. Joue avec le Journal habituel. Les bots sont visibles aux emplacements attribués par le jeu, selon les mêmes règles de visibilité que les autres participants.

Le profil Java détermine le pseudo affiché en jeu. Le GUI permet d’associer un compte à chaque place ou de laisser Nocturne choisir parmi les comptes disponibles. Les rôles imposés doivent respecter les quantités de la composition. Les places restantes sont attribuées par le moteur avec la seed du preset. Les presets personnalisés sont dans `plugins/Nocturne/connected-bot-presets.yml`.

## Contrôle et limites

Dans **Supervision**, sélectionne un bot pour consulter son rôle, le passer en contrôle manuel ou lui donner une action et une cible. Le client reçoit une consigne de clic. Le Journal et le moteur valident toujours le tour, l’action et la cible au moment du clic. Une consigne devenue périmée ne valide aucune action. Une pause de l’automatisation conserve les timers de la partie. Les actions manuelles restent disponibles. Pour laisser plus de temps aux joueurs, mets aussi la partie en pause depuis l’administration normale.

Le serveur gère les bots comme des joueurs, avec téléportations, rôles, sons, menus, votes, effets et conditions de victoire de Nocturne. Une fois le résultat affiché, le retour au lobby nettoie la partie et déconnecte les comptes du test. Si le processus des bots devient indisponible, le serveur lui laisse 30 secondes pour revenir, puis libère le lobby, y compris pendant la préparation. Les résultats du test ne sont pas comptés dans les statistiques habituelles. Les clients headless jouent via le Journal. Ils restent aux emplacements prévus par Nocturne et déclinent les packs de ressources.

Le pont HTTP est réservé à la boucle locale et protégé par un jeton renouvelé au démarrage. Il transmet des consignes de connexion et de clic. Le lanceur hors ligne exige un pont explicitement activé pour le port de l’instance locale. Sur le serveur authentifié, Microsoft et le protocole Minecraft restent gérés par le processus externe. Voir la [documentation du lanceur](../tools/connected-bots/README.md) pour une autre installation.

**Diagnostics du moteur**, accessible depuis le même menu, conserve les anciennes simulations pour tester des règles isolées et reproduire des scénarios. Ces diagnostics n’utilisent pas de clients Minecraft.

## Vérifications

La compilation complète Java 25 / Paper 26.3, les suites `engineTest` et `test` (incluant les campagnes de 1 000 et 10 000 parties simulées) et la suite Node.js ont été exécutées. Sur Paper 26.3 isolé sans option de test, le plugin ne démarre aucun pont HTTP et n’écrit aucun descripteur `connected-bots-bridge.json`. Lorsque le pont est activé, il refuse tout jeton invalide, accepte uniquement les sondages authentifiés et éteint proprement son `ExecutorService` à l’arrêt.

Sur l’instance locale Paper 26.3 (`127.0.0.1:25576`, 30 connexions autorisées), le lanceur prépare les 24 profils (`BOT1` à `BOT24`) avec **0 auto-connexion** au démarrage, exécute aussi bien **Partie classique** (`1 admin + 11 bots`, soit 12 participants) que les parties complètes à **24 bots + 1 administrateur spectateur** (25 connexions, plafond de 24 participants respecté), supporte l’annulation en cours de partie, maintient `/nocturne admin` ouvert pendant les transitions de phase, et enchaîne plusieurs parties successives sans redémarrer Paper. La connexion réelle avec des comptes Microsoft et le rendu dans le client graphique officiel demeurent des recettes distinctes ; voir [VALIDATION.md](VALIDATION.md).
