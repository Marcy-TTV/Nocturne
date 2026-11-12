# Pack facultatif de Nocturne

Les douze icônes de ce dossier sont originales et générées exclusivement par
`tools/build-resource-pack.py`, sans texture téléchargée ni ressource du plugin
de référence. Les sprites sont en PNG RGBA de 32 × 32 pixels ; `pack.png` présente
les douze motifs. Le jeu utilise les objets vanilla quand le pack est désactivé.

## Construction

Depuis la racine du dépôt :

```sh
python3 tools/build-resource-pack.py
```

Le script produit `build/distributions/Nocturne-resource-pack.zip` et son empreinte
dans `build/distributions/Nocturne-resource-pack.zip.sha1`. Les entrées du ZIP et
leurs dates sont fixes, afin que deux exécutions produisent les mêmes octets.
Le format déclaré est exactement `min_format: [97, 1]` et `max_format: [97, 1]`,
conformément à la cible demandée. Le chargement par un client Minecraft 26.3 n’a
pas été vérifié dans cet environnement.

## Hébergement et activation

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
`nocturne:power`. Chaque fichier `assets/nocturne/items/*.json` pointe vers un
modèle d’objet `minecraft:item/generated`. Aucune texture ni définition d’objet
vanilla n’est remplacée globalement. L’attribution du composant `item_model` doit
être réservée aux joueurs dont le client a confirmé le chargement du pack, afin
d’éviter une texture manquante après un refus.
