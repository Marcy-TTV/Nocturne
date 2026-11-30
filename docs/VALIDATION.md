# État de validation

## Synthèse de la validation locale (Paper 26.3 + Java 25)

Le projet compile intégralement et produit `build/libs/Nocturne-1.0.0-dev.jar` avec **Java 25** (Temurin `25.0.5+8` dans `.tools/`) et **Gradle 9.8.2** contre **Paper API `26.3.build.242-stable`** verrouillée par Gradle dependency locking.

Ce document distingue le code livré, les suites automatisées exécutées (Java, Node.js, serveur Paper 26.3 réel isolé avec clients protocolaires) et ce qui relève encore d'une vérification visuelle dans le client graphique officiel Minecraft.

| Vérification | État actuel |
| --- | --- |
| Compilation complète Java 25 + Paper `26.3.build.242-stable` | Opérationnelle (`.\gradlew.bat build engineTest`) ; `build/libs/Nocturne-1.0.0-dev.jar` généré sans erreur |
| Suite moteur autonome (`engineTest`, sans API Paper) | Opérationnelle : tests unitaires des règles, rôles, scrutins, conditions de victoire, politiques de bots, catalogue déterministe et campagnes de **1 000** et **10 000** parties simulées |
| Suite complète Java (`test`) | Opérationnelle : moteur + persistance YAML (`config.yml`, `roles.yml`, `stats.yml`, `player_state.yml`), protection d'arène, transport `BotBridge` et menus GUI |
| Suite client Node.js (`tools/connected-bots/client.test.cjs`) | Opérationnelle (`node --test`) : connexion à la demande, cycle de vie des profils `BOT1`–`BOT24` et protocole du pont local |
| Isolation sécurité production sur Paper 26.3 réel | Vérifiée : sans `-Dnocturne.localOfflineBots=true` et avec `connected-bots.enabled: false` par défaut, aucun port HTTP local n'est ouvert et aucun fichier `connected-bots-bridge.json` n'est créé |
| Recette E2E sur serveur Paper 26.3 isolé (`127.0.0.1:25576`) | Vérifiée : 0 auto-connexion au démarrage du worker 24 comptes, partie 12 joueurs (`1 admin + 11 bots`), maintien de `/nocturne admin` ouvert pendant les transitions, `/nocturne leave` + `/nocturne join`, annulation propre, `1 admin spectateur + 24 bots` (25 connexions sur 30 places), parties successives sans redémarrer Paper |
| Pack de ressources original (`Nocturne-resource-pack.zip`) | ZIP livré et vérifié (10 rôles + 2 modèles d'action `nocturne:vote` et `nocturne:power` liés lorsque le pack est chargé, repli vanilla sinon) |
| Rendu visuel dans le client graphique officiel Minecraft | À confirmer visuellement en jeu (Dialogs natifs, rendu 3D du pack et confort visuel des menus) |

---

## Périmètre fonctionnel et sécurité couvert (B1–B11)

- **Sécurité production et cycle de vie** :
  - `connected-bots.enabled: false` par défaut dans `config.yml` (suppression au démarrage de tout ancien `connected-bots-bridge.json`, extinction complète de l'`ExecutorService` HTTP dans `BotBridge.close()`).
  - Activation automatique sur l'instance locale de test via `Lancer-serveur-test.bat` (`-Dnocturne.localOfflineBots=true`).
  - Refus d'attribution ou de réutilisation d'un compte opérateur / `nocturne.admin` par les bots hors ligne, et garde-fou `allowsMainOffline` exigeant strictement `server-ip=127.0.0.1` sur le port `25565` (une liste blanche ne constituant jamais une authentification en mode `online-mode=false`).
  - Mode serveur dédié (`dedicated-auto-join: true`) ou multi-modes (`dedicated-auto-join: false`) avec `/nocturne <join|leave|admin|test>` (`join` et `leave` ouverts aux joueurs non-OP).
- **Correctifs vérifiés B1 à B11** :
  - **B1** : Connexion des bots locaux strictement à la demande (`BOT1`–`BOT24`), jusqu'à 24 bots + 1 administrateur spectateur sur serveur local à 30 connexions, nettoyage complet après fin ou annulation et relance sans redémarrage.
  - **B2** : Conditions de victoire (`WinConditionEvaluator`) distinguant camp et objectif personnel (priorité du couple d'Amoureux de camps opposés vivant, impasse `DRAW` du couple Loup Blanc + Loup-Garou ordinaire, au moins un loup loyal vivant requis pour `WOLVES`, `DRAW` si seul un neutre survit).
  - **B3** : Coordination du vote nocturne de meute (`PACK_VOTE`), protection du partenaire amoureux sur toutes les actions hostiles (dont `WHITE_KILL`), et utilisation effective de `POISON` par la Sorcière `STRATEGIC`.
  - **B4** : Préservation intégrale des durées de tours et de prompts (`SHOOT`, `SUCCESSOR`, révision de 8 s) après un `ABANDON` survenu pendant un tick, mode développement 3–24 joueurs, et seuils sûrs `withConnectedBotMinimums` pour les bots TCP accélérés.
  - **B5** : Saut automatique des tours nocturnes sans cible légale (dont `PACK` en duel Loup Blanc vs Loup-Garou) et reprise immédiate cohérente après `ABANDON`.
  - **B6** : Restauration atomique sécurisée (`GameController.restore`, `resetLobby`, `SnapshotStore`) évitant tout blocage en `SPECTATOR` après déconnexion d'un joueur mort et protégeant l'état d'origine en cas d'échec de téléportation.
  - **B7** : Menus d'administration indépendants (`GuiMenu.independent()`) restant ouverts aux changements de phase, confirmations liées à `sessionId`, paliers `presets` lus depuis `roles.yml`, et statistiques incluant les joueurs hors ligne (`StatsService.listAll`).
  - **B8** : Vote par clic sur avatar limité aux participants vivants assis, non-spectateurs et visibles (`canSee`).
  - **B9** : Affichage `Choix de : …` sur les cibles du vote nocturne de meute (`GameSession.voteBallots()`).
  - **B10** : Résolution par `uuid` de la victoire individuelle du Bouffon.
  - **B11** : Blocage complet du déplacement du Journal au lobby (touches `1–9` et curseur), modèles `nocturne:vote` / `nocturne:power` du pack et intégration complète de `messages_fr.yml`.

---

## Reproduire les vérifications sur Windows

Avec le JDK 25 local fourni dans `.tools/` (ou via `compiler.bat`) :

```powershell
$env:JAVA_HOME = (Resolve-Path ".\.tools\jdk-25.0.5+8").Path
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"

# Compilation complète + tests Java + moteur pur (incluant 1 000 et 10 000 parties simulées)
.\gradlew.bat build engineTest --rerun-tasks --console=plain

# Suite unitaire du lanceur Node.js
& "C:\Users\ahmed\AppData\Local\Nocturne\runtime\node.exe" --test tools\connected-bots\client.test.cjs
```

Les rapports XML détaillés sont générés sous `build/test-results/test/` et `build/test-results/engineTest/`, et le plugin compilé sous `build/libs/Nocturne-1.0.0-dev.jar`.

---

## Pack de ressources original

`build/distributions/Nocturne-resource-pack.zip` contient les dix rôles et les deux modèles d'action (`nocturne:vote` et `nocturne:power`). SHA-1 : `9209327a6fc1ebc0707eaace21b29a9baec1ad14` ; SHA-256 : `ea6c583c3670572c978af1116b7423027d893a01304bfff49bc3bd2a9b26a81e` (`pack.mcmeta` format `[97, 1]`). La liaison des modèles d'items n'est appliquée qu'après réception de l'événement `SUCCESSFULLY_LOADED` pour le joueur concerné, avec repli vanilla automatique dans tous les autres cas.

## Vérification finale recommandée avant une soirée publique

Avant une ouverture publique avec de vrais joueurs :
1. Vérifier visuellement depuis un client Minecraft Java 26.3 officiel l'ouverture des Dialogs natifs (`AdminDialogs`), la lisibilité des menus et, si activé, le téléchargement HTTPS du pack de ressources.
2. Ajuster `dedicated-auto-join` (`true` sur serveur dédié Nocturne, `false` sur serveur multi-modes) et conserver `connected-bots.enabled: false` en production.
