# Nocturne 1.0.1 — suivi de finalisation

Reprise le 8 décembre 2026 depuis `120096d` sur `codex/nocturne-finalisation`. Le propriétaire a autorisé des mécaniques originales : les anciennes attentes de textes officiels complets sont remplacées par les **variantes Nocturne**. Cette note ne constitue ni une validation indépendante, ni une autorisation de fusion ou de publication. L’archive 1.0.0 de l’[état d’implémentation](implementation-status.md) demeure inchangée.

## Preuves ciblées conservées

- **D06 — Petite Fille :** les sept suites ciblées Java 25 sont documentées avec 100 tests réussis, aucun échec, erreur ou test ignoré dans `nocturne-ai/STATE.md`. Le correctif et la recette isolée sont déjà commités. Cela ne remplace pas l’observation humaine sur le client Minecraft officiel; INT-045 reste partielle.
- **D06 — banc Paper protocolaire :** avec le JAR SHA-256 `89399DA07E4A9619000BB9B4876A7067350C00C274B75113B0C1F9542A4B5CA3`, Paper 26.3 build 242 et huit clients protocolaires, `D06=technical` passe : touche F réelle (`SWAP_ITEM_WITH_OFFHAND`), trois affichages et audiences privées, pause/reprise, expiration à 40 ticks, non-réarmement, découverte par punch réseau, nettoyage et retour lobby. Le premier essai du banc envoyait par erreur le statut protocolaire voisin ; cette correction concernait le banc, pas la production. Cette preuve ne remplace pas l’essai humain du client officiel ; INT-045 reste partielle.
- **Reconnexion de la Puissante Mère :** les sept tests de `CriticalAdditionalReconnectionGameTest` ont réussi; le nouveau cas couvre ses deux fenêtres, les effets et audiences privés, ainsi que l’absence d’une troisième action. La preuve est au rapport JUnit `build/test-results/test/TEST-fr.marcy.nocturne.game.CriticalAdditionalReconnectionGameTest.xml` et dans la ligne INT-050 ci-dessous.
- **Reconnexion de la Voyante :** un test ciblé a réussi séparément sous `engineTest`; la méthode contrôle les inspections privées, le non-réarmement pendant la même nuit et la disponibilité à la nuit suivante. Son rapport distinct est `build/test-results/engineTest/TEST-fr.marcy.nocturne.game.CriticalAdditionalReconnectionGameTest.xml`.
- **Récupération Paper :** la preuve P24B de crash/redémarrage et de retour au lobby reste décrite dans le [rapport candidat](release-candidate.md) et le [registre d’interactions](critical-interaction-execution.md). Le test unitaire de récupération couvre actuellement des garde-fous de téléportation; cette portée ne démontre pas seule toute la restauration durable.

Ces preuves historiques proviennent de lancements différents et ne s’additionnent pas. Le build transversal des variantes a ensuite revalidé le projet, car le moteur, le contrôleur, les menus et les configurations ont changé.

## Spiritisme, Gitane, Garde et événements

Le [guide des variantes Nocturne](nocturne-variants.md) décrit les vingt questions originales et les 36 événements originaux. Ces contenus ne sont pas présentés comme les cartes officielles de Thiercelieux. Aucun code de Leomelki, service payant ou IA en jeu n’est utilisé.

L’option `nocturne-variants`, désactivée par défaut et réservée au profil `THIERCELIEUX`, rend la Gitane sélectionnable et active le Garde Champêtre. L’administration, les presets YAML, les simulations, les clients connectés et le Journal transportent cette option. Le Capitaine nomme le Garde pendant le débat ; dès le lendemain, celui-ci peut choisir parmi trois événements d’une réserve de 36 cartes sans remise. Un seul événement est annoncé par jour, jusqu’à l’aube suivante. La fonction publique appartient à la personne et survit au changement de carte ; un décès la libère.

Après un premier décès, la Gitane reçoit une fenêtre nocturne dédiée : choix d’une question puis d’un Spirite vivant. À l’aube, la réponse booléenne exacte est figée. Le premier mort peut la transmettre au Spirite, qui choisit de la publier. Le silence et l’absence de connexion ne bloquent pas la partie. Une consultation consomme un groupe entier ; les cinq groupes appartiennent à la partie, y compris après héritage Servante, pause et reconnexion. Aucune liste de rôles ou identité secrète n’est transmise par le questionnaire.

Preuve de développement : `build/variants-full-build.log`, Java 25, **927 tests réussis**, zéro échec, erreur ou ignoré ; JAR recompilé SHA-256 `89399DA07E4A9619000BB9B4876A7067350C00C274B75113B0C1F9542A4B5CA3`. Les cas dédiés exercent les 36 effets dans `GameSession`, leurs expirations, le tribunal, les audiences, les cinq consultations, le Spirite mort, les fonctions de la Servante et la reconnexion. Un cas supplémentaire vérifie l’héritage d’une pile déjà entamée ; il ne s’ajoute pas au décompte du build précédent.

## Obligations encore ouvertes

Le [registre historique](critical-interaction-execution.md) reste la preuve du périmètre officiel précédent. Ses verrous de conception D07 ne décrivent plus les variantes autorisées. Aucun décompte 52/52 ni validation indépendante n’est revendiqué.

- INT-018/019 : les deux configurations Servante/Garde sont désormais couvertes dans une partie réelle du moteur, sans copie de fonction.
- INT-021 : l’héritage Gitane conserve les groupes déjà consommés ; la pile n’est jamais recréée.
- INT-039/040 : raccordements moteur et menus implémentés pour les variantes originales ; la recette Paper et la revue indépendante doivent être qualifiées séparément.
- INT-045 reste partielle en attente de l’essai humain D06 sur client officiel.
- INT-050 et INT-051 restent partielles pour leur couverture transversale complète; les scénarios ciblés et P24B ne la remplacent pas.

Le parcours humain D06 figure dans [player-test.md](player-test.md). L’observation officielle et collective n’est pas remplacée par des clients protocolaires. Studio, Cloudflare, fusion dans `main` et publication stable restent exclus.
