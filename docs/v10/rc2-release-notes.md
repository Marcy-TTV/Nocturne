# Nocturne 1.0.0-rc.2 — notes de version préparatoires

État documentaire du **6 décembre 2026**, branche `codex/nocturne-rc2`.
Ces notes décrivent les corrections et les preuves disponibles à cette date.
Elles ne constituent ni une publication GitHub, ni une validation indépendante
finale, ni une annonce de version stable. La RC1 publiée reste la référence
historique ; aucune fusion dans `main` n'est impliquée.

## Objet de cette RC

Cette révision stabilise les interfaces et les outils Windows existants après la
QA indépendante de la RC1. Elle conserve les GUI Minecraft, les règles du mode
Classique et les verrous des fonctions non suffisamment validées. Aucun Studio,
site, configurateur web, panel ou comportement social de bot n'est ajouté.

## Corrections

| Référence | RC1 : défaut établi | RC2 : changement ciblé et preuve actuelle |
|---|---|---|
| QA-B01 | Certains libellés de phase de simulation dépassaient le budget de largeur du statut. | Libellés courts, dont « Capitaine » et « Débat ». Test de toutes les phases avec le suffixe « · 999 s ». Le correctif reprend le principe du correctif QA `d01cd4f`. Le client officiel montre des libellés entiers pendant l’identité et la transition de nuit en 1080p/1440p, GUI Auto ; toutes les phases et tailles ne sont pas couvertes. |
| QA-B02 | Une sauvegarde pouvait produire un ZIP sans empreinte lorsque Windows PowerShell héritait des modules incompatibles d'un autre hôte. | Hôte et modules Windows natifs dans les BAT ; SHA-256 calculé avec .NET. Écriture temporaire, relecture des fichiers archivés et de l'empreinte, puis publication de la paire. Reproduction rouge RC1, non-régression sur fixtures RC2, sauvegarde complète de la copie réelle arrêtée et restauration contrôlée dans des copies isolées. |
| QA-B03 | Le bossbar de préparation et les mises à jour de pratique dans l'actionbar se concurrençaient, près du chat. | Un bossbar privé de pratique remplace temporairement celui du lobby pour le seul pratiquant. Les mises à jour périodiques de pratique dans l'actionbar sont supprimées. Fermeture idempotente et restitution conditionnelle du lobby testées. Chat ouvert observé sans doublon en 1080p/1440p ; retour à la seule barre « Préparation » après arrêt confirmé. |
| QA-B04 | Le bouton de lancement restait brillant malgré des conditions de départ non satisfaites ; le moteur refusait ensuite le clic. | Bouton gris, sans action ni brillance, avec raisons et nombre de joueurs prêts. Les préconditions partagent les validations du départ réel ; une actualisation est proposée et le lancement revalide toujours l'état. Refus lisible observé en 1080p GUI Auto et en 1440p GUI 3, avec clic sans départ. Le départ valide à plusieurs humains reste à confirmer. |

Les contrôles de départ couvrent notamment profil, composition, réserves,
minimum configuré, connexion, préparation, arène et sièges. Leur consultation
n'attribue aucun rôle et ne change ni phase ni événement.

Les lanceurs conservent leurs cinq noms et fonctions. Ils utilisent le port de
leur propre installation et refusent une configuration qui n'impose pas
explicitement l'adresse locale `127.0.0.1` et l'authentification officielle. Le
lecteur de propriétés refuse les clés dupliquées ou ambiguës, y compris un
second `server-ip` qui pourrait ouvrir l'écoute réseau. Les sauvegardes excluent
les anciennes archives et l'état de contrôle ; les liens et jonctions rencontrés
sont refusés. Les codes de sortie sont conservés après la pause des BAT.

L'avertissement graphique `minecraft:end_of_frame` n'est pas corrigé
arbitrairement : la QA l'observe avec et sans le pack et n'établit pas de cause
relevant de Nocturne. Il reste une observation à reproduire et à attribuer.

## Vérifications disponibles

| Vérification | Résultat documenté | Portée |
|---|---|---|
| Construction Java et pack, `build engineTest` | `BUILD SUCCESSFUL` ; construction du JAR exécutée. | Construction du projet RC2 avec Java 25 ; avertissements de dépréciation Gradle toujours présents. |
| Tâche `test` | 830 tests, 0 échec, 0 erreur, 0 ignoré ; 84 rapports de classe. | Tests automatisés plugin et moteur présents dans cette tâche. |
| Tâche `engineTest` | 612 tests, 0 échec, 0 erreur, 0 ignoré ; 46 rapports de classe. | Sous-ensemble moteur exécuté sans Paper. **Ces tests recouvrent ceux de `test` : ne pas annoncer 1 442 scénarios distincts.** |
| Ciblage interfaces/départ | 59 tests réussis, dont dix nouveaux et 49 tests voisins préexistants. | Passage ciblé décrit dans `rc2-ui.md` ; ce ne sont pas 59 tests supplémentaires à additionner à la suite générale. |
| Banc Node des clients techniques | 10 tests réussis, 0 échec ou ignoré. | Protocole, fenêtres, identité, modes et connexions factices du banc ; aucune partie humaine ni mesure de performance déduite. |
| Lanceurs Windows sur fixtures | 25 scénarios satisfont leur attendu, sans scénario ignoré. | Comprend un échec RC1 attendu, neuf contrôles RC2 initiaux et quinze cas de propriétés. Aucun Java, Paper ou client réel lancé par ces fixtures. |
| Sauvegarde Windows de l'installation réelle arrêtée | 716 fichiers relus, archive de 330 734 536 octets créée en 11,392 s ; SHA-256 confirmé indépendamment. | Cycle distinct des fixtures. Réinitialisation de 99 fichiers conforme à la baseline et restauration complète de 717 fichiers depuis la sauvegarde pré-reset, dans deux copies isolées. Serveur restauré non redémarré. |

## Recettes Paper RC2 confirmées

Les recettes suivantes ont été rejouées avec le candidat RC2 SHA-256
`8c749b4320a4ec4332426812d09283de6bf909d67603ea39340bf9c50d0f5717`
et le pack SHA-256
`0f9ea08b6b622e5a0b9201df3e01b655b769af4492c20241fb59b6cfd83e504f`.

| Recette RC2 | Résultat explicite | Portée et limite |
|---|---|---|
| Classique 6 puis 24 clients dans la même instance | `V91_PROBE PASSED`, `V91_PROTOCOL_PASSED paper_exit=0 elapsed_s=243.0` ; trois nuits puis victoire Meute, onze nuits puis victoire Village, 183 votes acceptés à 24, retours au lobby. | Recette technique accélérée sur boucle locale. Pack servi et empreinte HTTP vérifiée ; refus client exercé. Pas de soirée humaine ni d'endurance déduite. |
| Thiercelieux 12 et observateur | Trois nuits, victoire Village, trois clics réseau, `RESET_OK`, arrêt Paper 0. | Banc réseau isolé ; treize inscrits au reset incluent l'observateur. |
| Thiercelieux 18 puis Village 18 et observateur | Trois nuits puis quatre nuits, victoires Village ; 14 bâtiments, six clics réseau, deux retours au lobby, arrêt Paper 0. | Dix-neuf inscrits au reset incluent l'observateur ; aucune couverture exhaustive des combinaisons. |
| Droits et parcours UX | `V10_UX_PASSED paper_exit=0` : ±5, curseurs, annulation, révocation, hôte/admin externe/joueur, Journal public, accès Voyante et résultat privé, confidentialité du laboratoire. | Contrôles techniques des fenêtres et audiences ; pas validation humaine du rendu, du contraste ou de l'audio. |
| Catalogues et menus | `V10_MENUS_PROTOCOL_PASSED paper_exit=0 profiles=4 pagination=2 village_filter=true` ; Classique 10, Thiercelieux 32, Thiercelieux/Village 34, puis retour Classique 10. | Vérifie filtrage et pagination composition/almanach ; pas chaque survol ni chaque interaction de personnage. |

Les mesures RC2 actives Thiercelieux 12/18 et Village 18 sont consignées dans
`build/paper-rc2/profile-recipes-rc2-summary.json` : TPS 1 minute respectivement
18,45–20,00 / 18,48–20,00 / 19,97–20,00 ; MSPT moyens échantillonnés
0,57–4,57 / 0,73–7,72 / 0,65–1,37 ms. Les autres bancs pouvaient être actifs
sur la machine ; aucune comparaison RC1 équivalente, percentile ou absence de
fuite n'est démontré. Le premier essai n12 invalide provenait d'une archive du
banc à séparateurs Windows ; il est exclu et conservé comme provenance.

Le client officiel RC2 a permis l'observation du pack accepté, du lobby, de
l'administration avec départ indisponible, du Journal et des préférences,
ainsi que des ateliers de vote et Voyante avec confirmation et bilan, en
1920 × 1080. La pratique montre une barre unique et des libellés entiers à
l’identité puis pendant la transition de nuit ; le chat a été ouvert en
1920 × 1080 et 2560 × 1440, GUI Auto. Après arrêt confirmé de la pratique,
seule la barre « Préparation » est restaurée. En 2560 × 1440 GUI manuelle 3,
le tooltip « Départ indisponible » est entier et le clic n’entraîne aucun
départ ; les GUI 1 et 2 ont seulement été ouvertes, sans recette exhaustive.
Les bascules « sons coupés » et « mouvement réduit » ont été activées dans les
préférences et leur parcours client a été exercé. L'efficacité exhaustive de
ces réglages à travers les phases et l'écoute audio complète ne sont pas
établies.
Ces preuves portent sur un seul humain officiel, pas sur toutes les phases,
les interfaces éliminés ou une soirée à plusieurs humains. L'écoute audio,
l'endurance et la relance d'un serveur restauré restent à distinguer de ces
réussites techniques. Le démarrage/arrêt de Paper sur l'installation RC2 et
le cycle de sauvegarde réel sont des contrôles séparés. Les résultats
historiques RC1 ne sont pas requalifiés
en résultats RC2.

## Compatibilité et limites conservées

Une formulation mineure reste connue dans une raison de départ : « 1 sont
présents ». Le refus attendu est acquis ; cette correction de texte est
différée pour préserver l'identité du candidat testé. Aucune absence de tout
défaut connu n'est revendiquée.

La cible de construction est **Minecraft Java 26.3, Paper 26.3 build 242 et
Java 25**. Le projet porte la version `1.0.0-rc.2` ; le nom historique de sortie
Gradle reste `Nocturne-1.0.0-dev.jar`. La version interne du JAR livré et sa
correspondance au commit de production `3f0cb4b` sont consignées dans le
[manifeste des artefacts](rc2-artifacts.md), avec les empreintes du lot préparé.
Le pack est construit séparément et embarqué dans le JAR ; sa présence à la
construction ne prouve pas son chargement visuel ou son mix audio en jeu.

Le registre des interactions conserve **44 obligations acquises au périmètre
documenté, sept partielles et une bloquée**, sur 52. Petite Fille, Gitane,
Spiritisme, Garde Champêtre et Événements restent indisponibles dans les parties
tant que leurs conditions de validation ne sont pas remplies. Les sept
interactions partielles et le blocage INT-040 sont détaillés dans le
[relevé des verrous](../security/rc2-locks.md). Aucune règle manquante n'est
inventée pour les activer.

L'audit selon le skill Cloudflare est **incomplet** : les deux validateurs
officiels refusent l'ouverture protégée des entrées sous l'environnement Windows
disponible, et aucun sandbox d'exécution cible conforme n'a été démontré. Les
25 unités du registre restent différées, aucune n'est couverte. Aucun finding
confirmé n'a été établi ; cela ne prouve pas l'absence de vulnérabilités. Voir
le [statut exact et le plan de reprise](../security/rc2-audit.md).

Une empreinte de sauvegarde détecte une altération accidentelle ; ce n'est pas
une signature. Une interruption brutale entre les deux renommages de la paire
ZIP/empreinte peut laisser un ZIP sans empreinte, à considérer comme incomplet.
Le refus des liens ne garantit pas l'absence de toute course d'un attaquant
local. La sauvegarde complète et la restauration acquises reposent sur le
cycle réel distinct, pas sur les petits jeux de fixtures. Le serveur restauré
n'a pas été redémarré. L'extracteur .NET Framework a rencontré `MAX_PATH` dans
un chemin de recette trop profond ; la même archive a ensuite été extraite et
vérifiée dans un nouveau dossier court. Le guide décrit cette limite ; aucun
fonctionnement avec tout outil ou toute longueur de chemin n'est revendiqué.

## Distribution

La carte **Epic Medieval Village**, de **Lemon-Fox, cocofox3, Splekh, Mikki4000
et Monraelis12**, ses adaptations et les archives initiales qui la contiennent
restent réservées à l'installation locale autorisée. Elles sont exclues des
artefacts publics, comme les sauvegardes, caches d'authentification, journaux
bruts et configurations personnelles. Les livrets, scans et illustrations
officiels de Thiercelieux ne font pas partie du lot public prévu.

Le pack est documenté comme issu des créations locales de Nocturne : icônes,
cartes et musique synthétisée. Aucun fichier général `LICENSE` ou `NOTICE` n'a
été trouvé dans la revue limitée des sources envisagées ; ces notes n'attribuent
donc pas au projet une licence libre générale. Les conditions des dépendances
et des binaires tiers restent à conserver ou à vérifier pour chaque lot
effectivement redistribué. Cette revue de sources n'est pas un contrôle complet
des archives finales.

Les artefacts redistribuables sont préparés à partir des octets du commit de
production `3f0cb4b` ; leur inventaire et leurs empreintes sont consignés dans
[le relevé des artefacts](rc2-artifacts.md). L'installation locale privée et le
lot public sont distincts. Le statut Git de livraison est consigné séparément
dans le rapport local ; le tag `v1.0.0-rc.2` ne doit pas être publié avant la
validation indépendante. Ces notes n'annoncent aucune version stable.

## Sources

- [Exploitation des preuves QA indépendantes](rc2-qa-evidence.md).
- [HUD et départ : diagnostic, code et tests](rc2-ui.md).
- [Sauvegardes et lanceurs Windows](rc2-windows.md).
- [Statut consolidé des validations RC2](rc2-validation-status.md).
- Preuves locales non publiques : `build/rc2-evidence/gradle-build-engine.log`,
  `build/rc2-evidence/node-tests.log`, `build/test-results/test/`,
  `build/test-results/engineTest/` et `build/rc2-windows/`.
- Recettes RC2 locales : `build/paper-rc2/acceptance/result-20261206T053306248Z.log`,
  `build/paper-rc2/ux/result-20261206T054409868Z.log`,
  `build/paper-rc2/ux/result-20261206T054444902Z.log`,
  `build/paper-rc2/ux/menus-evidence-20261206054445415.json` et
  `build/paper-rc2/profile-recipes-rc2-summary.json`. Ces preuves brutes
  contiennent des données locales et restent hors distribution publique.
- [Origine du pack](../../resource-pack/README.md),
  [carte et droits consignés](../v9/epic-medieval-village.md#carte-et-droits),
  [sources des règles](sources.md).
