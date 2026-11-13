# Parties de test avec des clients Minecraft

`/nocturne test` et `/lg test` ouvrent **Parties avec bots** avec la permission `nocturne.admin`. Le preset **Partie classique** réserve onze places pour les clients automatisés et une pour toi. Les autres modèles sont **Partie personnalisée**, **Test d’un rôle**, **Test des interactions**, **Partie contrôlée** et **Bots autonomes**. Tous les modèles peuvent servir de base à une copie personnalisée.

## Démarrer sur le serveur de test Windows

Pour jouer sans autoriser de comptes de bots, lancer [Lancer-serveur-test.bat](../Lancer-serveur-test.bat), attendre **Done**, puis ouvrir [Lancer-bots.bat](../Lancer-bots.bat). Les onze clients BOT1 à BOT11 rejoignent automatiquement **127.0.0.1:25576**. Dans la console de ce serveur, saisir `op VOTRE_PSEUDO` avec le pseudo de ton client. En jeu, choisir **Partie classique** dans `/nocturne test` et se déclarer prêt dans le Journal.

Cette instance utilise `serveur-nocturne-local/` pour son monde et ses données. Elle écoute exclusivement sur `127.0.0.1`. Le serveur authentifié conserve ses données dans `serveur-test/` et son lanceur `Lancer-serveur.bat`. Après une partie locale, les bots se déconnectent proprement. Lancer un autre preset les reconnecte selon la composition choisie.

### Mode de test accéléré (Développement & Intégration)
Pour exécuter des campagnes de tests automatisés rapides de bout en bout sur le serveur Paper avec des bots connectés sans attendre les durées normales des phases (12s, 120s, 75s...) :
- **Activation explicite par JVM** : ajouter `-Dnocturne.acceleratedTest=true` aux arguments Java du serveur Paper.
- **Activation explicite par configuration** : définir `accelerated-test: true` dans le `config.yml`.
- **Comportement garanti** :
  - Désactivé par défaut (ne modifie jamais les parties normales).
  - Réduit les temporisations de transition et d'attente à ~1 à 2 secondes.
  - Progression immédiate dès que tous les joueurs ou votes requis sont complétés (`shortenCollective()`).
  - Toutes les règles, validations d'inventaires, événements réels du protocole, rôles et conditions de victoire sont strictement préservés sans contournement.
  - Permet d'enchaîner des parties complètes en 15 à 60 secondes au lieu de plusieurs minutes.

## Démarrer avec des comptes authentifiés

1. Indique les onze pseudonymes Java exacts dans `accounts` dans [config.json](../tools/connected-bots/config.json). Pour une nouvelle installation, utilise [config.example.json](../tools/connected-bots/config.example.json).
2. Lance [Autoriser-bots.bat](../Autoriser-bots.bat). Suis la connexion Microsoft pour chaque compte. Chaque bot doit avoir son propre profil Minecraft Java avec une licence. Les codes et les sessions restent sur ton ordinateur.
3. Démarre [Lancer-serveur.bat](../Lancer-serveur.bat). Si la liste blanche est active, ajoute chaque compte avec `whitelist add PseudoDuBot` depuis la console du serveur.
4. Depuis une console, lance `Lancer-bots.bat --online` et laisse sa fenêtre ouverte. En jeu, ouvre `/nocturne test`. **Comptes de bots** doit afficher les comptes configurés.
5. Choisis **Partie classique**, puis **Lancer la partie**. Déclare-toi prêt depuis le Journal de Nocturne. Les bots rejoignent le serveur et se déclarent prêts avec des clics dans leur Journal. La supervision affiche les comptes, joueurs humains et préparatifs d’arène encore attendus.
6. Quand le roster est complet et prêt, Nocturne démarre la partie dans son arène. Les phases utilisent les durées du serveur. Joue avec le Journal habituel. Les bots sont visibles aux emplacements attribués par le jeu, selon les mêmes règles de visibilité que les autres participants.

Le profil Java détermine le pseudo affiché en jeu. Le GUI permet d’associer un compte à chaque place ou de laisser Nocturne choisir parmi les comptes disponibles. Les rôles imposés doivent respecter les quantités de la composition. Les places restantes sont attribuées par le moteur avec la seed du preset. Les presets personnalisés sont dans `plugins/Nocturne/connected-bot-presets.yml`.

## Contrôle et limites

Dans **Supervision**, sélectionne un bot pour consulter son rôle, le passer en contrôle manuel ou lui donner une action et une cible. Le client reçoit une consigne de clic. Le Journal et le moteur valident toujours le tour, l’action et la cible au moment du clic. Une consigne devenue périmée ne valide aucune action. Une pause de l’automatisation conserve les timers de la partie. Les actions manuelles restent disponibles. Pour laisser plus de temps aux joueurs, mets aussi la partie en pause depuis l’administration normale.

Le serveur gère les bots comme des joueurs, avec téléportations, rôles, sons, menus, votes, effets et conditions de victoire de Nocturne. Une fois le résultat affiché, le retour au lobby nettoie la partie et déconnecte les comptes du test. Les résultats du test ne sont pas comptés dans les statistiques habituelles. Les clients headless jouent via le Journal. Ils restent aux emplacements prévus par Nocturne et déclinent les packs de ressources.

Le pont HTTP est réservé à la boucle locale et protégé par un jeton renouvelé au démarrage. Il transmet des consignes de connexion et de clic. Le lanceur hors ligne exige un pont explicitement activé pour le port de l’instance locale. Sur le serveur authentifié, Microsoft et le protocole Minecraft restent gérés par le processus externe. Voir la [documentation du lanceur](../tools/connected-bots/README.md) pour une autre installation.

**Diagnostics du moteur**, accessible depuis le même menu, conserve les anciennes simulations pour tester des règles isolées et reproduire des scénarios. Ces diagnostics n’utilisent pas de clients Minecraft.

## Vérifications

La compilation complète et les suites Java et Node ont été exécutées. Sur Paper 26.3 isolé en mode en ligne avec profils sécurisés et liste blanche, le plugin a démarré, le pont a refusé un jeton invalide et accepté les sondages autorisés, puis le serveur s’est arrêté proprement. Un autre serveur isolé a permis de tester le GUI avec un client protocolaire de recette, sans lancer de bots. Les commandes, l’édition et l’enregistrement de presets ainsi que le refus d’un lancement hors ligne ont été vérifiés.

La recette locale a utilisé onze clients automatisés et un client Minecraft protocolaire pour l’administrateur. Paper a listé BOT1 à BOT11 avant la partie, puis un client spectateur a reçu les onze entités à des emplacements distincts dans l’arène. Le lancement depuis le GUI, les rôles, la protection, l’inspection, les potions, les votes et les éliminations ont été observés. La partie s’est terminée par une victoire de la meute et les onze bots se sont déconnectés. La recette a raccourci les compteurs en utilisant les valeurs minimales autorisées dans un dossier de vérification séparé. L’instance livrée conserve les durées habituelles. Les deux lanceurs Windows ont aussi été vérifiés ensemble sur `127.0.0.1:25576`.

Les 98 tests Java, les 88 tests autonomes du moteur et les 5 tests Node passent. La connexion avec des comptes Microsoft reste une recette distincte. Le rendu dans le client graphique officiel n’a pas été vérifié.
