# Nocturne RC2 — statut des preuves de validation

Relevé du **6 décembre 2026**, fondé sur les documents et sorties existants.
Ce document ne lance aucune nouvelle recette. Il distingue les résultats RC2,
les références historiques RC1 et les contrôles encore nécessaires. Les captures
ou journaux locaux ne sont pas publiés avec ce relevé.

## Lecture des statuts

- **Vérifié** : un résultat explicite existe pour le périmètre indiqué ; il ne
  vaut pas preuve d'un périmètre plus large.
- **Partiel** : une partie du comportement ou une preuve indirecte est acquise,
  mais la condition d'acceptation complète ne l'est pas.
- **Non testé / non établi** : aucune preuve RC2 suffisante n'est disponible
  dans les sources de ce relevé. L'absence de défaut constaté n'est pas un succès.

## Résultats RC2 disponibles

| Domaine | Statut | Preuve et portée | Limite à conserver |
|---|---|---|---|
| Construction Java/pack | Vérifié | `build/rc2-evidence/gradle-build-engine.log` : `build` et `engineTest`, `BUILD SUCCESSFUL` en 23 s ; tâche `jar` exécutée. | Ne prouve pas le démarrage de Paper ou le chargement du pack par le client. Le gel et les hashes des fichiers de livraison sont distincts. |
| Suite générale `test` | Vérifié | 84 XML existants : **830 tests, 0 échec, 0 erreur, 0 ignoré**. | Ce total comprend déjà des tests moteur. |
| Suite indépendante de Paper `engineTest` | Vérifié | 46 XML existants : **612 tests, 0 échec, 0 erreur, 0 ignoré**. | Recouvre la suite `test` ; ne pas additionner les deux comme 1 442 scénarios indépendants. |
| QA-B01, largeur des phases | Vérifié au niveau code/test ; rendu ciblé acquis | Défaut RC1 rouge/vert indépendant ; libellés courts RC2 et test avec « · 999 s ». Client officiel : identité et transition de nuit entières en 1080p/1440p, GUI Auto. | Toutes les phases, comptes à rebours longs et tailles GUI ne sont pas couverts visuellement. |
| QA-B03, concurrence HUD/chat | Vérifié au niveau code/test ; rendu ciblé acquis | `PracticeHudTest` : remplacement privé, voisin inchangé, aucune écriture actionbar, restitution unique et perte du joueur. Client officiel : barre unique, chat ouvert en 1080p/1440p ; seule « Préparation » revient après arrêt confirmé. | Un seul humain officiel ; voisin, journal pendant pratique et reconnexion restent à vérifier visuellement. |
| QA-B04, départ disponible à tort | Vérifié au niveau code/test ; refus interactif acquis | Préconditions partagées, absence d'effet de bord, bouton inactif et raisons ; refus entier en 1080p GUI Auto et 1440p GUI 3, clic sans départ. | Départ redevenu valide à plusieurs humains et changement concurrent avant clic final restent à prouver dans le client officiel. |
| Ciblage interfaces | Vérifié | 59 tests sur six classes, zéro échec/erreur/ignoré ; dix nouveaux et 49 voisins préexistants. | Passage ciblé recouvrant les tests de la suite générale, sans validation visuelle implicite. |
| QA-B02, défaut PowerShell | Vérifié sur fixture | Contrôleur RC1 intact : échec `Get-FileHash` après ZIP, reproduit avec environnement de modules hérité. | Reproduction sans serveur ; copie personnelle RC1 non modifiée. |
| Lanceurs et sauvegarde corrigés | Vérifié sur fixtures | 25 scénarios satisfont leur attendu : un rouge RC1 attendu, neuf contrôles RC2 initiaux, quinze propriétés. SHA-256 et contenu ZIP relus indépendamment. | Aucun processus Java/client lancé par ces fixtures ; intégration réelle documentée séparément. |
| Entrées réseau des lanceurs | Vérifié sur fixtures | Refus doublons, alias de clés échappés, continuations, BOM et valeurs réseau ambiguës ; boucle locale et `online-mode=true` obligatoires. | Sous-ensemble strict de Java Properties ; aucune certification contre un attaquant local. |
| Sauvegarde et restauration des données réelles RC2 | Vérifié sur copies arrêtées | 716 fichiers de l'installation sauvegardés et comparés, 330 734 536 octets en 11,392 s. Reset de 99 fichiers identiques à la baseline, puis restauration complète de 717 fichiers depuis la sauvegarde pré-reset dans un autre dossier vide. Source inchangée durant le cycle. | Aucun Java démarré pendant ce cycle ; serveur restauré non relancé. Extraction réussie en chemin court après un échec `MAX_PATH` conservé. Guide enrichi après l'archive ; archives et manifestes détaillés restent privés. |
| Banc Node | Vérifié pour le banc | `node-tests.log` : 10 tests réussis, 0 échec/ignoré, environ 3,74 s ; modes, protocole, fenêtres et connexions factices. | Pas dix parties, pas clients officiels, pas preuve de performance produit. |
| Classique RC2 6 puis 24 | Vérifié sur banc Paper | `acceptance/result-20261206T053306248Z.log` : `V91_PROBE PASSED`, protocole et arrêt Paper 0 en 243 s ; trois puis onze nuits, retours lobby, 183 votes à 24, pack HTTP vérifié et refus exercé. | Clients techniques locaux, durées accélérées ; pas une soirée humaine, un crash ni une preuve d'endurance. |
| Thiercelieux RC2 12 et 18 ; Village 18 | Vérifié sur banc Paper | `profile-recipes-rc2-summary.json` : trois, trois et quatre nuits, victoires Village ; 14 bâtiments en Village ; resets avec observateur et sorties Paper 0. | Candidat SHA-256 `8c749b4320a4ec4332426812d09283de6bf909d67603ea39340bf9c50d0f5717` ; aucune validation humaine exhaustive. Premier banc n12 invalide exclu. |
| UX et droits RC2 | Vérifié sur banc réseau | `ux/result-20261206T054409868Z.log` : `V10_UX_PASSED paper_exit=0`, contrôles quantités, curseurs, révocation, permissions, Journal public/Voyante et confidentialité laboratoire. | Ne prouve pas les perceptions du client officiel ou toute absence de fuite de rôles. |
| Menus et catalogues RC2 | Vérifié sur banc réseau | `ux/result-20261206T054444902Z.log` : quatre profils/parcours, pagination sur deux pages et filtre Village ; décomptes 10/32/34/10, arrêt 0. | Preuve distincte du rendu, des survols et de chaque pouvoir. |
| `minecraft:end_of_frame` | Cause non établie | QA historique : observation avec et sans pack. | Aucune attribution à Nocturne ni correction justifiée. Conserver le contexte graphique pour une reproduction ciblée. |

Les résultats XML ont été recomptés en lecture seule à partir des attributs
`tests`, `failures`, `errors` et `skipped` de chaque suite. Les 59 tests ciblés
et les dix nouveaux tests d'interface sont des vues du travail automatisé, pas
des totaux à additionner aux 830 tests généraux.

## Référence RC1 réutilisée

Le [relevé des preuves QA](rc2-qa-evidence.md) s'appuie sur la lecture du rapport
HTML et de 35 preuves textuelles de la QA indépendante. Le ZIP correspondant a
été inventorié sans double lecture ni comparaison par hash ; 42 JPG ont été
inventoriés. Cet inventaire ne signifie pas que toutes les images ont reçu une
nouvelle revue visuelle RC2.

| Référence historique | Résultat documenté RC1 | Ce que cela n'établit pas |
|---|---|---|
| Classique 6 puis 24 clients, même instance | Trois nuits puis victoire Meute ; onze nuits puis victoire Village ; retour lobby et arrêt Paper code 0. | Non-régression du JAR RC2 final, confort de 24 humains ou stabilité longue durée. |
| Thiercelieux 12 clients et observateur | Trois nuits, victoire Village ; Renard exercé par trois clics réseau ; réinitialisation et arrêt réussis. | Validation humaine exhaustive des pouvoirs, sons et interfaces. |
| Thiercelieux 18 clients et observateur, puis Village | Trois nuits puis Village avec 14 bâtiments, quatre nuits ; Renard/Corbeau, deux réinitialisations, arrêt normal. | Campagne RC2 ni couverture complète du module Village et de ses combinaisons. |
| Performances à 6 clients | Trois échantillons actifs : 19,39–19,70 TPS ; MSPT moyens 0,89–3,13 ms ; tas 321,7–467,2 Mio. | Une série de référence prolongée ou une comparaison RC2. |
| Performances à 24 clients | Seize échantillons actifs : 19,92–20,00 TPS ; MSPT moyens 0,74–1,70 ms ; tas 310,6–500,7 Mio. | Absence de fuite ou performances RC2 à 6/12/18/24 clients. |

Les mesures de démarrage sont séparées des parties actives. Les 235 FPS relevés
ponctuellement en 854 × 480 sans pack ne valent pas contrôle des résolutions
1920 × 1080 ou 2560 × 1440. Les erreurs intermédiaires de port de témoin et de
comptage de l'observateur ont été attribuées au banc et corrigées dans la QA ;
les messages « Server closed » des arrêts normaux ne constituent pas des crashs.

## Périmètres encore partiels ou non établis en RC2

| Domaine | Statut dans ce relevé | Preuve encore attendue |
|---|---|---|
| Client officiel RC2 | Partiel | Pack accepté, lobby, administration/départ indisponible, Journal, préférences, ateliers vote et Voyante avec confirmation/bilan en 1080p ; pratique et chat ouvert en 1080p/1440p GUI Auto, retour lobby après arrêt confirmé. Un seul humain officiel ; partie humaine complète, écrans éliminés et profils complets non prouvés. |
| Accessibilité visuelle et préférences | Partiel | Libellés de pratique et séparation du chat observés en 1080p/1440p GUI Auto. Tooltip de départ entier en 1440p GUI 3 ; GUI 1/2 seulement ouvertes. Bascules sons coupés/mouvement réduit activées et parcours client exercé. Contraste complet, icônes, autres phases/écrans/échelles et efficacité exhaustive des préférences restent à couvrir. |
| Audio et immersion | Non testé pour cette RC | Écoute des transitions, volumes et superpositions du pack livré ; aucune nouvelle qualité sonore déduite des tests Java. |
| Formulation du départ | Défaut cosmétique connu | La raison « 1 sont présents » conserve un accord grammatical incorrect. Le refus attendu est acquis ; correction de texte différée pour préserver le candidat testé. |
| Parties Paper RC2 | Vérifiées dans le périmètre technique décrit plus haut | Classique 6/24, Thiercelieux 12/18 et Village 18 réussis. Couverture humaine, toutes restaurations, coupure brutale et combinaisons exhaustives restent non établies. |
| Performances RC2 | Échantillons courts acquis ; comparaison partielle | Thiercelieux12 : 12 échantillons actifs, 18,45–20 TPS, 0,57–4,57 ms ; Thiercelieux18 : 11, 18,48–20 TPS, 0,73–7,72 ms ; Village18 : 20, 19,97–20 TPS, 0,65–1,37 ms. Moyenne glissante TPS et MSPT moyens échantillonnés, pas percentiles. Machine possiblement partagée avec les autres bancs ; pas comparaison RC1 équivalente ni endurance. |
| Lanceurs avec installation réelle | Contrôles ciblés acquis ; relance après restauration non établie | Démarrage/arrêt Paper et parcours officiel documentés séparément ; sauvegarde complète de la copie arrêtée, ZIP/SHA, réinitialisation et restauration comparées dans des copies isolées. Le serveur restauré n'a pas été relancé ; tous les outils d'extraction et chemins longs ne sont pas couverts. Voir [le relevé Windows](rc2-windows.md). |
| Artefacts | Préparés, identité contrôlée | JAR interne 1.0.0-rc.2 issu du commit de production `3f0cb4b`, pack intégré identique au pack séparé, SHA-256 et inventaire du lot public dans [le relevé des artefacts](rc2-artifacts.md). Le statut du push et du tag local est consigné dans le rapport de livraison. |
| Validation indépendante finale | Non effectuée par cette tranche | Recette extérieure de la RC2 et décision de publication ; aucune note globale nouvelle attribuée. |

Ces mentions reflètent les preuves disponibles lors de la rédaction. Une
validation ultérieure doit ajouter sa commande ou procédure, son contexte,
son résultat et le commit/artefact exact ; un nom de fichier tel que
`client-current.png` ne suffit pas à lui seul à valider une recette.

Captures client RC2 retenues après inspection visuelle : `00.40.03` (refus
administration, 1080p), `00.52.39` (bilan Voyante), `00.56.19` (identité,
1080p), `00.56.37` (chat ouvert, 1080p), `00.57.07` (chat ouvert, 1440p),
`01.00.29` (retour lobby) et `01.05.38` (tooltip administration, 1440p GUI 3).
Les noms complets suivent `2026-12-06_<heure>.png` ; leurs copies locales,
dimensions et empreintes figurent dans le manifeste du rapport illustré.
Le clic sans départ associé au dernier écran et l’arrêt confirmé ont été
contrôlés pendant le parcours ; une image isolée ne prouve pas ces actions.

## Verrous conservés

Le registre reste à **44 acquis / 7 partiels / 1 bloqué**, sur 52 obligations,
avec la portée précise de chaque preuve historique. Les sept partiels sont
INT-018, INT-019, INT-021, INT-039, INT-045, INT-050 et INT-051. INT-040 est
bloqué par les vingt questions exactes des cinq cartes Spiritisme manquantes.

| Fonction | Décision maintenue | Condition non satisfaite |
|---|---|---|
| Petite Fille | Verrouillée | Recette humaine dans le client officiel : observation, visibilité, risque et audiences ; une scène ou simulation ne suffit pas. |
| Gitane / Spiritisme | Verrouillés | Textes exacts manquants, pile et destinataires non validés en intégration. |
| Garde Champêtre | Modèle isolé, non raccordé aux parties | Treize tests du modèle ne prouvent pas l'intégration ni les transferts Servante. |
| Événements | Verrouillés | Jeu exact et combinaisons incomplets ; aucun déverrouillage par extrapolation. |

Les matrices transversales R01–R36 de reconnexion et de pause/restauration
restent incomplètes. Une restauration vers un lobby propre après incident ne
signifie pas une reprise de nuit. Voir [les preuves et dépendances exactes](../security/rc2-locks.md).

## Sécurité et distribution : résultat limité

L'[audit Cloudflare](../security/rc2-audit.md) reste **incomplet**. Les deux
validateurs officiels inchangés échouent avant parsing faute de protections OS
no-follow/nonblocking sous Windows. Aucun environnement d'exécution cible
satisfaisant toutes les garanties d'isolation exigées n'a été démontré. Les
25 unités sont différées, zéro est couverte ; chasse, critiques et validation
indépendante n'ont pas été exécutées. Aucun finding confirmé n'est établi : ce
registre vide n'atteste aucune absence de vulnérabilité. Le delta RC2 final et
les artefacts demandent encore leur revue dans les conditions du skill.

Une revue limitée des sources envisagées pour la livraison a confirmé les
points suivants, sans nouvel audit ni examen exhaustif des archives :

- `build.gradle.kts` utilise Paper en `compileOnly` et la tâche JAR standard ;
  ce constat source ne vaut pas inventaire des licences des binaires livrés.
- Le pack est décrit comme composé de cartes, icônes et audio originaux générés
  localement. Aucun fichier général `LICENSE`/`NOTICE` n'a été trouvé dans cette
  recherche ; aucune licence libre globale n'est revendiquée.
- Le banc Node est marqué `private: true`, ses deux dépendances directes sont
  épinglées sur des révisions et un verrou pnpm est présent. Les licences,
  dépendances transitives et vulnérabilités de ce graphe n'ont pas été auditées
  par cette revue documentaire ; ce banc n'est pas requis pour jouer entre humains.
- Les nouveaux sources des lanceurs ne présentent ni chemin utilisateur absolu
  ni affectation de token/mot de passe dans le contrôle ciblé effectué. Les
  adresses non locales repérées appartiennent aux fixtures de refus. Ce contrôle
  par motifs ne prouve pas l'absence de secrets dans tout le dépôt ou son historique.
- Aucun nom de fichier suivi correspondant aux mondes, données serveur et caches
  privés ciblés n'a été relevé. Les ignorances Git sont un garde-fou et ne
  remplacent pas l'inspection du lot final.

La carte Lemon-Fox, ses adaptations, `partie-initiale.zip`, les sauvegardes,
les configurations de comptes, caches Microsoft, journaux et preuves brutes
contenant des chemins personnels restent hors publication. L'index local des
42 captures contient de tels chemins : publier uniquement des sélections
nettoyées, légendées et attribuées. Les livrets/scans/illustrations officiels de
Thiercelieux sont également exclus. Les conditions déjà consignées de la carte
sont dans [Carte et droits](../v9/epic-medieval-village.md#carte-et-droits).

Le JAR, le pack original, les sources et les outils Windows sont distingués des
binaires tiers Java/Paper et des données de l'installation privée du Bureau.
Le [relevé des artefacts](rc2-artifacts.md) décrit le lot public préparé, ses
notices, exclusions et contrôles ciblés ; il ne vaut pas autorisation générale
de redistribution de composants tiers. L'installation RC2 indépendante a reçu
une connexion officielle. Le détail de son cycle Windows est consigné dans
[le relevé Windows](rc2-windows.md) ; le statut Git final figure dans le rapport
local de livraison. Le tag ne doit pas être publié avant la validation
indépendante et la RC1 publique reste préservée.

## Références de reprise

- [Notes de version préparatoires](rc2-release-notes.md).
- [Matrice QA indépendante et preuves historiques](rc2-qa-evidence.md).
- [Tests et procédure de recette HUD/départ](rc2-ui.md).
- [Fixtures et limites des lanceurs Windows](rc2-windows.md).
- [Audit Cloudflare incomplet](../security/rc2-audit.md) et
  [verrous/interactions](../security/rc2-locks.md).
- Preuves locales ignorées par Git : `build/rc2-evidence/`,
  `build/test-results/test/`, `build/test-results/engineTest/` et
  `build/rc2-windows/`, ainsi que les recettes dans `build/paper-rc2/`.
  Nettoyer les données locales avant toute exportation.
