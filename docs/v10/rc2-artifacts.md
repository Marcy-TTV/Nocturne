# Artefacts publics Nocturne 1.0.0-rc.2

Lot préparé le 6 décembre 2026 pour validation indépendante. Aucune publication, certification de sécurité ou validation humaine complète n'est déduite de cet assemblage.

## Octets et provenance

Commit de production : `3f0cb4bf0b91d310197f0fe5a53b15098d3c45cf`. Le JAR Gradle `Nocturne-1.0.0-dev.jar` est copié et renommé sans modification ; sa version interne est `1.0.0-rc.2`. Le commit documentaire de livraison ne change pas la provenance de ces octets. Cible : Minecraft Java 26.3, Paper 26.3 build 242, Java 25.

| Artefact | Octets | SHA-256 |
|---|---:|---|
| `Nocturne-1.0.0-rc.2.jar` | 1764042 | `8c749b4320a4ec4332426812d09283de6bf909d67603ea39340bf9c50d0f5717` |
| `Nocturne-resource-pack.zip` | 1039346 | `0f9ea08b6b622e5a0b9201df3e01b655b769af4492c20241fb59b6cfd83e504f` |
| `Nocturne-1.0.0-rc.2-public.zip` | 2801707 | `8ece76bef6939001ddba52e70b2495bae37039a60556a0bc4f060921c0701ab2` |

SHA-1 du pack pour Minecraft : `f252b25daf9d35d2ca2234189a87299876f67d64`. Le pack intégré au JAR est identique octet pour octet au pack séparé.

## Contenu exact et contrôles

Copie finale sur le Bureau : `Nocturne - Rapport RC2/Nocturne-1.0.0-rc.2-public.zip` et son sidecar `.sha256`.

Archive locale : `build/rc2-release/Nocturne-1.0.0-rc.2-public.zip`, avec sidecar `.sha256`. Racine unique : `Nocturne-1.0.0-rc.2/`. Fichiers choisis par liste explicite :

- `ARCHIVE-ENTRIES.json`
- `LICENCES-ET-PROVENANCE.md`
- `MANIFEST.json`
- `NOTES-DE-VERSION.md`
- `Nocturne-1.0.0-rc.2.jar`
- `Nocturne-resource-pack.zip`
- `Nocturne-resource-pack.zip.sha1`
- `README.md`
- `SHA256SUMS.txt`
- `VALIDATION.md`

`MANIFEST.json` identifie les payloads et les empreintes des deux sources documentaires. `SHA256SUMS.txt` couvre les neuf autres fichiers, manifeste compris. `ARCHIVE-ENTRIES.json` inventorie 252 entrées JAR et 82 entrées pack avec taille décompressée et SHA-256. Les deux notes sont des instantanés : seuls leurs liens Markdown ont été adaptés, les autres liens visant la branche RC2 après son push.

L'archive finale a été rouverte : noms vérifiés, CRC et tailles décompressées contrôlés, dix fichiers comparés octet pour octet au staging, manifeste et toutes les empreintes relus. Aucun doublon, chemin absolu ou segment de traversée dans les archives. Les noms et contenus JAR/pack ont été parcourus par motifs de chemins personnels, identifiants ciblés, clés privées et credentials ; aucun détecté. Les textes publics ont été contrôlés à nouveau avant assemblage. Le seul UUID des classes est la constante technique du resource pack. Ce scan ne prouve pas l'absence de tout secret inconnu ou encodé.

## Droits, exclusions et limites

La notice `LICENCES-ET-PROVENANCE.md` détaille l'inventaire. Les 214 classes observées sont sous `fr/marcy/` ; aucune dépendance runtime ombrée n'est observée. Les générateurs graphiques/audio ont été intégralement relus : pixels et synthèse locaux, sans image ni son externe téléchargé. Aucune licence libre générale de Nocturne n'est inventée ; les conditions de réutilisation restent à préciser par le titulaire.

Le lot public exclut intégralement Epic Medieval Village et ses adaptations, les archives de carte, mondes, structures exportées, sauvegardes, configurations personnelles, données de comptes, captures et journaux bruts. Il exclut aussi Paper, Java, Node, FFmpeg, exécutables tiers, outils/caches et historique Git. Les sept YAML du JAR sont des modèles génériques, avec états de joueurs/statistiques vides. Aucun livret, scan ou illustration officielle de Thiercelieux n'est joint.

Les notices du runtime Java local ont été vérifiées en lecture seule (271 fichiers de notices présents, textes principaux GPLv2/Classpath/Assembly observés). Le conteneur Paper externe a été inventorié sans examen juridique exhaustif de ses bibliothèques imbriquées. Node est absent du runtime de jeu. Ces contrôles limités ne valent pas une autorisation générale de redistribution des composants tiers. Ils concernent l'installation privée séparée ; aucun de ces binaires n'entre dans le ZIP public.

L'installation autonome privée du Bureau et ses lanceurs sont un livrable distinct, autorisé pour l'usage local du propriétaire ; elle ne doit pas être publiée avec ce ZIP. Lire [le statut de validation](rc2-validation-status.md), [les notes RC2](rc2-release-notes.md) et [les preuves QA](rc2-qa-evidence.md) pour les résultats, observations partielles et blocages. L'audit Cloudflare reste incomplet dans l'environnement documenté ; aucune certification n'est revendiquée.
