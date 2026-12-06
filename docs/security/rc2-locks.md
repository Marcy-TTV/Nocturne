# RC2 — verrous et interactions encore partiels

État documentaire relevé le 6 décembre 2026, sans nouvelle campagne ni activation.
Les documents RC1 cités ci-dessous sont inchangés par rapport au commit de
reconnaissance RC2 `4337dd313ac2255a9b97bc774a65794dbfb9eaf0`. Ce relevé ne
constitue pas une validation du code ajouté après cette reconnaissance.

Le bilan reste **44 obligations acquises au périmètre décrit, sept partielles et
une bloquée**, sur 52. Un résultat moteur ou un client technique ne remplace pas
la validation humaine du client officiel. Les preuves historiques sont réutilisées
uniquement pour leur portée documentée.

| Interaction | Statut conservé | Preuves déjà acquises | Condition précise restant à satisfaire |
|---|---|---|---|
| INT-018 — acquisition Servante : états et fonctions du condamné | Partiel | Infection, charme et amour non copiés ; décès unique ; abandon de la charge et succession du Capitaine dans deux configurations, sans transfert implicite. | Non-transfert de la fonction Garde Champêtre à démontrer après raccord effectif du module ; dépend d’INT-039. |
| INT-019 — acquisition Servante : états et fonctions personnels | Partiel | Infection et charme propres à la Servante conservés lors du changement de carte. | Conservation/transfert de sa fonction Garde à prouver dans le module des fonctions publiques intégré. |
| INT-021 — acquisition et ressources consommables | Partiel | Potions héritées renouvelées ; Comédien avec les seules cartes restantes, sans recréer les cartes consommées ; annonce privée. | Acquisition Gitane sans nouvelle pile non exécutable tant que les questions exactes D07 ne sont pas disponibles. |
| INT-039 — Capitaine et Garde Champêtre | Partiel | Succession Capitaine moteur, dont acquisition Servante ; 13 tests du modèle Garde isolé : nomination/révocation, événement réel, incompatibilité, décès/retrait et activation opt-in hors Classique. | Raccord du Garde et transfert Servante absents de la preuve GameSession ; module Événements exact incomplet et verrouillé. |
| INT-040 — Gitane / Spiritisme | Bloqué D07 | Aucune méthode intégrée dédiée ne prouve la carte exacte, les destinataires et l’épuisement de pile. | Obtenir et vérifier les cinq cartes exactes et leurs vingt questions, puis seulement intégrer et valider. Aucune question libre ou inventée ne remplace la source manquante. |
| INT-045 — Petite Fille | Partiel D06 | Fenêtre collective séparée de la Mère ; découverte remplaçant une seule fois la victime ; champ optique partiel ; connaissances Singe privées. | Recette humaine sur client officiel des conditions d’observation, de visibilité, de prise de risque et des audiences publiques. Simulation moteur/scène insuffisante. |
| INT-050 — reconnexions transversales | Partiel | Carte/échéance, acquisitions, potions, infection et volontés posthumes ; Comédien, Renard, Juge, Enfant, deux camps du Chien, Flûte/charmés ; jetons obsolètes et répétitions refusés aux points assertés. | Couverture R01–R36 de tous les rôles à toutes les phases encore incomplète. Les cas cités sont GameSession sans restart/crash ; la recette réseau possède une preuve séparée. |
| INT-051 — pauses, reprise et restauration | Partiel | Pause/jetons ; fenêtre obligatoire ; FX-08 (500 ticks de pause ne franchissent pas l’échéance Chevalier) ; FX-15 (maps inversées, mêmes états/audiences/résultat) ; P24B crash NIGHT_ACTIONS/PACK et 24 reconnexions vers lobby propre avec restauration inventaire, expérience, vitesse et mode. | Couverture transversale R01–R36 encore incomplète. Aucune reprise de nuit n’est revendiquée. PlayerSnapshotRecoveryTest relève de la tâche plugin, distincte d’engineTest. |

## Disponibilité des modules

| Module | Décision conservée pour RC2 | Justification documentaire |
|---|---|---|
| Petite Fille | Verrouillé | D06 autorise la conception, pas le remplacement de la recette humaine officielle. |
| Gitane / Spiritisme | Verrouillés | Les trois livrets officiels déjà consultés ne fournissent pas les vingt questions des cinq cartes ; D07 reste bloquant. |
| Garde Champêtre | Modèle isolé ; non raccordé aux parties | Treize tests ne démontrent pas l’intégration GameSession ni les acquisitions Servante. |
| Événements | Verrouillés | Cinq événements documentés ; jeu exact complet et combinaisons non couverts. Aucun déverrouillage par extrapolation. |

## Sources locales et reprise

- [Registre d’exécution](../v10/critical-interaction-execution.md), lignes 144–147, 165–166, 171, 176–177 et 180–210 : statuts et limites exactes.
- [Candidat RC1](../v10/release-candidate.md), lignes 68–72 : synthèse 44/7/1 et disponibilités.
- [État d’implémentation](../v10/implementation-status.md), lignes 15–17 et 32 : disponibilités et bilan.
- [Sources de règles](../v10/sources.md), lignes 62–95 : recherches officielles déjà réalisées, lacunes Spiritisme et périmètre Garde/Événements.
- [Décisions D06/D07](../v10/decisions.md), lignes 81–101 : dépendances conservées.

Aucune nouvelle recherche de règles, campagne fonctionnelle ni activation de
module n’a été réalisée pour ce relevé. Après les corrections RC2, réconcilier
le delta du commit final et relier uniquement les nouvelles preuves réellement
acquises. Le volet [audit sécurité](rc2-audit.md) reste distinct et incomplet :
aucune vulnérabilité exploitable n’a été confirmée dans cette exécution, ce qui
ne démontre pas l’absence de vulnérabilité.
