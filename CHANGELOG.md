# Journal des changements

## 1.0.0-dev — développement initial

Création originale de Nocturne dans un dépôt initialement vide : moteur de partie séparé de Paper, dix rôles, intentions nocturnes, votes, résolution des décès, victoires et interfaces Minecraft. Ajout de la génération d’arène dédiée, des réglages YAML, des messages français, de Dialogs d’administration natifs et de tests de règles. Un pack original de douze icônes et son générateur reproductible sont livrés en complément facultatif. Ajout d’une copie persistante des états joueurs avant remplacement d’inventaire, d’un audit privé des tirages et de l’attribution idempotente des victoires individuelles.

Validation du moteur : 72 tests réussis, dont 33 scénarios de session. La compilation complète reste bloquée par la résolution réseau de Paper ; aucun JAR ou test serveur réel n’est annoncé.

Le statut exact de la compilation, des tests et de la validation sur serveur est consigné dans [VALIDATION.md](docs/VALIDATION.md). Cette entrée décrit le périmètre du développement ; elle ne constitue ni une publication stable ni une déclaration de validation en production.

Les inspirations de gameplay de Léo Melki et Shytoos sont créditées dans le README. Aucun code Java ni asset de leur projet n'est réutilisé.
