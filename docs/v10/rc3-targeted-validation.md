# Nocturne 1.0.0-rc.3 — corrections et validation ciblées

État au 6 décembre 2026 (Toronto). Branche locale `codex/nocturne-rc3`, issue de la RC2 `cff192fb069afb4b08fe2e76ea90a9192d8d178a`. Les quatre anomalies initiales sont acquises et n'ont pas été redéveloppées. Aucune fusion, publication stable, fonctionnalité nouvelle, modification de l'intelligence des bots ou de Nocturne Studio.

Source de départ : `Nocturne - Validation QA RC2/Rapport QA RC2.html`, sur le Bureau, modifié le 6 décembre 2026 à 10:28 (Toronto), SHA-256 `8BED4118A812BB59606306DC5F2FEEDD566F8A055C10DE461C7E29B964C41677`. Le rapport indépendant et ses captures sont conservés à leur emplacement initial.

## Changements et provenance

| Commit | Périmètre |
|---|---|
| `d7b2476` | Intégration vérifiée du correctif grammatical `32292076079b30eb76269a9aa236bf8aa2e467ac`, attribution conservée ; singulier des avertissements de participants et test associé. |
| `073effd` | Capture d'origine conservée pendant les resets ; fin du cycle restauration/sauvegarde/suppression/recapture ; écriture forcée avant publication. |
| `fdcf3a7` | Positions d'accueil sûres et espacées ; sous-titres courts ; migration des seules anciennes traductions livrées exactes. |
| `4c5b8e4` | Version interne `1.0.0-rc.3` et build gelé. |
| `9776d41` | Lecture partagée de `server.properties` pendant l'exécution de Paper, validations et verrous conservés. |

Le JAR provient de `4c5b8e4`. Le correctif ultérieur concerne seulement le contrôleur PowerShell ; les commits documentaires ne modifient pas le JAR. Le panneau privé a été remplacé dans la seule carte livrée, après sauvegarde et vérification au redémarrage : `Nocturne RC3`, ancien panneau absent. L'intitulé historique **Classique V9.1** est conservé. Aucun monde privé n'est ajouté à Git.

## Analyse de la persistance et du retour au lobby

La QA indépendante RC2 du Bureau relevait un tick à **1 106,47 ms** (contre-essai 444,42 ms), avec 42/49 piles dans capture/restore et 32 dans la persistance. Ce pic est une observation de QA, pas la référence comparable ci-dessous.

- `resetLobby` restaurait l'état d'origine via `SnapshotStore.restore`, attendait `player.saveData()`, supprimait durablement la capture, puis `join` appelait de nouveau `SnapshotStore.capture`. Chaque joueur entraînait donc des barrières de stockage inutiles au changement de partie, avec visibilité/flush répétés.
- Le reset reste désormais dans la même visite gérée : la capture originale demeure en mémoire et sur disque ; `restoreForLobby` valide la destination et la téléportation avant mutation, rétablit les attributs et prépare l'inventaire de lobby sans exposer l'inventaire original. Les mises à jour de visibilité/flush sont regroupées ; le panorama ne retéléporte pas avant le placement final.
- `SnapshotStore.capture` et `savePlayerStateNow` restent bloquants à la première entrée, avant toute mutation de l'inventaire. Une erreur empêche l'entrée et ne transforme pas une sauvegarde absente en succès.
- La vraie sortie conserve l'ordre **restauration → `player.saveData()` → retrait de la capture → persistance synchrone**. Si la restauration ou le retrait durable échoue, la copie de récupération est conservée/rétablie. Les états illisibles restent refusés.
- `ConfigService.atomicWrite` écrit tous les octets UTF-8 par `FileChannel`, exécute **`force(true)`**, puis publie par déplacement atomique lorsque disponible ; le repli préexistant reste un déplacement avec remplacement. Le writer séquentiel et l'attente de `savePlayerStateNow` sont conservés.

Le correctif retire des écritures redondantes, sans convertir une barrière d'inventaire en sauvegarde différée. La recette démontre la récupération après arrêt brutal du processus ; elle ne démontre ni un fsync du répertoire, ni une atomicité du repli sur tout système de fichiers, ni une résistance absolue à une coupure électrique/matérielle.

## Mesures avant/après

Même fixture froide, Paper 26.3 build 242, JVM/heap, graines, pack et trois fichiers de sonde identiques ; six parties naturelles par version, profils Thiercelieux 24 et Village 24 alternés, 24 clients réseau plus un observateur, 27 clics GUI réseau. Chaque recette se termine par `PASSED`, code serveur 0. Seul le tick qui exécute le reset est comparé.

| Partie | RC2 (ms) | RC3 (ms) |
|---|---:|---:|
| 1 | 743,263 | 31,796 |
| 2 | 685,829 | 26,094 |
| 3 | 743,084 | 34,402 |
| 4 | 703,441 | 22,944 |
| 5 | 696,228 | 20,422 |
| 6 | 715,070 | 22,604 |
| **Moyenne** | **714,486** | **26,377** |
| Médiane | 709,256 | 24,519 |
| Maximum | 743,263 | 34,402 |

Réduction moyenne observée : **96,308 %** ; maximum : 95,371 %. Durée depuis `Done` : RC2 10:46:11–10:55:19 (9 min 08), RC3 10:59:03–11:08:08 (9 min 05).

**Réserve de comparabilité :** conditions applicatives identiques, mais hôte Windows partagé, non isolé ; une compilation Gradle a eu lieu pendant la référence RC2. Le facteur mesuré ne constitue donc pas une attribution causale parfaitement isolée ni une garantie pour tous les ticks ou tous les hôtes. Aucun build pendant la mesure RC3. Preuve : `build/rc3/benchmark.json` et consoles associées ; hashes des sondes et des deux JAR inclus. Aucune campagne générale RC2 n'a été rejouée.

## Endurance distincte à 24 clients

**Réussie : 24 parties naturelles successives**, deux profils alternés (Thiercelieux 24 / Village 24), 24 clients réseau plus un observateur, **24 fins et 24 resets validés**, 108 clics GUI réseau. Du serveur prêt à son dernier message : **11:27:42–12:03:50, soit 36 min 08 s**, le 6 décembre 2026 (Toronto). Les phases sont accélérées pour la recette ; il s'agit de clients protocolaires, pas de 24 interfaces graphiques officielles.

Tick de reset : moyenne **21,601 ms**, maximum **34,150 ms** ; 25 présences contrôlées à chaque reset, présence de la capture et effacement des états privés vérifiés par la sonde. Verdict final : `V10_OFFICIAL_PROTOCOL_PASSED paper_exit=0 parties=24 profiles=2 clients=24 observer=1 clicks=108`. Arrêt propre, code 0. Cette endurance distincte ne remplace ni la comparaison six parties ni le crash ciblé. Preuves : `build/rc3/endurance-console.log`, `endurance-error.log`, `endurance-summary.json` et sonde conservée dans `build/rc3/endurance/`. Les horodatages proviennent du journal Paper brut, fourni sous `Preuves/endurance-paper.log` dans la livraison.

## Arrêt brutal et récupération

Recette finale réussie sur le JAR gelé : 24 clients réseau et observateur, trois resets, sortie/réentrée, arrêt réel `SIGKILL` pendant `NIGHT_ACTIONS`, redémarrage réel et reconnexion des 24 joueurs.

Les trois resets conservent les octets de capture durables et masquent les inventaires d'origine. La sortie/réentrée confirme l'inventaire exact et l'ordre durable. Après crash : stockage, armure, emplacements supplémentaires, métadonnées, modes, statistiques et emplacement exacts ; constantes vitales exactes au join ; inventaires encore exacts après stabilisation, captures durables effacées, nuit non reprise. Marqueur final : `RC3_CRASH_PROTOCOL_PASSED clients=24 observer=1 resets=3 hard_crash=1 restart=1`, code serveur final 0.

Les essais de fixture préalables sont conservés : un premier avait un roster incomplet et n'a pas atteint le crash ; le suivant a atteint crash/redémarrage mais comparait les constantes vitales trop tard, après la régénération vanilla en peaceful. La fixture finale mesure ces valeurs au `PlayerJoinEvent MONITOR` après restauration, puis vérifie à nouveau les inventaires à stabilisation. Aucun changement produit n'a été fait pour contourner ces échecs. Un import ambigu de la sonde a aussi été corrigé avant son premier lancement.

Preuves locales : `build/rc3/crash-final-console.log`, `crash-final-error.log`, `CrashProbe.java`, `crash-runner.cjs` ; essais préalables `crash*` conservés. Les déconnexions stderr au SIGKILL et « Server closed » à l'arrêt final sont attendues ; le verdict est celui des assertions et des codes finaux.

## Panorama, obstruction et carte locale

La carte importée configure **quatre vues** : Moulin, Conseil, Marché, Gradins. Captures du client officiel Java 26.3 à fenêtre 870 × 519 : les quatre sous-titres sont entiers ; le repère du Plan du village affiche également « Explorez le village. » en entier sur le serveur livré authentifié.

Le panorama est contrôlé dans un harnais isolé avec 24 clients réseau et le client officiel, via le renderer `VillagePanorama` de production et un prédicat d'autorisation constant. **Cette preuve porte sur le rendu, pas sur les droits d'accès au panorama pendant une partie.** Les quatre variantes supplémentaires de l'arène générée ne sont pas revendiquées comme visuellement contrôlées. Les jalons de sonde après la fin des quatre vues ne sont pas des vues additionnelles.

Au reset à 25 présences : sol solide, deux blocs de tête libres et distance horizontale minimale de deux blocs validés ; la capture du lobby stabilisé ne montre pas de joueur superposé à la caméra. Le placement est borné et conserve les lobbies personnalisés. Aucune garantie universelle de visibilité sous tous les angles/résolutions. Les traductions personnalisées restent intactes ; seules les anciennes valeurs RC2 exactes sont migrées en mémoire.

Preuves : `client-landmark.png`, `visual-00.png`, `visual-02.png`, `visual-03.png`, `visual-05.png`, `visual-23.png` et `visual-console.log` dans `build/rc3/`. Harnais arrêté proprement, code 0. Le panneau est vérifié après redémarrage par `sign-verify-console.log` ; sauvegarde privée pré-modification conservée localement.

## Build et serveur autonome privé

`gradlew.bat build engineTest --offline` : **838 tests / 87 suites plugin**, **613 / 46 moteur**, zéro échec/erreur/ignoré. Les suites se recouvrent : ne pas additionner ces comptes comme des tests distincts. Tests ciblés durabilité, récupération, chargement, avertissements, UI et placement inclus. Log `build/rc3/final-build.log`.

| Artefact | Octets | SHA-256 |
|---|---:|---|
| `Nocturne-1.0.0-rc.3.jar` | 1769257 | `ABE0357E27DDF31CFBA5546417C800E1B7C5819131E2C18180DF13541C2FF84B` |
| `Nocturne-resource-pack.zip` | 1039346 | `0F9EA08B6B622E5A0B9201DF3E01B655B769AF4492C20241FB59B6CFD83E504F` |
| Contrôleur PowerShell | 18707 | `BAD14302255535CE97A836662EA72A3F6AB64608C004DFE95945409FD23FE1CA` |

Pack inchangé, identique au téléchargement HTTP de la copie livrée et au pack embarqué dans le JAR. Le serveur autonome privé est installé sur le Bureau, dossier `Nocturne - Serveur de test RC3` : runtime embarqué, Paper, carte locale autorisée, authentification officielle et whitelist, écoute loopback `127.0.0.1:25623`. Aucun service payant ni IA générative requis en jeu. Les autres installations restent hors périmètre.

Contrôleur : lecture partagée `ReadWrite` du fichier de propriétés pendant Paper ; UTF-8 strict, unicité des clés, protections loopback/authentification, verrous et vérification d'identité PID+ticks conservés. Recette réelle réussie : démarrage idempotent, arrêt, deux sauvegardes ZIP/empreinte vérifiées, redémarrage et reset confirmé `REINITIALISER` avec sauvegarde automatique, ancien monde conservé et témoin absent du monde restauré. Serveur livré arrêté proprement ; sondes absentes.

Baseline privée RC3 : 99 fichiers, SHA-256 `AB254C56AE055C77FD485E40EE6045B99658ECDFBB8B3C56FF2C67B51B6EC9BB`. Sauvegardes de recette : `B38F1C18694186D209547D584DEDCAF6465F995015B058898E230222A87C8CD2` (709 entrées) et `B3F759D2D73F56A5FFFFA3C2683BC55CC4C6109084FA85B37D3BE13258D21585` (711 entrées). Preuve `build/rc3/autonomy-console.log`. Monde, baseline, comptes et sauvegardes restent privés et absents de Git.

## Cloudflare et limites conservées

Run existant `run-2` conservé, statut **incomplete**, 25 unités différées. Windows ne fournit pas les protections `O_NOFOLLOW`/`O_NONBLOCK` exigées pour ce run ; aucun environnement isolé conforme n'a été établi. Aucune nouvelle reconnaissance ni relance inutile. Les essais fonctionnels RC3 ne terminent pas cet audit et ne constituent pas une certification de sécurité. Aucun verrou existant n'est levé, notamment D06, Spiritisme et Événements.

Le dossier de livraison du Bureau réunit JAR, pack, rapport et preuves ciblées. Le serveur autonome et les captures/cartes privées sont un livrable local distinct, sans publication. La RC3 demeure un candidat, pas la version stable.
