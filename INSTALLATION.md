# Installation

## Prérequis

- Minecraft Java Edition 26.3.
- Paper 26.3 build 242. Consulter le périmètre de recette dans [VALIDATION.md](docs/VALIDATION.md).
- JDK **25**, sur Linux ou Windows 64 bits.
- Gradle fourni par le wrapper, accès HTTPS aux dépôts de dépendances et aux distributions officielles.
- Un serveur dédié de test avant toute utilisation avec des joueurs.

Ne renommer ni un JAR d'une autre version ni `api-version` pour simuler la compatibilité. La version inscrite dans le descripteur ne prouve pas que cette version du serveur est disponible ou a été exécutée.

## Compiler

À la racine du dépôt :

```sh
java -version
./gradlew clean build
```

Sous Windows, utiliser `gradlew.bat clean build` dans un terminal dont `JAVA_HOME` désigne le JDK 25. La sortie attendue se trouve dans `build/libs/`. Les résultats JUnit sont générés dans `build/test-results/test/` et le rapport HTML dans `build/reports/tests/test/`.

En environnement cloud, les exécutables éventuellement installés sous `/workspace/.tools` ne sont pas des prérequis universels : employer les instructions enregistrées dans les paramètres de cet environnement ou son script d'installation. Les processus d'un serveur ne survivent pas nécessairement à une restauration de l'environnement.

## Installer sur Paper

1. Télécharger Paper depuis sa distribution officielle et consulter son contrat de licence.
2. Démarrer une première fois le serveur avec Java 25, puis accepter personnellement l'EULA de Minecraft si ses conditions conviennent. Le projet ne l'accepte pas à votre place.
3. Arrêter le serveur. Copier le JAR Nocturne compilé dans `plugins/`.
4. Redémarrer et vérifier la console : Nocturne doit s'activer sans exception. Vérifier la présence des fichiers dans `plugins/Nocturne/`.
5. Attribuer la permission `nocturne.admin` à l'administrateur selon la gestion des permissions du serveur.
6. Ouvrir `/nocturne admin`, préparer l'arène et les rôles, puis suivre le [guide d'administration](ADMIN.md).

Ne pas utiliser `/reload` comme méthode de mise à jour. Arrêter et redémarrer le serveur pour remplacer une version du plugin.

## Mise à jour et retour arrière

1. Attendre le retour au lobby, puis arrêter Paper proprement.
2. Sauvegarder ensemble l’ancien JAR, `plugins/Nocturne/` et les mondes de l’arène. Conserver notamment `player_state.yml`, `stats.yml`, `roles.yml` et `config.yml`.
3. Déposer le nouveau JAR dans `plugins/`, puis vérifier au démarrage que les cartes et les compositions existantes sont proposées. Tester un départ et un retour au lobby sur une copie du serveur avant la prochaine soirée.
4. Si un retour arrière est nécessaire, arrêter Paper, conserver une copie datée des données produites depuis la mise à jour et restaurer ensemble le JAR et la sauvegarde précédente. Les parties jouées depuis cette sauvegarde restent dans la copie datée.

## Réseau cloud

La configuration de l'environnement doit autoriser les destinations réellement utilisées par le build et le téléchargement du serveur. Les domaines Paper nécessaires ont été proposés dans le brouillon :

- `repo.papermc.io` et `artifactory.papermc.io` pour les artefacts ;
- `docs.papermc.io` pour la documentation officielle ;
- `fill.papermc.io` pour la distribution des serveurs.

L'enregistrement d'un brouillon ne modifie pas à lui seul la politique du runtime et ne publie pas l'environnement. Le brouillon contient également `install_script` et `start_skill`, qui enregistrent l’installation réutilisable et les étapes de lancement/vérification. Leur sauvegarde a été confirmée avec publication requise ; elle n’exécute pas les scripts et n’applique pas les changements réseau. Vérifier et enregistrer les modifications dans les paramètres, puis publier l’environnement lorsque la configuration convient. Conserver le proxy, les certificats et les contrôles TLS/checksum. Un refus réseau n'est pas une raison de désactiver la vérification.

## Arène et sauvegardes

Les arènes intégrées génèrent leurs propres mondes par lots. Attendre la fin de la génération de l’Observatoire, du Val de la Lune ou du Val fortifié avant le lancement. Les mondes existants, dont l’ancienne arène `nocturne_arena`, sont conservés. Pour une carte personnalisée, enregistrer au moins autant d’emplacements distincts que de participants.

Sauvegarder les mondes et `plugins/Nocturne/`, dont `player_state.yml`. Ce fichier conserve les inventaires, modes, positions, vitesses, effets et données personnelles de jeu d’origine avant l’entrée en session. Il sert à la récupération après un arrêt ou à la prochaine connexion d’un joueur absent lors du nettoyage ; ne pas le supprimer pour réinitialiser une partie. Si le fichier est illisible ou si sa section `players` est mal formée, Nocturne laisse le fichier en place et interrompt son démarrage. Restaurer une copie valide de cette sauvegarde avant de redémarrer le serveur. Ne supprimer un monde qu’après arrêt du serveur et sauvegarde, indépendamment du plugin.

## Pack facultatif

Le plugin fonctionne avec les objets standards sans téléchargement client. Le ZIP original au format 97.1 est livré dans `build/distributions/Nocturne-resource-pack.zip`. Le guide du pack détaille l’offre locale depuis le JAR et l’hébergement HTTPS facultatif. [Guide du pack](resource-pack/README.md)

1. L'héberger sur une URL HTTPS téléchargeant directement le ZIP, sans page de connexion.
2. Calculer son SHA-1 (`sha1sum fichier.zip` sous Linux ou `Get-FileHash fichier.zip -Algorithm SHA1` sous PowerShell).
3. Renseigner l'URL, l'empreinte et les préférences de pack dans la configuration.
4. Tester l'acceptation et le refus sur un client compatible avec le format réellement livré.

Le fichier `build/distributions/Nocturne-resource-pack.zip.sha1` contient l’empreinte du pack construit. Utiliser cette valeur pour l’URL configurée et la recalculer après toute modification du ZIP. L’offre intégrée du lanceur d’essai est limitée à la boucle locale.

## Dépannage

| Symptôme | Vérification |
| --- | --- |
| `UnsupportedClassVersionError` | Le serveur et Gradle utilisent-ils réellement Java 25 ? |
| API Paper introuvable | Version publiée, dépôt configuré, proxy et domaines autorisés |
| Le plugin refuse de charger | Version Paper et `api-version` cohérentes ; première exception dans la console |
| Aucun Journal | Connexion au lobby et chargement correct du plugin ; consulter les erreurs |
| Lancement refusé | Nombre de joueurs, état prêt, somme des rôles et emplacements de l'arène |
| Monde déjà présent | Charger ses spawns existants ou utiliser la carte personnalisée, sans forcer l'écrasement |
| Plus de pouvoir disponible | Phase, rôle, cible autorisée et consommables ; une ancienne fenêtre ne conserve pas le droit d'agir |
| Un joueur quitte | Le délai de grâce court ; à son retour, l'UUID restaure sa place et son rôle |
