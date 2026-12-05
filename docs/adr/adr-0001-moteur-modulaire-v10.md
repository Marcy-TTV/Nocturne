---
title: "ADR-0001: Moteur modulaire V10 et profils de règles compatibles"
status: "Proposed"
date: "2026-12-04"
authors: "Propriétaire de Nocturne ; coordination technique Codex (proposition)"
tags: ["architecture", "decision", "v10", "rules", "compatibility"]
supersedes: ""
superseded_by: ""
---

# ADR-0001: Moteur modulaire V10 et profils de règles compatibles

## Status

**Proposed**. La présente décision attend la validation de la première livraison V10 par le propriétaire. Elle ne vaut ni autorisation d’implémenter, ni décision de fusion ou publication. Les parties prenantes sont le propriétaire qui fixe les règles et l’expérience, le mainteneur du plugin et les groupes d’amis humains qui y jouent.

## Context

- **CTX-001**: La V9.1 publiée à `dd895a04c460dfe69908a428813c6f01f610d7e4` est la référence stable. Son code de jeu, sa carte, ses interfaces, sa bande-son et ses cinématiques doivent être préservés. Cette première livraison est documentaire.
- **CTX-002**: `GameSession` est un moteur Java déterministe indépendant de Paper, avec tokens de session et de phase, intentions nocturnes, file de décès et événements adressés. Ces acquis permettent une évolution incrémentale.
- **CTX-003**: Les camps des dix cartes sont actuellement statiques, les tours nocturnes et réactions posthumes sont codés par cas, et une victime n’a qu’une cause de décès retenue. Les personnages supplémentaires exigent transformations, ressources, effets et objectifs dont les relations ne se réduisent pas à une enum de camp.
- **CTX-004**: Les éditions officielles ne forment pas un unique règlement universel sans contradictions. Les variantes Nocturne existantes, dont le Bouffon, ne doivent être ni renommées ni présentées comme personnages officiels équivalents.
- **CTX-005**: Les parties regroupent jusqu’à 24 humains. Les bots restent des clients de validation technique ; aucun développement de stratégie artificielle n’est autorisé. Aucune nouvelle API, dépendance payante ou illustration propriétaire n’est nécessaire à la proposition.
- **CTX-006**: La reconnexion et la pause conservent l’état en mémoire ; un crash/redémarrage recrée actuellement un lobby et restaure les états Minecraft. Une reprise durable de nuit n’est pas une capacité existante.

## Decision

- **DEC-001**: Conserver une seule `GameSession`, autorité exclusive de l’état de partie, et la séparation moteur Java / adaptation Paper. Ajouter des responsabilités ciblées pour capacités, fenêtres, résolution, victoire et projections par destinataire, sans moteur de script ni infrastructure supplémentaire.
- **DEC-002**: Séparer carte initiale, identité active, appartenance actuelle, accès à la meute, objectifs personnels, pouvoirs et connaissances. Les pouvoirs restent du code Java explicite avec des états typés ; les données de catalogue ne deviennent pas un langage de programmation.
- **DEC-003**: Construire les fenêtres à partir d’un profil de règles et de précédences sourcées. Résoudre les intentions par lots cohérents, conserver les causes concurrentes, traiter les réactions obligatoires par une file idempotente et vérifier les victoires aux instants prescrits. Les conflits d’édition sans réponse officielle restent des décisions à valider.
- **DEC-004**: Conserver le profil Classique Nocturne V9.1 et le profil distinct Thiercelieux, exigence confirmée par le propriétaire. Ce dernier désigne son référentiel et ses modules. Ni double voix du Capitaine, ni changement de condition de victoire, ni système de métiers/événements ne modifie une ancienne composition sans sélection explicite.
- **DEC-005**: Faire lire les menus à partir de vues filtrées et d’actions calculées par le moteur. Les informations sont classées avant leur envoi ; aucun menu humain ne reçoit un état omniscient pour masquer ensuite les secrets localement.
- **DEC-006**: Préserver les identifiants sérialisés et les anciens lecteurs. Proposer un format additionnel/versionné uniquement si les nouvelles compositions ou traces l’exigent, avec tests de lecture historique et sans réécriture automatique à l’ouverture.
- **DEC-007**: Maintenir le contrat de récupération V9.1 après crash. Une reprise durable de partie, une nouvelle dépendance ou une modification du contrat de persistance feront l’objet d’un accord distinct s’ils deviennent nécessaires.

## Consequences

### Positive

- **POS-001**: Les variantes classiques peuvent être vérifiées par comparaison de traces déterministes, avec les mêmes gagnants, événements, ressources et chemins d’action.
- **POS-002**: Les conversions et pouvoirs temporaires utilisent un état explicite ; on évite de faire dépendre secrètement les autorisations ou victoires du rôle imprimé d’origine.
- **POS-003**: Les protections, causes multiples et réactions deviennent testables sans serveur, tout en conservant les interfaces et la présentation Paper déjà validées.
- **POS-004**: Les références officielles et arbitrages sont rattachés au profil choisi. L’organisateur sait quel règlement sa composition applique.
- **POS-005**: Les projections privées donnent une frontière testable contre les fuites via GUI, chat, sons, cinématiques et historiques.

### Negative

- **NEG-001**: Maintenir une compatibilité comportementale exige une matrice de tests et des traces différentielles ; un découpage modulaire seul ne garantit pas l’absence de régression.
- **NEG-002**: Les causes multiples, effets et échéances ajoutent de l’état. Leur cycle de vie et leur terminaison doivent être établis pour chaque capacité réellement ajoutée.
- **NEG-003**: Deux profils compliquent légèrement la préparation ; l’interface doit montrer la règle sélectionnée sans multiplier les menus ni expliquer l’architecture aux joueurs.
- **NEG-004**: Certaines transpositions, en particulier une action physique d’observation, des métiers ou des événements, ne peuvent être déclarées fidèles avant arbitrage et vérification humaine.
- **NEG-005**: Le choix de conserver le lobby sûr après crash ne fournit pas une reprise de nuit ; les nouveaux effets en mémoire sont perdus avec la partie interrompue, comme la session V9.1 actuelle.

## Alternatives Considered

### Allonger les switches et ajouter un booléen par rôle

- **ALT-001**: **Description**: Poursuivre directement `NightTurn`, `availableActions`, `eligibleTargets`, `drainDeaths` et `WinConditionEvaluator` par des cas spéciaux pour chaque nouvelle carte.
- **ALT-002**: **Rejection Reason**: La même condition apparaîtrait dans plusieurs chemins, notamment après reconnexion ou transformation ; le nombre d’interactions augmente plus vite que le nombre de cartes. Des extractions ciblées suffisent à éviter cette duplication sans refonte complète.

### Remplacer le moteur par un ECS ou un DSL universel

- **ALT-003**: **Description**: Représenter toutes les règles et résolutions dans un système de composants générique ou un langage de règles chargé depuis YAML.
- **ALT-004**: **Rejection Reason**: Coût, interprétation, validation des scripts et débogage sont disproportionnés pour 24 joueurs. Le moteur existant est testable, et les exceptions des livrets restent mieux lisibles dans du Java typé.

### Maintenir deux moteurs complets V9.1 et V10

- **ALT-005**: **Description**: Copier `GameSession` et ses contrôleurs pour isoler l’ancien mode.
- **ALT-006**: **Rejection Reason**: Double maintenance des corrections, du chat et des garanties de confidentialité. Un profil de compatibilité partage les mécanismes prouvés ; les tests protègent les différences voulues.

### Unifier toutes les cartes sous un seul règlement modifié

- **ALT-007**: **Description**: Remplacer progressivement les règles V9.1 par un règlement hybride où tous les personnages utilisent la même convention de vote, protection et victoire.
- **ALT-008**: **Rejection Reason**: Cela contredirait la préservation du mode classique et présenterait des arbitrages de transposition comme règles officielles. La sélection du profil rend ces décisions visibles et réversibles.

## Implementation Notes

- **IMP-001**: Aucun code ni format n’est modifié par cet ADR. Première étape après accord : caractériser les règles V9.1, puis extraire une responsabilité à la fois à l’occasion d’un pouvoir nécessaire.
- **IMP-002**: Les modules déclarent précédences et fenêtres, mais le coordinateur applique les règles de référence. Une composition avec cycle non résolu, réserve impossible ou dépendance non supportée est bloquée avant attribution ; les conseils d’équilibrage restent non bloquants.
- **IMP-003**: Tokens et révisions invalident les choix périmés ; les callbacks Paper retournent au thread serveur et revalident joueur, session, phase, pouvoir et cibles. Les objets Bukkit ne traversent pas les frontières async.
- **IMP-004**: Un identifiant d’occurrence consommée empêche la répétition de réactions. Chaque traitement doit faire progresser un état fini ; aucune limite arbitraire ne supprime silencieusement des effets officiels.
- **IMP-005**: Les clés V9.1, le wrapper, Java 25, l’API Paper épinglée, `player_state.yml`, les historiques et anciens replays sont préservés. Tout nouveau format reçoit lecteur compatible, tests de corruption et de récupération et stratégie de retour arrière approuvée.
- **IMP-006**: Les critères de réussite sont les traces classiques identiques, les scénarios déterministes des nouvelles cartes, les cas négatifs de confidentialité, les chaînes finies et une recette Paper jusqu’à 24 clients. Les bots n’apportent aucune preuve de plaisir, de compréhension humaine ou de rendu sonore.
- **IMP-007**: Une mesure de complexité ne sera annoncée qu’avec un outil, un seuil et un résultat réellement mesurés. Après une extraction, compiler et lire explicitement les compteurs de tests à zéro échec. Aucune mesure ou exécution de ce type n’est déclarée faite dans cet audit.
- **IMP-008**: Aucun profilage attach n’a été nécessaire pour la proposition. Une collecte future suit les niveaux de permission de `java-diagnostics`, sur une copie isolée, avec consentement pour JFR, histogramme ou dump et conservation locale des données sensibles.

## References

- **REF-001**: [Audit et architecture V10](../v10/architecture.md), basé sur le HEAD V9.1 cité dans le contexte.
- **REF-002**: [Catalogue officiel et comparaison](../v10/catalogue.md) et [sources vérifiées](../v10/sources.md), pour les pouvoirs et différences d’édition. Leur absence de précision ne vaut pas autorisation d’inventer une règle.
- **REF-003**: [Plan de validation V10](../v10/validation-plan.md), critères proposés à exécuter après accord.
- **REF-004**: [GameSession](../../src/main/java/fr/marcy/nocturne/game/GameSession.java), [résolution nocturne](../../src/main/java/fr/marcy/nocturne/game/action/NightActionResolver.java), [victoires](../../src/main/java/fr/marcy/nocturne/game/win/WinConditionEvaluator.java) et [descripteur Paper existant](../../src/main/resources/plugin.yml).
- **REF-005**: [Validation V9.1](../v9.1/validation.md). Ces preuves historiques ne sont pas des tests V10 nouvellement exécutés.
