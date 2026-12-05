# Plan d’implémentation V10

Le propriétaire a validé la révision 3 et autorisé l’implémentation complète le 5 décembre 2026. Les recommandations D01–D08 sont retenues, avec les précisions consignées dans [le suivi d’implémentation](implementation-status.md). Les archives du dossier approuvé restent conservées. Les deux profils **Classique Nocturne V9.1** et **Thiercelieux** sont maintenus. Chaque lot livre du code, un JAR et ses preuves sur la branche V10 ; aucune intégration dans `main` avant l’essai personnel du propriétaire.

## Socle et premier morceau jouable

**Lot 1 — compatibilité, résolution et trois personnages liés au verdict.** Conserver le chemin classique V9.1, mettre à l’abri ses scénarios de référence, puis introduire seulement les frontières nécessaires au premier cas concret : causes multiples, réaction posthume, retrait de capacité et règle de vote. Ajouter l’**Ancien**, l’**Idiot du Village** et le **Bouc Émissaire** dans un profil officiel explicitement sélectionné. Les pouvoirs du Chasseur, de la Sorcière et du Salvateur déjà présents fournissent les contre-exemples utiles ; pas de refonte globale anticipée.

La petite partie jouable à évaluer est une soirée entre amis où un verdict inhabituel se comprend immédiatement : la grâce de l’Idiot retire bien son vote, la mort de l’Ancien produit la perte de pouvoirs prescrite, et l’égalité fait intervenir le Bouc selon le profil. Les joueurs continuent de débattre au lieu d’apprendre un nouvel écran. Une partie techniquement terminée ne prouve pas cette compréhension.

Preuves requises : V9.1 inchangée sous son profil, interactions positives et négatives du nouveau lot, ancien menu encore fonctionnel, retour au lobby, tests de fuite de rôle, puis essai humain dans Minecraft. Les contrôles à 24 clients vérifient le câblage et les limites ; ils ne valident ni plaisir ni équilibre.

## Lots suivants

| Lot | Personnages ou mécanismes concernés | Dépendance et critère de sortie |
|---|---|---|
| 0, livré ici | Catalogue, sources, audit moteur, UX, interactions, ADR et décisions | Audit documentaire uniquement, à valider. |
| 1 | Ancien R13, Idiot R12, Bouc R14 ; compatibilité des neuf personnages existants R01–R09 | Causes, réactions et votes de base ; JAR jouable selon le paragraphe précédent. |
| 2 | Villageois-Villageois R17, Deux Sœurs R18, Trois Frères R19, Renard R20, Montreur d’Ours R21, Chevalier R23 | Ordre logique indépendant des déplacements Minecraft, modifiable uniquement par une règle explicite, et relations typées ; privé/public, délais et voisinage testés. |
| 3 | Voleur R11, Chien-Loup R29, Enfant Sauvage R28, Infect Père R25, Servante R26, Comédien R27 | Identité active distincte des capacités et du camp ; réserves de cartes, fenêtres de remplacement, invalidation des anciens choix. Arbitrages Servante/Comédien fixés avant développement. |
| 4 | Grand-Méchant-Loup R24, Ange R30, Abominable Sectaire R31, Joueur de Flûte R15, Juge Bègue R22 | Conditions de victoire concurrentes, appartenance et charme ; points de contrôle et chaîne stabilisée vérifiés. Geste du Juge soumis à accord. |
| 5 | Colosse R33, Singe Savant R34, Marionnettiste R35, Puissante Mère des Loups R36 | Livret officiel français 25 ans S14 intégré : Singe avant Voyante/meute, mort immédiate ; Mère après meute avant Sorcière, nuits 1–2 ; Colosse après Sorcière en fin de nuit. Seuls les croisements interextensions non écrits attendent convention. Causes, audiences et suppression de pouvoir prouvées. |
| 6 | Petite Fille R10, Pyromane R16, Gitane R32 ; Corbeau R08 dans son contexte officiel | Accords sur observation et détection, bâtiments logiques et Spiritisme. Les métiers/fonctions indispensables sont définis séparément. Un rôle bloqué n’est pas remplacé par un pouvoir inventé. |
| 7 | Toutes les compositions compatibles jusqu’à 24 humains | Combinaisons prioritaires, migration des anciennes compositions, intégrations Paper, rendu client, rythme des soirées et documentation. |

Les 36 identités sont toutes affectées à un lot. Un personnage n’est déclaré disponible qu’après sa règle, ses fenêtres, ses vues privées et ses scénarios exécutés. Les profils Nocturne existants, dont Tribunal et Veillées, ne sont pas combinés automatiquement aux nouvelles conventions officielles : chaque combinaison doit être autorisée et testée. Les anciennes variantes restent utilisables dans leur profil.

## Règles de travail après accord

1. Fixer les contrats du lot : règle sourcée, hypothèses acceptées, contre-exemple qui doit échouer, vue du joueur et état durable touché.
2. Réutiliser d’abord les structures et tests existants. Extraire une responsabilité lorsqu’un ajout concret l’exige ; ne pas promettre une baisse de complexité sans mesure par un outil défini.
3. Implémenter un comportement de production et sa preuve déterministe. Les mêmes intentions passent par les actions humaines et les clients techniques ; aucun comportement stratégique de bot n’est développé.
4. Exercer les menus et le cycle Paper impliqués avec le JAR exact. Observer les effets publics et privés ; les tests de moteur ne prouvent pas les paquets ni les cinématiques.
5. Mettre à jour le plan, le catalogue des disponibilités et STATE local, inspecter le diff, puis créer un commit local isolé. Une publication ou fusion demandera son autorisation propre.

Une difficulté locale ne justifie ni modification de la V9.1 ni simplification silencieuse d’un personnage. Elle devient un blocage explicite de ce personnage et de ses compositions, tandis qu’un lot indépendant peut progresser dans le périmètre accepté.

## Ce qui ne fait pas partie de cette proposition

Pas de serveur public, matchmaking, stratégies automatisées, nouvelle carte, éditeur de scénario générique, nouveau système économique, IA en jeu, refonte de l’identité sonore, contenu officiel illustré ou copié. Une reprise d’une nuit après crash n’est pas ajoutée : la restauration de joueur et le retour à un lobby propre restent le contrat actuel. Une telle reprise exigerait un projet de persistance distinct.

Les 36 cartes d’événements et les neuf variantes de Nouvelle Lune sont recensées comme une catégorie différente ; leur existence n’autorise pas à toutes les développer. Le sous-ensemble nécessaire à la Gitane et au Garde Champêtre doit être délimité et validé, en particulier Spiritisme. De même, un Pyromane fidèle implique les règles de bâtiments ; il ne devient pas un bouton d’incendie décoratif.

Les sources et limites se trouvent dans [sources.md](sources.md), les arbitrages dans [decisions.md](decisions.md), les garanties à démontrer dans [validation-plan.md](validation-plan.md).
