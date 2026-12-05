# Parties de test avec des clients Minecraft

`/nocturne test` (alias `/lg test`, permission `nocturne.admin`) ouvre les parties avec bots lorsque le pont est actif. Sinon, la commande ouvre les diagnostics du moteur. Les clients automatisés jouent dans la vraie arène ; les simulations du [laboratoire](laboratory.md) utilisent uniquement le moteur de règles.

## Installer le worker

Le worker Node.js se trouve dans [`tools/connected-bots`](../../tools/connected-bots/README.md). Installer Node.js 22 ou plus récent et pnpm, copier [config.example.json](../../tools/connected-bots/config.example.json) vers un fichier privé `config.json`, puis suivre le guide du worker pour configurer les comptes et le chemin du pont.

```sh
cd tools/connected-bots
pnpm install --frozen-lockfile
pnpm autoriser
pnpm start
```

Le mode en ligne demande un compte Microsoft possédant Minecraft Java pour chaque bot. Sur le serveur dédié aux tests, activer `connected-bots.enabled: true` dans `plugins/Nocturne/config.yml`, puis redémarrer Paper. Les bots se connectent à la demande du plugin, sans entrée automatique au démarrage du worker.

## Préparer une partie

Les modèles comprennent **Partie classique** (un joueur et onze bots), **Partie personnalisée**, **Test d’un rôle**, **Test des interactions**, **Partie contrôlée** et **Bots autonomes**. Une partie accepte jusqu’à 24 participants ; prévoir une connexion supplémentaire pour un administrateur spectateur. Les modèles peuvent être copiés pour personnaliser une recette.

Ouvrir `/nocturne test`, choisir la composition et les réglages, puis lancer. Le Journal permet de se déclarer prêt. Les clients reçoivent les paquets habituels du serveur et déclinent les packs de ressources : ces essais ne remplacent pas une vérification graphique et sonore dans le client officiel.

## Isolation et confidentialité

En production, `connected-bots.enabled: false` est la valeur par défaut : aucun pont HTTP local ni manifeste de connexion n’est créé. Lorsqu’il est activé, le pont reste sur la boucle locale et exige un jeton renouvelé au démarrage. Ne pas exposer son port, son fichier `connected-bots-bridge.json` ni les caches Microsoft.

Le [guide du worker](../../tools/connected-bots/README.md) décrit aussi les modes hors ligne réservés aux serveurs privés et leurs contrôles de port et d’adresse. Les lanceurs Windows propres au poste du mainteneur restent locaux ; ils ne sont pas requis pour cette installation.

## Preuves

La [validation V9.1](../v9.1/validation.md) documente les parties sur Paper jusqu’à 24 clients, les variantes, la reconnexion et les contrôles du client officiel. Les [validations historiques](validation-history.md) décrivent les anciennes recettes. Les tests Node du worker se lancent avec `pnpm test` ; la compilation et les suites Java utilisent le wrapper Gradle à la racine.
