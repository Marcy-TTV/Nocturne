# Clients Minecraft pour le laboratoire Nocturne

Ce processus lance de vrais clients Java **26.3** sur le même ordinateur que Paper. Ils se connectent au serveur, reçoivent ses paquets et cliquent dans le Journal avec les paquets Minecraft habituels. Le pont local transmet leurs consignes et leur état au plugin.

Le [lanceur principal des bots](../../Lancer-bots.bat) utilise jusqu’à 24 pseudos (`BOT1` à `BOT24`) et le pont du [serveur de test local](../../Lancer-serveur-test.bat) par défaut, avec connexion à la demande depuis `/nocturne test` (aucune connexion automatique au démarrage). Le mode hors ligne exige le démarrage explicite du serveur local sur `127.0.0.1:25576` (capacité de 30 connexions pour accueillir jusqu’à 24 bots et un administrateur spectateur). Pour le serveur authentifié, utiliser le lanceur de ce dossier ou l’argument `--online` sur le lanceur principal.

## Préparer les comptes

### Paper privé hors ligne sur un VPS Linux

Dans `plugins/Nocturne/config.yml` sur le VPS, ajouter `allowOfflineBotsOnMainServer: true` à la racine, puis redémarrer Paper. Ce mode exige impérativement `online-mode=false`, `server-ip=127.0.0.1` et `server-port=25565` dans `server.properties` (accéder au serveur via tunnel SSH ; une whitelist ne protège jamais contre l’usurpation de pseudo en mode hors ligne). Laisser l’option à `false` sur les autres serveurs.

Déployer le JAR et le dossier `tools/connected-bots` sur le **même VPS**. Si le dossier est sous la racine Paper, exécuter :

```sh
cd tools/connected-bots
cp config.vps.example.json config.vps.json
pnpm install --frozen-lockfile
node nocturne-bots.cjs --offline config.vps.json
```

Adapter `bridgeFile` si le dossier du lanceur se trouve ailleurs. Le chemin est relatif à `config.vps.json`. Le processus doit pouvoir lire le manifeste généré dans le dossier du plugin. Le pont HTTP reste sur `127.0.0.1` et exige son jeton. Les bots se connectent au port Minecraft `127.0.0.1:25565`. Paper doit donc accepter les connexions IPv4 locales sur ce port. N’exposez pas le pont ni son manifeste. Le mode hors ligne ne garantit pas l’identité des pseudos : réservez l’accès réseau à des personnes de confiance et évitez tout proxy public qui ferait apparaître ses connexions comme locales.

En jeu, utiliser `/nocturne test` avec `nocturne.admin`. Les options du lanceur sont exclusives : `--offline` pour le VPS, `--local` pour l’instance dédiée, `--online` pour Microsoft. Le fichier `config.vps.json` ne contient aucun compte Microsoft.

### Paper avec authentification Microsoft

Il faut un compte Microsoft possédant Minecraft Java et un profil Java distinct pour chaque bot connecté. Pour **11 bots et toi**, prépare 11 autres comptes Java. Les pseudonymes de ces comptes restent ceux de leurs profils Minecraft. Ajoute-les à la liste blanche depuis la console Paper si elle est active. Conserve les réglages d’authentification et de profil sécurisé du serveur.

1. Pour une nouvelle installation, installe Node.js 22 ou plus récent et pnpm. Le lanceur Windows utilise le runtime local `%LOCALAPPDATA%\Nocturne\runtime\node.exe` lorsqu’il est présent.
2. Copie `config.example.json` vers `config.json`.
3. Dans `accounts`, remplace les exemples par les pseudonymes Java exacts des comptes réservés aux bots. Vérifie `minecraftPort` et `bridgeFile` si tu utilises un autre dossier ou port.
4. Depuis ce dossier, exécute `pnpm install --frozen-lockfile` puis `pnpm autoriser`. Autorise les comptes dans l’ordre indiqué, via le site Microsoft et les codes d’appareil affichés. Un profil différent du pseudo configuré est refusé. Cette étape prépare les comptes avant le lancement d’une partie.
5. Démarre Paper, puis double-clique sur `Lancer-bots.bat` ou exécute `pnpm start`.
6. En jeu, ouvre `/nocturne test` et lance une partie avec les comptes choisis. Le processus ouvre les connexions Minecraft à la demande du plugin. Si une autorisation a expiré, suis les instructions affichées dans la console.
7. Garde la console des bots ouverte pendant la partie. Ctrl+C coupe les connexions des bots.

Il n’y a pas de mot de passe à mettre dans `config.json`. Le cache d’authentification est propre à chaque compte, sous `%LOCALAPPDATA%\Nocturne\bot-auth` sur Windows. Garde ce dossier et les codes d’appareil privés. La bibliothèque effectue l’authentification Microsoft, récupère les certificats du profil et applique la procédure de session de Minecraft. [Documentation du client](https://github.com/PrismarineJS/node-minecraft-protocol/blob/master/docs/API.md)

Le pont HTTP écoute sur l’adresse de boucle locale. `bridgeFile` désigne le fichier généré par le plugin. Le processus attend le pont si Paper n’est pas démarré et déconnecte les bots s’il perd le pont pendant plusieurs secondes. Exécute un seul processus de bots pour ce serveur.

Le client headless refuse les packs de ressources et utilise les objets vanilla lorsqu’un pack est facultatif. Un serveur exigeant un pack décidera lui-même de refuser la connexion. Si Paper présente un règlement, lis celui qui apparaît dans la console et, si tu l’acceptes pour ces comptes, ajoute `"acceptCodeOfConduct": true` à la configuration avant de relancer le processus.

La compatibilité 26.3 utilise des révisions Prismarine épinglées, car le support de cette version est en cours d’intégration. Le fichier de verrouillage maintient la même version du protocole et des dépendances. [Suivi de la compatibilité 26.3](https://github.com/PrismarineJS/node-minecraft-protocol/pull/1553)

## Vérifier le client

`pnpm test` teste la sérialisation des paquets 26.3, les contrôles de fenêtre, l’identité de profil et le mode Microsoft configuré. Ces tests utilisent une connexion factice en mémoire. Une recette de connexion Microsoft complète et une partie avec 11 bots nécessitent les comptes et autorisations décrits plus haut.
