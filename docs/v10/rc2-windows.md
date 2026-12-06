# RC2 — sauvegardes et lanceurs Windows

## Défaut reproduit

**QA-B02** est confirmé sur une copie isolée du contrôleur RC1, sans démarrer Paper. Windows PowerShell 5.1 hérite du répertoire de modules de PowerShell Core du banc. La découverte charge alors un module Utility qui ne fournit pas `Get-FileHash` à cet hôte. L'archive ZIP est déjà fermée quand cet appel échoue : sortie 1 et ZIP sans fichier `.sha256`.

La reproduction RC2 du 6 décembre 2026 retrouve ce défaut avec le contrôleur RC1 intact. Elle complète les deux reproductions et l'essai avec environnement natif consignés par la QA indépendante dans `lanceur-05.txt`, `lanceur-05-rejeu.txt` et `lanceur-05-environnement-natif.txt`. Le serveur personnel et son installation RC1 restent inchangés.

## Correction

Sources redistribuables : `tools/rc2/windows/`. Le contenu de ce répertoire est destiné à la racine de l'installation autonome ; il ne contient ni Java, ni Paper, ni données personnelles, ni carte.

- Les cinq noms et fonctions des BAT sont conservés. Ils appellent explicitement Windows PowerShell natif avec ses modules natifs, plutôt que d'hériter des modules d'un autre hôte. Leur code de sortie est conservé après la pause.
- L'empreinte utilise directement `System.Security.Cryptography.SHA256` de .NET ; le contrôleur fonctionne également appelé directement dans l'environnement qui reproduit le défaut RC1.
- L'archive est écrite sous un nom `.partial`. Chaque fichier est lu sans autoriser les écritures concurrentes ; son empreinte et sa longueur sont comparées au contenu relu dans le ZIP. Le fichier `.sha256` est écrit et relu avant publication de la paire ZIP/empreinte. Un échec contrôlé retire les sorties partielles de cette opération et ne modifie pas les sources.
- Les anciennes sauvegardes et `.controle` sont exclus. Les liens et jonctions rencontrés sont refusés avant leur parcours ; le dossier de sauvegarde lui-même ne peut pas être une jonction.
- Les messages de connexion et le contrôle du port utilisent `server-port` de l'installation. Le contrôleur exige une valeur littérale unique `server-ip=127.0.0.1` et `online-mode=true`, afin que la copie RC2 puisse utiliser un autre port local sans ouvrir le réseau ni désactiver l'authentification officielle.

La revue indépendante du lanceur RC2 a trouvé un contournement supplémentaire : compter seulement les lignes exactement égales à `server-ip=127.0.0.1` acceptait ensuite une deuxième clé `server-ip=0.0.0.0`, dont Java retient la dernière valeur. Cette acceptation dangereuse a été reproduite sur une fixture, sans démarrer Paper (`build/rc2-windows/properties-validation-red.json`).

Le lecteur corrigé applique un sous-ensemble non ambigu de Java Properties : UTF-8 strict sans BOM, commentaires `#` et `!`, espaces Java (espace, tabulation, saut de page), séparateurs `=`, `:` ou espace. Il refuse tous les doublons de clés, les clés échappées et les continuations de lignes, plutôt que d'interpréter approximativement des alias Unicode ou échappés. Les valeurs réseau protégées doivent être littérales ; les valeurs échappées d'autres propriétés restent possibles sur une seule ligne. Ce choix volontaire de refus fermé peut demander de remettre un fichier personnalisé au format habituel généré par Paper. La validation précède toute création d'état ou action du contrôleur.

Il n'existe pas de transaction atomique Windows publiant deux fichiers distincts. Une interruption brutale précisément entre les deux renommages peut donc laisser un ZIP sans empreinte ; ce fichier doit être considéré comme incomplet. Une erreur PowerShell gérée nettoie ce cas. L'empreinte détecte une modification accidentelle ; ce n'est pas une signature d'authenticité et elle ne protège pas d'un attaquant local capable de modifier aussi le fichier d'empreinte. Le refus des liens ne constitue pas une garantie contre toutes les courses d'un attaquant local. Ces essais fonctionnels ne sont pas une validation du sandbox de l'audit Cloudflare.

## Non-régression

Lanceur de tests sans dépendance supplémentaire :

```powershell
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File tools/rc2/Test-WindowsLaunchers.ps1 `
  -InheritedModulePath "<repertoire Modules de PowerShell Core herite par le banc>" `
  -Rc1Controller "<copie de reference RC1>/outils/Controle-Nocturne.ps1"
```

Les fixtures sont créées dans un sous-dossier temporaire propre, avec espaces et caractère accentué. Elles sont conservées pour inspection. Aucun processus Java ni client Minecraft n'est lancé. La commande écrit `build/rc2-windows/windows-launchers-results.json` ; les chemins locaux détaillés restent dans cette preuve locale et ne doivent pas être publiés sans nettoyage.

| Scénario | Attendu |
|---|---|
| Contrôleur RC1 avec modules hérités incompatibles | Échec `Get-FileHash`, ZIP sans empreinte : reproduction rouge |
| Contrôleur RC2 direct avec le même environnement | Succès et SHA256 vérifié indépendamment |
| BAT 05 depuis CMD avec le même environnement | Succès et SHA256 vérifié indépendamment |
| Deux sauvegardes successives | Deux paires distinctes, sauvegardes et contrôle exclus |
| Fichier source verrouillé | Sortie 1, source conservée, aucun ZIP final ou partiel |
| Jonction pointant hors installation | Refus avant inclusion, aucun ZIP final |
| Adresse serveur non locale | Refus explicite |
| Propriétés normales ; espaces, séparateurs alternatifs et commentaires | Acceptés avec les mêmes valeurs protégées |
| Doublons `server-ip` identiques ou contradictoires, dont variante avec espaces et `:` | Refus avant toute opération |
| Alias de clés échappées, Unicode ou tiret échappé | Refus avant toute opération |
| Doublon `online-mode`, authentification absente ou `false` | Refus avant toute opération |
| Continuation de ligne, port dupliqué, valeur réseau échappée ou BOM UTF-8 | Refus avant toute opération |
| Arrêt d'une fixture déjà arrêtée | Succès sans processus serveur |
| Annulation de la réinitialisation | Aucun changement de données ni sauvegarde |
| Confirmation de la réinitialisation sur fixture | Sauvegarde préalable, monde/configuration initiaux restaurés, anciens fichiers conservés |

Résultat du dernier passage : **25 scénarios satisfaits**, dont un scénario rouge RC1 attendu, neuf contrôles RC2 initiaux et quinze cas ciblés sur les propriétés réseau. Aucun scénario ignoré. Le compte rendu distingue volontairement la reproduction d'un défaut ancien d'une réussite du produit RC2.

## Intégration locale et limites

Copier les cinq BAT et `outils/Controle-Nocturne.ps1` dans la nouvelle installation. Réutiliser **localement seulement** une `outils/partie-initiale.zip` autorisée correspondant à la carte/configuration RC2. La carte Lemon-Fox et cette archive initiale ne font pas partie des sources redistribuables. Le port de cette installation doit différer de RC1 et de la copie QA. Ne pas copier un état de processus `.controle/serveur.json` d'une autre installation.

## Cycle réel de sauvegarde et de restauration

Le 6 décembre 2026, le candidat final installé a fait l'objet d'un cycle distinct, après son arrêt propre. Le parcours du client officiel et le démarrage/arrêt de Paper ont été contrôlés séparément sur cette installation par la recette coordonnée. Le cycle ci-dessous ne démarre aucun processus Java et n'ouvre aucun port serveur.

| Contrôle sur les données réelles privées | Résultat vérifié |
|---|---|
| Baseline RC2, `world/` et `plugins/Nocturne/` | 99 fichiers, plus un manifeste interne ; 3 253 350 octets compressés |
| Ancienne baseline RC1 et marqueur provisoire | Conservés sous `.controle/artefacts-provisoires/`, hors sauvegardes finales |
| Sauvegarde complète de l'installation arrêtée | 716 fichiers, 330 734 536 octets compressés ; contrôleur terminé en 11,392 s |
| Intégrité de la sauvegarde | Chaque entrée comparée par longueur et SHA256 ; empreinte globale confirmée par .NET, le fichier `.sha256` et `certutil` |
| Extraction avant réinitialisation | 716 fichiers comparés à l'installation source |
| Réinitialisation, exclusivement dans la copie isolée | 99 fichiers de monde/configuration identiques à la baseline ; monde et configuration modifiés conservés dans `.controle/avant-reinitialisation-*` |
| Sauvegarde automatique avant cette réinitialisation | 717 fichiers, dont le témoin ajouté uniquement dans la copie ; chaque entrée vérifiée |
| Restauration complète de cette sauvegarde dans un autre dossier vide | 717 fichiers identiques par chemin, longueur et SHA256 |
| Préservation de l'installation source | 716 fichiers inchangés après le cycle, hors `.controle` et `Sauvegardes` ; port RC2 toujours fermé |

Empreintes des archives privées contrôlées :

- Baseline RC2 : `BC03B42EBC2FC8ACBD657649C668B35EF538AD59B7A4D43FB259374D826B8C33`.
- Sauvegarde complète réelle : `0CABAD9A64741178CB9DC4EAB1A908557E666D413308E491C802747158422D93`.
- Sauvegarde préalable à la réinitialisation isolée : `0C8E7E98440159DE43E3431E4E7381804C5082940B8E9BE976CA3049930F6A3F`.

Les preuves détaillées, manifestes privés et sorties du contrôleur sont conservés localement dans `build/rc2-windows/`. Le résultat consolidé est `private-final-cycle-latest.json` ; il renvoie au cycle réussi `real-cycle-20261206T062610247Z` et aux preuves de la sauvegarde `real-cycle-20261206T062350374Z`. Ces fichiers locaux contiennent des chemins et données privées et ne font pas partie des artefacts redistribuables.

## Limites de restauration Windows

L'extraction de recette par `System.IO.Compression.ZipFile` sous Windows PowerShell 5.1/.NET Framework a échoué dans le chemin profondément imbriqué du worktree : une bibliothèque Paper possède déjà un chemin relatif de 148 caractères, dépassant alors la limite classique de 260 caractères avec le dossier de destination. L'archive elle-même avait passé les contrôles complets ; aucune donnée de l'installation d'origine n'a été modifiée par cet échec. La preuve de l'échec est conservée. La reprise n'a pas recréé la baseline ni la sauvegarde déjà vérifiées : elle a extrait la même archive dans un chemin temporaire court, puis comparé tous les fichiers avant de poursuivre.

Cette limite de l'outil de recette peut aussi affecter une restauration réelle effectuée avec un outil Windows qui conserve `MAX_PATH`. Le guide installé recommande donc un **nouveau dossier vide au chemin court**, plutôt qu'une arborescence profondément imbriquée. Il ne faut ni fusionner une archive avec un serveur actif, ni activer des protections moins strictes pour contourner une erreur. La prise en charge de tous les outils d'extraction ou d'un chemin Windows arbitrairement long n'est pas démontrée.

La restauration complète vérifiée consiste en une extraction et une comparaison de fichiers. **Le serveur restauré n'a pas été redémarré pendant ce cycle.** La mesure de 11,392 s porte sur cette installation, son volume de données et le disque de cette machine ; elle ne garantit ni un débit universel ni l'espace nécessaire pour d'autres serveurs. Prévoyez les archives, les copies extraites et une marge suffisante. Les données de carte et les archives restent exclusivement locales, conformément aux droits de Lemon-Fox.
