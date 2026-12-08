# Nocturne 1.0.1 — suivi de finalisation

Reprise le 8 décembre 2026 depuis HEAD `7500377` sur `codex/nocturne-finalisation`, alors trois commits en avance sur son suivi distant. Cette note ne constitue ni une déclaration de version prête, ni une autorisation de fusion ou de publication. L’archive 1.0.0 de l’[état d’implémentation](implementation-status.md) demeure inchangée.

## Preuves ciblées conservées

- **D06 — Petite Fille :** les sept suites ciblées Java 25 sont documentées avec 100 tests réussis, aucun échec, erreur ou test ignoré dans `nocturne-ai/STATE.md`. Le correctif et la recette isolée sont déjà commités. Cela ne remplace pas l’observation humaine sur le client Minecraft officiel; INT-045 reste partielle.
- **Reconnexion de la Puissante Mère :** les sept tests de `CriticalAdditionalReconnectionGameTest` ont réussi; le nouveau cas couvre ses deux fenêtres, les effets et audiences privés, ainsi que l’absence d’une troisième action. La preuve est au rapport JUnit `build/test-results/test/TEST-fr.marcy.nocturne.game.CriticalAdditionalReconnectionGameTest.xml` et dans la ligne INT-050 ci-dessous.
- **Reconnexion de la Voyante :** un test ciblé a réussi séparément sous `engineTest`; la méthode contrôle les inspections privées, le non-réarmement pendant la même nuit et la disponibilité à la nuit suivante. Son rapport distinct est `build/test-results/engineTest/TEST-fr.marcy.nocturne.game.CriticalAdditionalReconnectionGameTest.xml`.
- **Récupération Paper :** la preuve P24B de crash/redémarrage et de retour au lobby reste décrite dans le [rapport candidat](release-candidate.md) et le [registre d’interactions](critical-interaction-execution.md). Le test unitaire de récupération couvre actuellement des garde-fous de téléportation; cette portée ne démontre pas seule toute la restauration durable.

Ces sorties JUnit proviennent de lancements différents. Le rapport `test` à sept cas et le rapport `engineTest` à un cas ne forment pas une même campagne. Aucun des résultats D06, Mère ou Voyante n’a été relancé pour cet addendum.

## Spiritisme, Gitane, Garde et événements

Les livrets officiels français consultés établissent le fonctionnement général de la Gitane et du Spiritisme, mais ne donnent aucune des vingt questions des cinq cartes. Une source officielle anglaise supplémentaire corrobore le mécanisme général et la présence de 36 événements; elle n’ajoute ni ces questions ni un catalogue complet. Les sources et leur portée figurent dans [sources.md](sources.md).

Le Garde Champêtre est représenté uniquement par le modèle isolé `PublicOffices`; il n’est pas raccordé à une partie. Ce modèle attend une annonce d’événement validée par un module événementiel. Les cinq effets actuellement vérifiés ne forment pas les 36 cartes et laissent plusieurs critères d’application hors du moteur — ils ne justifient pas une activation partielle improvisée. En conséquence, aucun effet, questionnaire, événement ou choix par défaut n’est ajouté à partir d’une supposition.

Une première tranche du protocole Spiritisme est maintenant implémentée dans `SpiritismDeck`, avec quatre tests ciblés réussis sous JBR 25 et compilation du JAR 1.0.1. Le modèle exige un catalogue injecté de cinq cartes complètes, réserve l’offre des quatre questions à la Gitane désignée, mémorise sa sélection et la présente au premier éliminé à l’aube avant de défausser la carte. Il ne contient aucun catalogue de substitution et n’est raccordé à aucune partie. INT-040 reste donc bloquée et le module reste désactivé tant que les vingt questions exactes ne sont pas disponibles et que le protocole n’est pas raccordé aux fenêtres et audiences du moteur.

## Obligations encore ouvertes

Le registre compte **44 obligations acquises au périmètre décrit, 7 partielles et 1 bloquée**; il ne revendique pas 52/52. Les compléments Voyante ne font pas passer INT-050 au statut acquis, car la couverture transversale de tous les rôles et phases manque encore.

- INT-018, INT-019, INT-021 et INT-039 restent partielles tant que les modules Gitane/Spiritisme et Garde/Événements restent verrouillés.
- INT-040 reste bloquée par les questions exactes des cartes Spiritisme.
- INT-045 reste partielle en attente de l’essai humain D06 sur client officiel.
- INT-050 et INT-051 restent partielles pour leur couverture transversale complète; les scénarios ciblés et P24B ne la remplacent pas.

Ces statuts et les méthodes exactes sont maintenus dans le [registre d’exécution](critical-interaction-execution.md). La prochaine tranche de gameplay sur ces modules nécessite les textes exacts ou des décisions explicites pour les critères que les sources laissent ouverts. Les validations déjà réussies sont conservées; aucun build ni test supplémentaire n’est requis par cette mise à jour documentaire.
