# Les Lisières de Cendre — Nocturne V9

[Illustration de référence approuvée](reference.jpg) · [Plan de dessus](artifacts/drawings/plan-top.png)

Le conseil circulaire de 51 blocs de diamètre occupe la terrasse centrale. L’auberge à colombages s’ouvre à l’ouest, la forge à l’est et la chapelle avec sa cloche au nord. L’accès principal grimpe depuis le sud, à côté de la galerie des spectateurs. Les crêtes et les lisières comptent 550 épicéas.

![Capture F2 de la place et du village au crépuscule](captures/survol-crepuscule.png)

[Survol de nuit](captures/survol-nuit.png) · [Galerie rehaussée](captures/galerie.png) · [Escalier d’arrivée](captures/escalier.png)

[Salle de l’auberge](captures/auberge.png) · [Intérieur de la forge](captures/forge.png) · [Nef de la chapelle](captures/chapelle.png)

Les trois vues intérieures ont été prises avant le dernier ajustement de la galerie. Cet ajustement porte sur la terrasse spectateurs et son accès. Toutes les images affichées ici sont des captures F2 brutes.

## Ouvrir le monde

- Sur ce PC, dans Minecraft Java 26.3, choisir **Solo → Nocturne V9 - Les Lisieres de Cendre - Finale**.
- Sur un autre PC, décompresser le [ZIP du monde](release/Nocturne-V9-Lisieres-Finale.zip) dans le dossier **saves** de Minecraft Java. Le fichier **level.dat** doit être directement dans le dossier **Nocturne-V9-Lisieres-Finale**. Sur une version postérieure à 1.21.11, accepter la sauvegarde de Minecraft avant conversion.
- Le monde de visite s’ouvre sur l’escalier sud en Créatif paisible, au crépuscule. Le joueur peut avancer à pied vers le conseil ou se déplacer librement en Créatif.

Les coordonnées indiquent les pieds du joueur. Les valeurs sont données dans l’ordre X, Y, Z.

| Lieu | X, Y, Z |
|---|---|
| Arrivée par l’escalier | 0, 69, 44 |
| Conseil et puits | 0, 77, 8 |
| Salle de l’auberge | −34, 77, 0 |
| Chambres de l’auberge | −35, 82, −6 |
| Nef de la chapelle | 0, 81, −37 |
| Forge et foyer | 33, 77, 0 |
| Galerie des spectateurs | −13, 77, 32 |

Vues à retrouver en mode Spectateur avec **/tp @s**, suivi de l’une de ces séries X Y Z lacet inclinaison.

- Vue générale depuis le sud — **3.5 96 40.5 176 24**.
- Rue d’arrivée — **0.5 69 44.5 180 0**.
- Vue du conseil depuis la galerie — **-9.5 77 29.6 160 0**.
- Nef dans l’axe du clocher — **0.5 81 -36.5 180 0**.

Les captures F2 illustrent le rendu du client officiel, avec ses textures et son éclairage. La brume volumétrique et le façonnage très fin de l’image de référence ne sont pas reproduits par le rendu vanilla.

## Importer le décor ou tester l’arène

- [WorldEdit .schem](release/Lisieres-de-Cendre-V9-1.21.11.schem) · [Litematica .litematic](release/Lisieres-de-Cendre-V9-1.21.11.litematic) · [Matériaux CSV](artifacts/materials.csv).
- Dimensions à réserver de **206 × 71 × 204** blocs, avec une marge supplémentaire pour circuler. Le coin bas de l’export est **−101, 57, −100** dans le monde de référence. Pour préserver les coordonnées et le relief, utiliser directement le monde ZIP. Pour un collage dans une autre carte, réserver un monde de test et prévisualiser la boîte du collage avant toute écriture. La carte inclut de grands volumes de terrain et des dégagements, à vérifier en particulier si le support est déjà accidenté.
- Pour un **serveur Nocturne séparé**, installer le JAR Nocturne existant, utiliser le monde décompressé comme dossier de monde principal **world** et déposer le [préréglage de 24 sièges](release/arenas.yml) dans **plugins/Nocturne/arenas.yml**. Le fichier **server.properties** doit avoir **level-name=world**. Laisser Paper convertir sa propre copie au premier démarrage. Ce préréglage utilise le mode d’arène personnalisée de Nocturne. Les points de caméra et la galerie décrits ci-dessus restent des lieux dans la carte.

## Vérifications

- [Rapport automatique](artifacts/verification.json) et [relecture Litematica](artifacts/litematic-report.json). Les deux schémas relus correspondent aux 834 386 blocs du projet. Les six destinations sont atteignables depuis l’escalier. Les 28 804 surfaces évaluées ont un éclairage de bloc supérieur à zéro. Le contrôle strict se termine sans erreur ni avertissement.
- Inspection en solo dans Minecraft Java 26.3 et captures F2 natives. La vue depuis les gradins confirme que le talus ne masque plus le conseil. Les poteaux encadrent la vue et limitent le champ depuis certains angles.
- Import serveur sur Paper 26.3 build 242 avec le JAR Nocturne existant. Le serveur démarre et s’arrête normalement. Les commandes de diagnostic confirment les 24 blocs d’assise et le plancher de la galerie.
- Une partie complète avec des clients connectés et un collage WorldEdit ou Litematica en jeu restent à vérifier.
