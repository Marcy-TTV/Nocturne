# RC2 — exploitation des preuves QA indépendantes

Date de revue : 6 décembre 2026.

## Périmètre et statut des preuves

Cette synthèse résulte de la lecture intégrale du rapport HTML et des 35 preuves textuelles du dossier local « Nocturne - Validation QA ». Elle n'exécute aucune nouvelle recette, aucun serveur et aucun test Java. Les résultats historiques concernent la RC1 et son banc QA ; ils ne deviennent pas des résultats RC2 par héritage. Le registre d'anomalies du rapport comporte quatre défauts et une observation graphique. Aucun autre défaut reproductible confirmé n'a été découvert dans les textes restants.

Le rapport source, les journaux bruts, les captures et les données du serveur restent hors Git. L'archive `Rapport QA.zip` a été inventoriée : ses noms et tailles correspondent au dossier décompressé. Son contenu n'a pas été relu comme une seconde campagne ni comparé entrée par entrée par empreinte. Les 42 captures JPG sont inventoriées mais n'ont pas été revues visuellement pendant cette sous-tâche textuelle. Le rapport final doit conserver cette distinction et exploiter les captures originales pour les comparatifs visuels.

Références historiques : RC1 `4337dd313ac2255a9b97bc774a65794dbfb9eaf0` ; correctif QA `d01cd4f939c4b99fa5548e7c9d568b954cbbf8a5`. Les résumés RC2 consultés sont [la revue UI](rc2-ui.md) et [la revue Windows](rc2-windows.md). Leurs résultats ci-dessous sont attribués à ces revues, pas à une nouvelle exécution par cette lecture.

## Inventaire intégral des sources textuelles lues

Source principale : `Rapport QA.html`.

| Groupe | Fichiers de `Preuves/` lus intégralement |
| --- | --- |
| Identité et état (5) | `banc-12-identite.txt`, `banc-18-identite.txt`, `correctif-artefact.txt`, `etat-final.txt`, `identite.txt` |
| Correctif QA (3) | `correctif-rouge.log`, `correctif-vert.log`, `correctif-verification-finale.log` |
| Tests Java (4) | `junit-cible.log`, `junit-roles.log`, `junit-roles-suites.csv`, `junit-suites.csv` |
| Lanceurs (8) | `lanceur-01.txt`, `lanceur-02.txt`, `lanceur-03.txt`, `lanceur-04.txt`, `lanceur-04-valide.txt`, `lanceur-05.txt`, `lanceur-05-rejeu.txt`, `lanceur-05-environnement-natif.txt` |
| Pack et performance (3) | `pack-client.txt`, `pack-structure.txt`, `performance-classique.csv` |
| Classique, reconnexion et droits (4) | `classique-6-24.log`, `reconnexion-travail.log`, `ux-droits-travail.log`, `ux-droits-final.log` |
| Thiercelieux 12 (4) | `thiercelieux-12.log`, `thiercelieux-12-verifie.log`, `thiercelieux-12-final.log`, `thiercelieux-12-final-erreurs.log` |
| Thiercelieux/Village 18 (4) | `thiercelieux-village-18.log`, `thiercelieux-village-18-verifie.log`, `thiercelieux-18-final.log`, `thiercelieux-18-final-erreurs.log` |

Total : 35 preuves textuelles et un rapport HTML. Aucun journal privé n'est reproduit ici.

## Registre des anomalies et suivi RC2

| ID | Reproduction et cause établies en QA RC1 | Action RC2 documentée | Preuve encore nécessaire sur RC2 |
| --- | --- | --- | --- |
| QA-B01 — P2 | Le HUD de pratique tronque l'élection : le préfixe, le long libellé et le compte à rebours dépassent la largeur de 172 px. Le test ajouté au correctif QA échoue avant correction. | Reprise des libellés courts de `d01cd4f`, avec contrôle des phases à `999 s`. Les tests de libellés et de disposition voisins sont verts dans la revue UI. Identité et transition de nuit entières observées en client officiel, GUI Auto 1080p/1440p. | Chaque phase, compte à rebours long et autres tailles GUI. La capture QA « débat corrigé » montre déjà le correctif de largeur historique ; ne pas la légender comme avant-troncature. |
| QA-B02 — P2 | Deux exécutions du lanceur 05 échouent après création du ZIP : Windows PowerShell hérite des modules PowerShell Core et ne trouve pas `Get-FileHash`. L'environnement natif réussit. | SHA calculé avec .NET, modules natifs explicites, archive temporaire vérifiée et nettoyage d'erreurs. 25 scénarios fixtures satisfaits, dont l'environnement hérité et les propriétés réseau. Cycle réel distinct : sauvegarde de 716 fichiers, reset de 99 fichiers et restauration complète de 717 fichiers vérifiés dans des copies isolées. | Serveur restauré non redémarré. Extraction en chemin court après échec `MAX_PATH` de l'outil .NET Framework dans un chemin profond ; tous les outils et chemins ne sont pas couverts. Les 25 fixtures ne sont pas requalifiées en essais réels. |
| QA-B03 — P3 | La bossbar lobby « Préparation » reste visible pendant la pratique ; l'état en actionbar et le chat se concurrencent. | HUD de pratique privé remplaçant celui du lobby pour son seul destinataire, avec nettoyage et restauration. Deux tests dédiés sont annoncés verts. Client officiel : chat ouvert sans doublon en 1080p/1440p et retour à la seule barre « Préparation » après arrêt confirmé. | Deux joueurs : pratiquant et voisin ; journal pendant pratique, fermeture et déconnexion/reconnexion. Les captures d’un seul humain ne couvrent pas les audiences voisines. |
| QA-B04 — P3 | La cloche de lancement reste brillante avec 0/1 prêt et les clics produisent des erreurs rouges répétées. Le garde moteur refuse correctement le lancement. | Validation commune pour l'aperçu et le lancement ; bouton gris sans action, raisons du blocage et actualisation. Revalidation conservée au clic de lancement. Refus entier en 1080p GUI Auto et 1440p GUI 3 ; clic sans départ contrôlé. | Client officiel : autres préconditions, correction d'une condition puis réactivation immédiate à plusieurs humains ; changement concurrent avant clic final. |
| QA-O01 — observation | Avertissement `minecraft:end_of_frame` avec et sans pack ; aucune cause Nocturne ni anomalie visuelle associée démontrée. | Aucun contournement attribué arbitrairement au plugin. | Conserver l'observation ouverte. Attribuer une correction à Nocturne seulement si une comparaison contrôlée établit sa responsabilité. |

Les résultats unitaires RC2 consignés dans `rc2-ui.md` représentent 59 tests ciblés dans six classes : 10 nouveaux et 49 voisins existants. Ils vérifient le comportement ciblé mais ne constituent ni une recette graphique officielle ni une mesure de performance. Les 25 scénarios Windows utilisent des fixtures. La sauvegarde complète de la véritable installation arrêtée et la restauration de fichiers sont acquises par un cycle distinct décrit dans [le relevé Windows](rc2-windows.md), sans relance du serveur restauré. Le guide de chemin court a été enrichi après l'archive contrôlée ; les 716 fichiers source étaient inchangés durant ce cycle.

## Observations du rapport hors registre de défauts

Observation mineure du parcours RC2, distincte de la QA historique : la raison
de départ « 1 sont présents » conserve un accord incorrect. Le refus attendu
est acquis ; la correction cosmétique est différée pour préserver l'identité
du candidat testé et reste inscrite parmi les limites du rapport local.

Ces observations restent à examiner dans la recette RC2, sans les transformer en bugs confirmés :

- Contraste faible près des haies la nuit et interfaces à icônes exigeant souvent un survol pour comprendre le parcours.
- Titres de repère occupant temporairement le centre ; couverture incomplète des échelles GUI et de la réduction des mouvements.
- Absence de recette graphique initiale aux résolutions 1920 × 1080 et 2560 × 1440.
- Mix audio réellement audible, volumes, superpositions et coupures non mesurés ; panorama continu et fluidité caméra non évalués.
- Visite non exhaustive des intérieurs, passages et limites de la carte.
- Expérience des éliminés et soirée humaine normale non validées.
- Longue durée, plusieurs parties normales successives, crash brutal de cette RC et réseau WAN non mesurés.

Les fonctions existantes de réduction des effets et les informations utiles sans son doivent être vérifiées dans le vrai client. L'observation humaine ne peut pas être remplacée par les seuls compteurs réseau.

## Ce que les preuves RC1 démontrent

### Parties et interfaces réseau

- **Classique, 6 puis 24 participants, même instance** : victoires Meute après trois nuits puis Village après onze nuits ; transitions, votes, égalité, décès, fins et retours au lobby présents. À 24, 183 votes acceptés et plusieurs familles de pouvoirs exercées. Le rollback d'une téléportation refusée avant lancement est également observé. Les compteurs attestent ces exercices ciblés, pas toutes les combinaisons possibles.
- **Thiercelieux, 12 participants et un observateur** : victoire Village après trois nuits, Renard exécuté par trois clics réseau, réinitialisation et arrêt Paper réussis.
- **Thiercelieux, 18 participants et un observateur** : première partie sans Village gagnée par le Village après trois nuits ; seconde avec Village, 14 bâtiments et victoire Village après quatre nuits. Six clics réseau couvrent Renard puis Corbeau. Les compteurs incluent notamment confession privée, incendie, restauration de bâtiment, enseignement et neutralisation. Les deux retours au lobby puis l'arrêt Paper réussissent.
- **Reconnexion** : une téléportation refusée laisse le joueur vivant et encore déconnecté ; la tentative suivante le reconnecte au même siège. L'arrêt administratif et le retour au lobby réussissent. Cela ne remplace pas une coupure brutale de processus RC2.
- **Droits et audiences** : quantités modifiées par ±5, curseurs, annulation, révocation et distinctions hôte/administrateur externe/joueur sans permission sont contrôlés. Le journal public d'un spectateur ne reçoit pas de résultat privé ; la Voyante reçoit son seul résultat privé ; le laboratoire n'expose pas les rôles, décisions ou journaux privés.

### Tests Java

Les CSV et les journaux complets concordent : 58 tests ciblés dans neuf suites plugin et 142 tests dans huit suites moteur, sans échec, erreur ou test ignoré dans les synthèses. Ils couvrent notamment acquisition, reconnexions, audiences, verdicts, petits cercles, transformations, victoires, distribution et Village. Les deux journaux terminent par `BUILD SUCCESSFUL`. Ils signalent également des dépréciations Gradle à traiter avant une migration Gradle 10 ; aucun échec produit n'en est déduit.

Le correctif QA possède un témoin rouge réel de `PracticePhaseLabelTest`, suivi d'une exécution verte, des six tests voisins de `TextLayoutTest` et d'une construction du JAR. Ne pas présenter les 200 tests des deux campagnes comme 200 scénarios humains distincts ou une couverture exhaustive des interactions.

### Pack et lanceurs

Le pack embarqué et le cache client correspondent au pack public. La structure examinée contient 82 entrées, le format 97.1 et 25 événements avec références Ogg valides. L'offre et le refus du pack sont exercés ; le client recharge ses ressources et démarre son moteur sonore. Cela ne démontre pas la qualité du mix perçu.

Les lanceurs RC1 01, 02 et 03 démarrent le serveur, ouvrent le lanceur officiel et arrêtent le serveur. Le lanceur 04 est vérifié avec annulation puis confirmation ; un témoin restauré est retrouvé dans la copie conservée et le ZIP préalable. Les échecs du lanceur 05 puis la réussite en environnement natif établissent QA-B02. Ces preuves portent sur le clone QA RC1, pas sur l'installation RC2 à livrer.

### Performances : portée exacte

| Campagne RC1 | Échantillons actifs | TPS | MSPT moyen | Tas Java | CPU normalisé sur un cœur |
| --- | ---: | --- | --- | --- | --- |
| Classique 6 | 3 | 19,39–19,70 | 0,89–3,13 ms | 321,7–467,2 Mio | 21,4–102,4 % |
| Classique 24 | 16 | 19,92–20,00 | 0,74–1,70 ms | 310,6–500,7 Mio | 12,7–48,8 % |

Le premier échantillon de démarrage (12,07 TPS, 57,63 ms) doit rester distinct du régime établi. Les parties sont accélérées, avec clients locaux ; aucun percentile de latence, essai WAN ou vieillissement prolongé n'est établi. Le relevé ponctuel de 235 FPS en fenêtre 854 × 480 sans pack ne valide pas le rendu pleine résolution. La lecture des textes n'identifie pas de série de performance équivalente à 12 et 18 clients ni de comparaison RC1/RC2 déjà acquise.

## Échecs de banc résolus à ne pas réouvrir comme bugs produit

Les premiers essais Thiercelieux 12 et 18 échouent à la connexion du témoin sur un port mal généré. Les essais suivants atteignent la fin de partie mais le banc exige à tort exactement le nombre de participants au lobby, sans compter l'observateur automatiquement réinscrit. Les derniers journaux consignent explicitement 13 ou 19 inscrits, l'observateur de retour, `RESET_OK`, `PASSED` et un code de sortie Paper nul.

La première recette droits attend une promotion d'opérateurs déjà connus ; la recette finale corrige cette attente et réussit. Les lignes « Server closed » des fichiers d'erreurs finaux correspondent à la fermeture normale des clients lors de l'arrêt du serveur ; elles ne suffisent pas à démontrer un crash. Les résultats intermédiaires sont conservés comme provenance du banc, pas effacés.

## Complément RC2 : nouvelles preuves Paper acquises

Les résultats suivants concernent bien le candidat RC2 SHA-256
`8c749b4320a4ec4332426812d09283de6bf909d67603ea39340bf9c50d0f5717`
et ne sont pas une réattribution des campagnes RC1 :

- Classique 6 puis 24 dans la même instance : recette `acceptance/result-20261206T053306248Z.log`,
  `V91_PROBE PASSED`, protocole et arrêt Paper 0 en 243 s ; trois puis onze
  nuits, victoires Meute puis Village, retours au lobby, 183 votes à 24.
  Pack HTTP vérifié, SHA-1 `f252b25daf9d35d2ca2234189a87299876f67d64`, refus client exercé.
- Thiercelieux12 : trois nuits, victoire Village, trois clics réseau et reset
  avec observateur ; Thiercelieux18 puis Village18 : trois puis quatre nuits,
  victoires Village, 14 bâtiments, six clics réseau et deux resets. Sorties
  Paper 0 dans `profile-recipes-rc2-summary.json` ; aucun signal erreur/exception
  retenu dans les deux journaux. L'essai n12 initial à archive de banc invalide
  est exclu, sans suppression de sa provenance.
- UX/droits : `ux/result-20261206T054409868Z.log`, `V10_UX_PASSED paper_exit=0` :
  ±5, curseurs, annulation/révocation, hôte/admin/joueur, Journal public,
  Voyante privée, laboratoire sans rôles/décisions/journaux privés.
- Menus : `ux/result-20261206T054444902Z.log` et son JSON de preuve, quatre
  parcours, 10/32/34/10 personnages, deux pages et filtre Village ; arrêt 0.

Ces bancs utilisent des clients réseau techniques sur boucle locale avec
authentification désactivée dans les seules installations de test isolées.
L'installation personnelle RC2 conserve l'authentification officielle. Les
durées accélérées et la présence possible d'autres bancs sur la machine ne
permettent ni conclusion d'endurance ni comparaison RC1 équivalente.

| Série RC2 active | Échantillons | TPS 1 min | MSPT moyens | Tas Mio | CPU / un cœur |
|---|---:|---|---|---|---|
| Thiercelieux12 | 12 | 18,45–20,00 | 0,57–4,57 ms | 321,4–499,7 | 9,4–115,6 % |
| Thiercelieux18 | 11 | 18,48–20,00 | 0,73–7,72 ms | 348,8–515,8 | 11,9–125,0 % |
| Village18 | 20 | 19,97–20,00 | 0,65–1,37 ms | 320,3–524,3 | 9,1–20,0 % |

Filtre actif exact : phase différente de `LOBBY` et `ROLE_REVEAL` ; il peut
inclure la fin de partie. Les TPS sont une moyenne glissante et les MSPT une
moyenne Paper échantillonnée, sans percentile. CPU = temps CPU du processus
rapporté au temps écoulé sur un cœur. La mémoire relevée n'établit pas l'absence
de fuite. Les captures officielles 1080p ont permis l'observation du pack
accepté, lobby, administration, Journal, préférences et ateliers vote/Voyante
avec confirmation/bilan. La pratique montre une barre unique et des libellés
entiers pendant l’identité et la transition de nuit, chat ouvert en 1080p et
1440p GUI Auto ; après arrêt confirmé, seule « Préparation » est restaurée.
Le tooltip « Départ indisponible » est entier en 1440p GUI 3 et le clic n’a
déclenché aucun départ. GUI 1 et 2 ont seulement été ouvertes. Ces observations
ne couvrent ni toutes les phases/échelles ni plusieurs humains officiels.
Les préférences sons coupés et mouvement réduit ont été activées et leur
parcours client exercé ; leur efficacité exhaustive et l'écoute audio complète
restent non établies.

Les captures RC2 sélectionnées ont été inspectées visuellement. Le rapport
illustré local fournit leurs légendes, dimensions et SHA-256 dans
`captures.json`, dont `2026-12-06_01.05.38.png` pour le contrôle GUI 3.
Les comparatifs RC1 utilisent deux images QA revues séparément : administration
et débat déjà corrigé en largeur ; les 40 autres JPG inventoriés ne sont pas
déclarés nouvellement revus.

## Vérifications RC2 encore importantes

Cette liste est un reste à couvrir établi à l'issue de la revue documentaire ; le responsable de livraison doit l'actualiser avec les nouvelles preuves, sans répéter une recette RC2 déjà obtenue :

1. Compléter les observations acquises de QA-B01/B03/B04 : toutes les phases et durées longues, autres échelles GUI, voisin d'un pratiquant, journal pendant pratique, reconnexions, départ redevenu valide à plusieurs humains et changements concurrents de préconditions. Le chat ouvert 1080p/1440p, le retour lobby et le refus GUI 3 ne sont pas à refaire sans motif.
2. Compléter les contrôles Windows acquis par la relance d'une copie restaurée, sur un port local distinct et avec authentification officielle. Réutiliser les preuves de sauvegarde complète, SHA, reset/restauration isolés et fixtures ; ne pas recommencer ce cycle sans changement. Respecter le dossier vide au chemin court et conserver la limite `MAX_PATH` de l'outil de recette.
3. Ne pas rejouer sans motif les recettes Paper RC2 réussies ci-dessus. Compléter seulement les manques précis : restauration inventaire/mode/expérience/attributs, coupure brutale, intégrité des bâtiments non déjà prouvée, interfaces et actions dans le client officiel.
4. Les séries courtes RC2 sont acquises ; pour une conclusion comparative, mesurer dans des conditions appariées à la RC1 et sur durée prolongée, transitions/cinématiques comprises. Ne pas attribuer à RC2 les chiffres historiques ni déduire l'endurance des recettes accélérées.
5. Examiner réellement journal, administration, composition, catalogue, présélections, règles, durées, ateliers, pouvoirs, vote, nuit, éliminés et résultats : indications, erreurs, navigation, lisibilité sans couleur seule et informations sans son.
6. Faire une écoute réelle du pack et des transitions ; vérifier la carte approuvée sans la redistribuer. Prévoir plusieurs humains et comptes officiels quand visibilité, observation ou confidentialité nécessitent des points de vue indépendants.

## Verrous et sécurité

Le bilan hérité est **44 interactions acquises, sept partielles et une bloquée**. Les points partiels restent INT-018/019 (charge du Garde non intégrée), INT-021 (Gitane et pile Spiritisme inexécutables), INT-039 (Garde et catalogue d'événements incomplets), INT-045 (Petite Fille, plusieurs vues humaines et appel de la Mère) et INT-050/051 (matrice transversale incomplète). INT-040 demeure bloquée par les 20 questions manquantes des cinq cartes Spiritisme. Petite Fille, Gitane, Spiritisme, Garde Champêtre et Événements doivent rester verrouillés tant que leurs preuves requises manquent ; voir [le registre RC2](../security/rc2-locks.md).

L'audit Cloudflare reste incomplet, avec protections d'entrée et isolation d'exécution exigées indisponibles dans l'environnement Windows évalué ; aucune absence de vulnérabilité n'est prouvée. La lecture de ces preuves ne relance pas cet audit et ne produit aucune certification ; voir [le rapport de sécurité RC2](../security/rc2-audit.md).

Les sauvegardes complètes contiennent la carte et des données locales : elles restent exclues des artefacts publics. Le rapport de livraison doit distinguer les résultats vérifiés, les observations partielles et les fonctions non testées, sans nouvelle note de qualité inventée.
