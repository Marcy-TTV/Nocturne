# Pack facultatif de Nocturne

Les cartes de rôle en PNG RGBA de 48 × 48, les icônes et la bande-son proviennent du code source de Nocturne. Les effets et morceaux sont synthétisés localement et encodés en Ogg Vorbis. Le jeu utilise les objets et les sons de Minecraft quand le pack est désactivé.

## Construction

Depuis la racine du dépôt :

```sh
./gradlew resourcePackZip
```

Les pistes produites sont livrées sous `assets/nocturne/sounds/score/`. Pour recomposer les fichiers après une modification de la partition, exécutez `python3 tools/build-nocturne-audio.py --encoder ffmpeg` avant la construction du ZIP. FFmpeg sert uniquement à l’encodage.

Ajoutez `--clip council_call` pour recomposer uniquement les cloches du conseil.

Le menu d’administration **Ambiance et effets** règle le volume de la bande-son. Le **Journal** donne à chaque joueur un niveau de volume personnel.

Le build produit `build/distributions/Nocturne-resource-pack.zip` et son empreinte
dans `build/distributions/Nocturne-resource-pack.zip.sha1`. Les entrées du ZIP et
leurs dates sont fixes, afin que deux exécutions produisent les mêmes octets.
Le format déclaré est exactement `min_format: [97, 1]` et `max_format: [97, 1]`,
ce qui correspond au format déclaré par Minecraft 26.3. Les 25 pistes ont été
décodées avec la bibliothèque du client cible. Le chargement, le mix et le rendu
visuel en jeu figurent dans la [recette client](../docs/testing/validation-history.md#vérifications-manuelles-restantes).

## Hébergement et activation

Sur l’instance isolée de `Lancer-serveur-test.bat`, le plugin propose le pack intégré au JAR sur `127.0.0.1`. Le réglage `resource-pack.local-test: false` désactive cette offre locale.

La configuration par défaut demande automatiquement le ZIP hébergé sur GitHub Releases. L’URL est un téléchargement HTTPS direct sans authentification ni page intermédiaire ; le SHA-1 correspond au ZIP de 1 039 346 octets vérifié depuis un client HTTP public. Le pack reste facultatif (`required: false`) : les joueurs peuvent le refuser et conserver l’interface vanilla. Après publication d’une version corrective, mettez à jour l’URL de version si le pack change et recalculez son SHA-1.

Hébergez le **ZIP** sur une URL HTTPS publique qui retourne directement le fichier,
sans page de connexion, mot de passe, page HTML ou lien temporaire. Un chemin local
dans `plugins/Nocturne/` n’est pas une URL utilisable par les clients.

Renseignez `plugins/Nocturne/config.yml`, puis redémarrez proprement le serveur :

```yaml
resource-pack:
  enabled: true
  url: 'https://votre-domaine.example/Nocturne-resource-pack.zip'
  sha1: 'EMPREINTE_DU_FICHIER_ZIP_EN_40_CARACTERES'
  required: false
```

L’empreinte SHA-1 porte sur le ZIP complet ; mettez-la à jour après chaque
reconstruction. Gardez `required: false` pour permettre le refus du pack.
Le plugin conserve une présentation vanilla quand le pack n’a pas été accepté.

## Modèles disponibles

Les modèles sont nommés `nocturne:villager`, `nocturne:werewolf`, `nocturne:seer`,
`nocturne:witch`, `nocturne:guard`, `nocturne:hunter`, `nocturne:cupid`,
`nocturne:raven`, `nocturne:white_wolf`, `nocturne:jester`, `nocturne:vote` et
`nocturne:power`. Les menus utilisent aussi `nocturne:val_map`, `nocturne:fort_map` et
`nocturne:tribunal_seal`. Chaque fichier `assets/nocturne/items/*.json` pointe vers un
modèle d’objet `minecraft:item/generated`. Aucune texture ni définition d’objet
vanilla n’est remplacée globalement. L’attribution du composant `item_model` doit
être réservée aux joueurs dont le client a confirmé le chargement du pack, afin
d’éviter une texture manquante après un refus.
