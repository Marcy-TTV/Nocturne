# Revue indépendante finale — dossier de conception V10

**Revue documentaire achevée le 5 décembre 2026** sur la branche `codex/nocturne-v10`, à la révision 3 du catalogue et du plan. Aucune recherche externe supplémentaire, modification du jeu, compilation, test Paper ou test V10 n’a été effectué pour cette revue. L’état contrôlé demeure une proposition : aucune implémentation définitive n’est autorisée sans validation du propriétaire.

## Constat

Le dossier est cohérent pour présenter et valider la conception, sous réserve des arbitrages répertoriés. Le catalogue contient 36 identités; le collector des 25 ans en reprend 17 et introduit quatre types nouveaux. Capitaine, Garde Champêtre, métiers, statut de Vagabond, liens/effets, événements et variantes sont distincts des identités secrètes.

Les références **S13 anglais** et **S14 français** sont utilisées de manière uniforme dans le registre, le catalogue, la matrice et les contrats de validation. Le PDF français établit le calendrier Comédien → Singe → Voyante → Meute → Mère → Sorcière → Colosse et les limites propres au collector. Les croisements avec des identités absentes de cette boîte restent présentés comme conventions proposées. La mort immédiate du Singe, l’exclusion de la Petite Fille pendant l’appel individuel de la Mère, les secondes condamnations de l’Idiot, le statut du blason déjà révélé pour la Servante et les restrictions de réserve du Comédien ne sont plus des décisions à demander.

La fenêtre du Colosse reflète maintenant correctement S14 p.17 : l’attaque est annoncée, les Loups et le Colosse sont réveillés ensemble, et l’information de cette fenêtre leur est accessible. La cible choisie n’est pas pour autant diffusée au village ou aux spectateurs avant le moment autorisé. L’architecture, la fiche d’expérience, la matrice et le plan de validation sont alignés sur cette distinction.

Les 52 identifiants `INT` ont chacun un groupe de scénario futur `T-INT`, relié à 36 contrats `R` et aux 15 fixtures existantes lorsqu’elles sont pertinentes. Les tests proposés distinguent moteur déterministe, audiences/confidentialité, intégration Paper et compréhension humaine. Ce sont des spécifications, pas des résultats d’exécution.

Le catalogue interactif et le plan affichent tous deux la révision 3 du 5 décembre; les archives de plan r1/r2/r3 et leurs empreintes sont conservées. Le jeu de données du catalogue contient 36 fiches, 52 interactions, 15 fixtures, 8 arbitrages et 14 références. Les **18 contrôles navigateur rapportés pour r3** couvrent navigation, filtres, notes, export/copie, plan intégré, absence de chargement externe et vues 1440/390 sans débordement. Au contrôle ciblé, les annotations r2 sont encore importables sous la clé de stockage r3 et l’export nomme sa révision courante. Les 36 rôles et 52 interactions restent inchangés. Cela vérifie le document dans un navigateur, pas le comportement de Nocturne V10.

## Arbitrages véritablement ouverts

Le document [decisions.md](../decisions.md) et le catalogue interactif présentent huit choix avec recommandations, alternatives, traçabilité et conséquences de report :

1. **D01 — Référentiel des divergences** : priorité du livret 25 ans pour les personnages qu’il contient, Pacte pour les autres, ou Pacte comme règle des personnages anciens avec les nouveautés seules ajoutées.
2. **D02 — Transferts de la Servante** : gérer les états propres, ressources globales, succession et couples recoupés selon une convention explicite, ou refuser les compositions ambiguës.
3. **D03 — Égalités et verdict** : ordre de priorité du Capitaine face au Bouc, plus l’ordre composé grâce / Servante / réactions / second scrutin du Juge.
4. **D04 — Croisements interextensions** : consommation des résistances et causes, suppression des capacités, infection, pouvoirs copiés, voisinage réduit et préjudices entre amoureux; conventions déterministes proposées ou compositions concernées bloquées.
5. **D05 — Victoires simultanées** : refuser avant attribution les combinaisons sans oracle ou définir une règle Nocturne explicite pour chaque collision.
6. **D06 — Petite Fille dans Minecraft** : observation partielle avec risque de découverte, à éprouver avant disponibilité, ou rôle différé jusqu’à une transposition fidèle.
7. **D07 — Modules requis** : bâtiments/métiers logiques et Spiritisme optionnels, ou report de Pyromane, Gitane et Corbeau officiel tant que leurs modules ne sont pas prêts.
8. **D08 — Absence humaine sur un choix obligatoire** : suspension et décision de l’organisateur, ou défaut de choix propres à chaque rôle, annoncés avant partie. Le cas d’une Meute qui n’arrive pas à choisir — aucune victime — est déjà établi par S14 p.19.

Les deux profils **Classique V9.1 conservé** et **Thiercelieux distinct** ont été explicitement demandés; ils ne figurent plus parmi les choix ouverts. Le Juge, les fratries, le silence des chats Nocturne et l’impossibilité technique de contraindre un vocal externe sont documentés comme adaptations/prémisses. Le choix de technologie, de structure interne ou de présentation n’est pas déguisé en arbitrage de gameplay.

## Limites restantes et verdict

Les textes complets des cartes Spiritisme restent une dépendance avant l’implémentation du module Gitane. La matrice note les contradictions éditoriales et les croisements sans oracle au lieu de les présenter comme des règles vérifiées. Les propositions de composition et d’équilibre attendent des parties entre humains; les clients automatisés restent limités à la validation technique.

La revue ne relève pas de contradiction documentaire bloquante supplémentaire après harmonisation. Le dossier est prêt à être soumis au propriétaire pour décisions de conception. Un choix reporté doit conserver les rôles ou compositions concernés indisponibles jusqu’à résolution. **Aucun rôle V10 n’est implémenté, compilé ou testé.** La V9.1, sa carte, ses interfaces, ses cinématiques et son audio restent hors des changements de cette livraison.
