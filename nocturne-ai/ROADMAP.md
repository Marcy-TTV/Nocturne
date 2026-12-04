# Feuille de route vivante

Cette feuille guide une boucle continue. Après chaque résultat cohérent, consigner les preuves et reprendre l’amélioration qui apporte le plus aux joueurs. Une mission peut traverser plusieurs sessions. Une dépendance bloquée permet un travail indépendant. Le statut « Validé » exige les preuves de tous les critères applicables.

Statuts : À vérifier | Prêt | En cours | Bloqué | Implémenté, recette en attente | Validé. Un résultat partiel n'est pas une validation complète. Pour chaque tranche, inscrire ID, dépendances, preuve, prochaine action et limitation éventuelle.

| ID | Mission | Dépendances | Statut |
|---|---|---|---|
| N00 | Réconciliation du dépôt, instructions, baseline et reprise du travail Cloud | aucune | Validé |
| N01 | Recette Paper locale, harness reproductible, protection des données | N00 | Implémenté, recette en attente |
| N02 | Boucle classique fiable et confidentialité, parties successives | N00 | Implémenté, recette en attente |
| N03 | Système visuel et sonore, pack de ressources et fallback | N00, N02 pour les phases | Implémenté, recette en attente |
| N04 | Parcours joueur, menus, journal, tutoriel de rôle | N02, N03 pour les assets | Implémenté, recette en attente |
| N05 | Cinématiques et présentation des phases | N02, N03 | Implémenté, recette en attente |
| N06 | Arènes, outils de configuration, ambiance du village | N01 pour recette, N02 | Implémenté, recette en attente |
| N07 | Profondeur stratégique, compositions et modes optionnels | N02 | Implémenté, recette en attente |
| N08 | Spectateurs, replays humains et confidentialité | N02 | Implémenté, recette en attente |
| N09 | Progression cosmétique, statistiques, historique | N02, persistance validée | Implémenté, recette en attente |
| N10 | Simulations, stratégies de bots et équilibrage | N02, N07 | Validé |
| N11 | Durcissement, performances, sécurité et validation finale | continu, final après intégration | Implémenté, recette en attente |
| N12 | Recette de publication et livraison locale | N01–N11 selon périmètre retenu | Implémenté, recette en attente |

## Stratégie

Priorité du propriétaire au développement jouable. La prochaine tranche doit améliorer une partie réelle par le code de production. Les recettes ouvertes servent à vérifier les risques des changements concernés et les critères de release.

Livrer d'abord une partie classique exceptionnelle, puis élargir la rejouabilité. Si une mission est bloquée, consigner la cause et choisir une tranche réellement indépendante; ne pas répéter la même tentative sans changement des conditions. N01 peut être bloquée par les accès ou l'absence de client; continuer les tranches autonomes de N02–N11 tout en préservant les critères de recette. Ne pas empiler des modifications Paper non vérifiées sans point de contrôle. Si une dépendance est bloquée, préciser pourquoi la tranche choisie est réellement indépendante et ne pas changer le statut de la dépendance. Les missions parallèles éventuelles doivent avoir des fichiers et interfaces clairement isolés; une seule mission d'écriture à la fois par défaut. Découper selon BUDGET.md; ne pas démarrer une nouvelle tranche lorsqu’une limite est signalée. Une interruption de crédits ne change pas le statut d’une mission en « Validé ».

## Point d'avancement

- Les cartes intégrées et l’enchaînement des phases sont livrés. Les finales distinguent cinq issues et respectent le réglage de mouvement. L’aube suit la résolution des morts, et la relecture personnelle se termine sur l’issue publique.
- Le moteur garde les règles classiques et prévoit des profils optionnels, des compositions sauvegardées et des décisions propres aux Veillées du Val. Le Journal réunit les ateliers de rôle et de vote, les chroniques et l’historique par rôle.
- La campagne de N10 couvre 12 000 parties terminées naturellement sur le code livré, de 6 à 24 sièges, avec les durées normales ou accélérées. Les bots fournissent un comparatif reproductible pour les compositions et les stratégies.
- Avec le pilote corrigé, deux parties successives en composition standard ont atteint leur issue naturelle à six puis à 24 sur le même Paper. Les votes de meute, l’élection, le vote de jour et les pouvoirs nocturnes ont été exercés. Les deux parties ont fourni un bilan et libéré le lobby. [Recette Paper et protocole](../docs/VALIDATION.md#recette-paper-et-protocole-minecraft)
- Le JAR et le pack sont produits localement. Le candidat et les preuves automatisées sont documentés dans le rapport, ainsi que les parcours qui demandent le client officiel. [Validation et recette manuelle](../docs/VALIDATION.md)
