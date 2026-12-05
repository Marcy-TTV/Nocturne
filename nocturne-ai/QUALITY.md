# Contrat qualité — preuves et critères d'acceptation

## Invariants à protéger

- Le serveur reste autorité sur les actions, droits, phases, cibles et résultats; aucune action critique ne repose sur la confiance dans le client.
- Le rôle, les alliances et événements privés sont visibles uniquement aux destinataires autorisés, y compris pendant les reconnexions, les cinématiques et les replays.
- Toute action interdite, tardive ou dupliquée est traitée sans effet indésirable; la partie se termine ou dispose d'une procédure de récupération explicite.
- Toute tâche, entité, effet ou modification temporaire est nettoyé à l'annulation, la fin et l'arrêt dans les limites de l'API. Les sauvegardes joueur ne sont pas détruites si la restauration échoue.
- Les accès aux objets Paper respectent les règles de thread de la version cible. Les opérations disque coûteuses ne bloquent pas inutilement le thread principal; documenter les compromis de durabilité.
- Les changements de formats préservent les données existantes ou proposent une migration vérifiée. Les secrets restent hors Git, rapports et clients.

## Preuves par changement

Pour une correction locale, utiliser les lignes pertinentes du tableau et le point de contrôle; élargir si des dépendances ou risques le justifient.

| Type de modification | Preuve minimale |
|---|---|
| Règle / bug moteur | Test de régression, invariants et cas limites |
| GUI / événement serveur | Test ciblé de logique et intégration quand disponible; recette client pour le comportement visuel |
| Cinématique / assets | Validation des ressources, transitions et nettoyage; recette visuelle/sonore réelle |
| Fichier / migration | Lecture ancienne et nouvelle, corruption, échec d'écriture, récupération |
| Performance | Scénario identique avant/après, répétitions, environnement et limites |
| Sécurité / confidentialité | Cas négatifs par permission, rôle et phase; revue des données envoyées |
| Simulation | Configuration, graine, taille, résultat et limites d'interprétation |

## Point de contrôle

Une tranche fonctionnelle livre un comportement jouable dans le code de production et un JAR compilé. Choisir les tests qui prouvent le comportement modifié et ses invariants. Rejouer les campagnes existantes sur demande ou lorsqu’une modification ou un risque concret justifie une nouvelle mesure.

1. Tests ciblés réellement exécutés, puis suites complètes du périmètre affecté au jalon de code et suites projet pour changements transversaux ou release. Une modification documentaire seule exige des contrôles documentaires adaptés, pas un build Java sans raison. Noter commandes, codes de sortie, nombre de tests, échecs et ignorés. Un code de sortie nul sans tests effectivement découverts ne valide pas une suite; un test ignoré, un timeout, une interruption ou une commande indisponible ne constituent pas une réussite; distinguer zéro test, tests filtrés et tests non exécutés. Les résultats historiques ne sont pas des preuves de la version courante; rattacher la validation au HEAD, aux modifications testées (y compris non suivies pertinentes), aux entrées, versions et commandes. Une preuve ancienne ne peut être réutilisée que si ces éléments restent compatibles; conserver le lien vers la preuve au lieu de copier le journal. Si le code ou les entrées changent pendant l’exécution, la preuve est incertaine et doit être réétablie. Un test nouvellement ajouté doit échouer pour la bonne raison sur l’ancien défaut lorsque possible; ne pas comptabiliser des assertions répétées comme des scénarios fonctionnels indépendants. Ne jamais désactiver un test pour obtenir un résultat vert.
2. Build lorsque pertinent, notamment pour tout changement de code livrable et toute release, via les commandes découvertes. Inspecter le JAR attendu, son contenu et son empreinte SHA-256 pour une livraison; noter le lien entre l’artefact et le build exécuté. Ne pas confondre un ancien artefact et le build actuel.
3. Revue du diff : absence de suppression involontaire, artefacts suivis indésirables, secrets, changement hors périmètre; `git diff --check` et `git diff --cached --check` si applicable; examiner aussi les fichiers non suivis pertinents. Ne pas confondre une sortie vide avec une revue de contenu.
4. Comparer aux critères de la mission, déclarer chaque preuve disponible et chaque preuve manquante. Consigner la preuve dans STATE pour une tranche d’implémentation, et actualiser le rapport existant si son état de validation change; pas de modification documentaire lors d’une demande de lecture seule. Revenir à un point cohérent avant la fin de session; les points de reprise intermédiaires définis dans BUDGET.md restent obligatoires. Si la session a été interrompue, l’état Git réel prime sur le journal.

## Recette de sortie publique

- Serveur cible lancé avec le JAR exact et configuration de test; version et empreinte consignées.
- Partie complète et parties successives avec clients réels et/ou bots connectés; préciser le type de client, nombre, scénarios et résultats. Tester plusieurs effectifs jusqu'à la limite réellement prise en charge.
- Vérification des menus, effets, cinématiques et pack sur client officiel, y compris refus du pack si prévu. Ne pas confondre automatisation protocolaire et validation visuelle.
- Reconnexion, téléportation refusée, panne des bots, arrêt et restauration des joueurs; preuves de l'intégrité des données.
- Mesures TPS, MSPT, mémoire, CPU et conditions de test. Définir des seuils réalistes à partir de la référence mesurée; 20 TPS stables et MSPT sous le budget nominal de 50 ms sont des cibles, pas des garanties.
- Documentation d'installation et récupération, permissions, revue sécurité, JAR et rapport final. Si un critère critique manque, statut non validé et action minimale pour le résoudre. Une recette partielle sur bots ne valide pas le rendu client. Un benchmark synthétique n’est pas une mesure TPS. Ne pas modifier les seuils après le test dans le seul but de le déclarer réussi.
