# Feuille de route vivante

Cette feuille guide une boucle continue. Après chaque résultat cohérent, consigner les preuves et reprendre l’amélioration qui apporte le plus aux joueurs. Une mission peut traverser plusieurs sessions. Une dépendance bloquée permet un travail indépendant. Le statut « Validé » exige les preuves de tous les critères applicables.

Statuts : À vérifier | Prêt | En cours | Bloqué | Implémenté, recette en attente | Validé. Un résultat partiel n'est pas une validation complète. Pour chaque tranche, inscrire ID, dépendances, preuve, prochaine action et limitation éventuelle.

| ID | Mission | Dépendances | Statut |
|---|---|---|---|
| N00 | Réconciliation du dépôt, instructions, baseline et reprise du travail Cloud | aucune | Validé |
| N01 | Recette Paper locale, harness reproductible, protection des données | N00 | En cours |
| N02 | Boucle classique fiable et confidentialité, parties successives | N00 | À vérifier |
| N03 | Système visuel et sonore, pack de ressources et fallback | N00, N02 pour les phases | À vérifier |
| N04 | Parcours joueur, menus, journal, tutoriel de rôle | N02, N03 pour les assets | À vérifier |
| N05 | Cinématiques et présentation des phases | N02, N03 | En cours |
| N06 | Arènes, outils de configuration, ambiance du village | N01 pour recette, N02 | En cours |
| N07 | Profondeur stratégique, compositions et modes optionnels | N02 | En cours |
| N08 | Spectateurs, replays humains et confidentialité | N02 | En cours |
| N09 | Progression cosmétique, statistiques, historique | N02, persistance validée | À vérifier |
| N10 | Simulations, stratégies de bots et équilibrage | N02, N07 | À vérifier |
| N11 | Durcissement, performances, sécurité et validation finale | continu; final après intégration | À vérifier |
| N12 | Recette de publication et livraison locale | N01–N11 selon périmètre retenu | À vérifier |

## Stratégie

Priorité du propriétaire au développement jouable. La prochaine tranche doit améliorer une partie réelle par le code de production. Les recettes ouvertes servent à vérifier les risques des changements concernés et les critères de release.

Livrer d'abord une partie classique exceptionnelle, puis élargir la rejouabilité. Si une mission est bloquée, consigner la cause et choisir une tranche réellement indépendante; ne pas répéter la même tentative sans changement des conditions. N01 peut être bloquée par les accès ou l'absence de client; continuer les tranches autonomes de N02–N11 tout en préservant les critères de recette. Ne pas empiler des modifications Paper non vérifiées sans point de contrôle. Si une dépendance est bloquée, préciser pourquoi la tranche choisie est réellement indépendante et ne pas changer le statut de la dépendance. Les missions parallèles éventuelles doivent avoir des fichiers et interfaces clairement isolés; une seule mission d'écriture à la fois par défaut. Découper selon BUDGET.md; ne pas démarrer une nouvelle tranche lorsqu’une limite est signalée. Une interruption de crédits ne change pas le statut d’une mission en « Validé ».

## Point d'avancement

L’Observatoire, ses 24 sièges et ses scènes publiques sont livrés dans le JAR. La génération, la bascule de carte et les paquets de la première nuit ont été vérifiés sur Paper. Le réglage artistique dans le client officiel reste à faire. Voir [STATE.md](STATE.md).

N00 validé sur le commit `1362688` de la branche locale `nocturne/v8-reprise`. N01 a validé le démarrage de Paper, la partie classique, le lancement à 24 bots, l’interruption sur perte du processus de bots et le redémarrage. La fin naturelle à 24 bots, les autres cas de panne sur Paper et la recette client officiel restent à vérifier. Les mesures figurent dans [VALIDATION.md](../docs/VALIDATION.md). Le point de reprise figure dans [STATE.md](STATE.md).

La présentation de l’aube suit la résolution des morts et cite les victimes annoncées. Les archives personnelles permettent aussi de rejouer les annonces publiques sous forme de scènes dans le Journal. L’affichage en client officiel reste à vérifier.
