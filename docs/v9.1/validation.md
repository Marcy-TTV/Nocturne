# Validation Nocturne V9.1

Le JAR est livré dans build/distributions/Nocturne-V9.1.jar. Son SHA-256 est
432262a665207f52b51abf326f810c4cb3feaec2d6a127d1d1b055814235a420.
Gradle a produit les mêmes octets dans build/libs/Nocturne-1.0.0-dev.jar, le chemin utilisé par les lanceurs.
Le pack embarqué et le ZIP de distribution ont le même SHA-1
f252b25daf9d35d2ca2234189a87299876f67d64, identique au pack V9.
La branche V9 reste au commit 063c813.

| Vérification | Exécution et observation |
|---|---|
| Régression Java | gradlew.bat --offline --no-daemon --console=plain build engineTest --rerun-tasks, code 0 sous JBR 25.0.4.1 et Gradle 9.8.2. 240 tests, plus 157 exécutions du sous-ensemble moteur, zéro échec, erreur ou test ignoré. |
| Régression Node | node --test tools/connected-bots/client.test.cjs, 10 tests réussis, zéro échec ou ignoré. |
| Partie classique à 6 | Paper 26.3 build 242, six clients automatisés et un observateur. Victoire de la Meute en trois nuits. L’observateur a reçu un seul conteneur, le Bilan, 1,60 s après l’annonce, puis a retrouvé le lobby. |
| Partie classique à 24 | Même Paper, 24 clients automatisés et un observateur. Victoire du Village en onze nuits. 28 votes de meute, 22 votes d’élection du Capitaine, tir posthume et deux successions acceptés. Le Bilan s’est ouvert immédiatement en mouvement réduit, puis retour au lobby. |
| Tribunal et tactiques nocturnes à 24 | Victoire du Village en neuf nuits. Pause et reprise, nominations, défense, vote final, départage, sursis et défi du Corbeau exercés. Les choix de sursis et de défi ont été demandés par le banc puis exécutés par les clients. |
| Pouvoirs et rôles | L’ensemble des recettes à 24 a enregistré des actions acceptées pour Cupidon, la Voyante, le Salvateur, la Meute, la Sorcière avec ses deux potions, le Loup Blanc, le Corbeau et le Chasseur. Le Villageois participe au vote. Le Bouffon n’a pas de pouvoir ciblé. |
| Reconnexion | Refus de téléportation injecté par le banc. Le joueur vivant est resté déconnecté dans le moteur pendant le refus, puis a récupéré le même siège au nouvel essai. Le test a également vérifié l’arrêt administratif et le retour au lobby. |
| Spectateur et pack | Sur les trois bancs, le spectateur sans action a reçu zéro dialogue privé et aucun conteneur en dehors des bilans attendus. Les clients de protocole ont refusé le pack facultatif. Le téléchargement local du ZIP et les signaux audio de repli ont été observés. |
| Raccourcis Majuscule | Clics gauche et droit en protocole dans Composition, +5 et −5 constatés. Curseurs natifs ouverts depuis Règles et Durées. Enregistrement et annulation vérifiés, ainsi que le rejet d’un enregistrement après retrait de la permission opérateur. |
| Supervision et confidentialité | Dans une partie réelle à un joueur et onze bots, le joueur hôte et l’administrateur externe n’ont reçu ni rôles, ni décisions, ni secondes nocturnes dans la supervision. Le compte sans permission n’a reçu aucun menu de test. Dans le laboratoire interactif, les deux vues ont masqué les rôles, décisions et journal de la simulation. Seul le participant avait accès à son Journal personnel. |
| Navigation et confirmation | La boussole a ouvert le Journal de la Voyante. Accès direct aux cibles, annulation, nouveau choix et confirmation native exercés. Le résultat privé est arrivé au seul destinataire. Le spectateur a ouvert son Journal public sans recevoir de carte de rôle ni de dialogue. |
| Instance Windows | Lancer-Nocturne-V9.1.bat a chargé Nocturne 9.1.0 et le village approuvé sur 127.0.0.1:25598. Lancer-Nocturne-V9.1-Test.bat a démarré Paper et son worker sur le port isolé 25604 pour cette recette, puis s’est arrêté avec le code 0. Son instance habituelle est sur 127.0.0.1:25599. |

La recompilation et les suites Java et Node ont été exécutées à la reprise. Les trois parties et le scénario de reconnexion proviennent des journaux du précédent agent. Leurs en-têtes contiennent le SHA-256 du JAR recompilé. Paper et les clients y ont terminé avec le code 0. Les traces se trouvent dans build/paper-v91/acceptance, build/paper-v91/variants et build/paper-v91/reconnect, dans les fichiers result-432262A6.log. Les scénarios Paper utilisent des chronos accélérés, des graines fixes et des clients de protocole sans rendu. Après le démarrage, les deux parties à 24 ont atteint 20 TPS. À la fin de la variante, le banc a relevé 1,53 ms par tick en moyenne, 423 Mio de tas utilisé et 20,5 % de CPU rapporté à un cœur.

Les contrôles des raccourcis, du Journal et de la confidentialité ont été exécutés à la reprise via node build/paper-v91/verify-ux.cjs. Le journal Paper du passage complet figure dans build/paper-v91/ux-wire-Ni8BsL/paper-output.log. Les échecs initiaux du banc concernaient sa configuration et son encodage des réponses de dialogue. Le passage complet réutilise le même JAR et attribue explicitement la Voyante au profil fictif du joueur.

La capture F2 de l’administration dans l’instance de test figure dans %LOCALAPPDATA%/Nocturne-V91-Test/recette. La galerie des comparaisons reste dans le dossier de prévisualisation. La vérification visuelle de tous les écrans de production, des gestes humains pendant les fenêtres urgentes et de l’écoute reste à faire dans le client officiel. Les compteurs d’actions confirment les parcours réellement exécutés par les clients de protocole et leurs conséquences sur Paper.

Pour l’essai personnel en Minecraft Java 26.3, rejoindre 127.0.0.1:25599 et ouvrir /nocturne test avec le profil opérateur. Le Journal s’ouvre avec la boussole ou /nocturne journal en spectateur. L’instance authentifiée répond sur 127.0.0.1:25598. La console du lanceur accepte op VOTRE_PSEUDO et stop.
