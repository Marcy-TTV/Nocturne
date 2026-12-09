# Variantes Nocturne — Spiritisme et événements

Ces mécaniques originales sont une adaptation vidéoludique indépendante. Elles ne reproduisent pas les vingt questions ni les 36 cartes officielles de Thiercelieux. Le moteur calcule les réponses et applique les effets sans IA générative ni service externe.

## Activation et rythme

Dans le lobby, choisir le profil **Thiercelieux**, puis activer **Variantes Nocturne** dans l’administration, ou définir `nocturne-variants: true`. Ajouter la Gitane à la composition pour jouer le Spiritisme. Le Garde Champêtre est une fonction publique distincte des rôles secrets ; les événements peuvent fonctionner sans Gitane. Le profil Classique ignore cette option. Les presets de simulation et de clients connectés acceptent le même champ YAML.

Le Journal présente les choix privés à leur destinataire et affiche publiquement le Garde et l’événement actif. Les choix expirés, répétés, effectués par un tiers ou issus d’un ancien menu sont refusés. Une pause masque les actions ; la reprise et la reconnexion conservent les ressources de la partie.

## Spiritisme et Gitane

Après le premier décès, la Gitane est appelée chaque nuit après les autres pouvoirs. Elle choisit une des quatre questions du groupe proposé, puis un Spirite vivant, y compris elle-même. Les groupes suivent l’ordre ci-dessous. Passer ou laisser expirer cette fenêtre ne consomme aucun groupe. Confirmer le Spirite engage la consultation.

À l’aube, après les décès et volontés posthumes, le moteur fige la réponse exacte **Oui/Non**. La question et le nom du Spirite sont publics ; seul le premier éliminé reçoit d’abord la réponse. Ce mort peut la transmettre via son Journal ; seul le Spirite la reçoit alors et peut la publier au Village. Chacun peut garder le silence. Une séance normale accorde au moins 30 secondes à ces deux choix. Le mort conserve son chat de spectateur : son intervention autorisée passe par cette action dédiée.

Une consultation consomme le groupe entier, même si le mort reste silencieux ou si le Spirite meurt avant l’aube. Un Spirite mort ne reçoit aucune réponse. Après cinq consultations, la pile est épuisée. Elle appartient à la partie : hériter de la Gitane, changer de carte ou se reconnecter ne recrée aucun groupe. Les effets personnels et le camp effectif du moteur déterminent les agrégats ; aucune question ne révèle directement le rôle ou l’identité d’une cible. La parité de zéro est paire.

### Catalogue des vingt questions

**lisiere**

- Au moins deux vivants appartiennent-ils à la meute ?
- Au moins trois vivants appartiennent-ils à la meute ?
- La meute compte-t-elle moins de membres vivants que morts ?
- Le nombre de membres vivants de la meute est-il pair ?

**liens**

- Un vivant est-il amoureux ?
- Deux vivants sont-ils liés l’un à l’autre ?
- Un vivant est-il charmé ?
- Au moins la moitié des vivants sont-ils charmés ?

**heritages**

- Un vivant a-t-il changé de carte depuis la distribution ?
- Un vivant est-il infecté ?
- Un vivant a-t-il perdu ses pouvoirs ?
- Un vivant appartient-il à un camp solitaire ?

**cendres**

- Un mort appartenait-il à la meute au moment de sa mort ?
- Au moins deux morts appartenaient-ils au Village ?
- Un mort était-il amoureux ?
- Un mort était-il charmé ?

**equilibres**

- Les vivants du Village sont-ils plus nombreux que les autres vivants réunis ?
- Y a-t-il plus de vivants amoureux que de vivants charmés ?
- Les vivants ayant changé de carte sont-ils plus nombreux que les vivants infectés ?
- Reste-t-il au moins deux vivants dont les pouvoirs sont désactivés ?
## Garde Champêtre et événements

Le Capitaine nomme un autre vivant pendant le débat, depuis son Journal. Le Garde ne peut annoncer son premier événement que le lendemain de sa nomination. Chaque jour, il reçoit trois cartes tirées de la réserve restante et peut en annoncer une. Seule la carte annoncée quitte la réserve ; il n’y a pas de remise. Passer laisse la journée sans événement. Une réserve vide ne bloque jamais la partie.

Après une annonce, le Capitaine peut remplacer le Garde avant le scrutin. Le remplaçant attend le lendemain et aucun second événement n’est possible ce jour-là. Le Garde ne devient pas Capitaine implicitement ; s’il acquiert cette fonction, il libère celle de Garde. La mort libère la fonction ; une déconnexion, une infection ou un changement de carte la conserve.

Un événement annoncé prend effet immédiatement et expire à l’aube suivante, après la nuit concernée. Il ne modifie pas les blocs, les inventaires permanents ou les ressources déjà consommées. Une capacité suspendue conserve sa charge ; une protection d’événement vise uniquement l’action collective de la meute et laisse les autres causes de mort actives. Les cartes liées à un rôle absent peuvent avoir un effet nul : le Garde peut choisir une autre offre ou passer. Les durées accélérées des bancs techniques utilisent des deltas réduits.

### Catalogue des 36 événements

| Événement | Effet |
|---|---|
| Veillée | Le débat gagne 30 secondes. |
| Conseil bref | Le débat perd 20 secondes, avec un minimum de 30 secondes. |
| Scrutin patient | Les scrutins du jour gagnent 25 secondes. |
| Sablier | Les scrutins du jour perdent 15 secondes, avec un minimum de 20 secondes. |
| Traque patiente | La prochaine concertation de la meute gagne 10 secondes. |
| Traque pressante | La prochaine concertation de la meute perd 10 secondes, minimum 10. |
| Alchimie patiente | La prochaine fenêtre de Sorcière gagne 10 secondes. |
| Oracles patients | La prochaine fenêtre de Voyante gagne 10 secondes. |
| Égalité citoyenne | Le Capitaine dispose d’une seule voix au verdict aujourd’hui. |
| Trêve des égalités | Une égalité au verdict ne condamne personne, même le Bouc. |
| Conseil sans arbitre | En cas d’égalité, un second scrutin remplace l’arbitrage du Capitaine. |
| Humilité | Personne ne peut voter contre soi au verdict aujourd’hui. |
| Insigne à l’abri | Le Capitaine actuel est inéligible aux verdicts du jour. |
| Messager à l’abri | Le Garde Champêtre actuel est inéligible aux verdicts du jour. |
| Ronde solidaire | Le Salvateur doit protéger une autre personne cette nuit. |
| Ronde fidèle | Le Salvateur peut reprendre sa cible de la nuit précédente. |
| Porte de l’insigne | La prochaine attaque collective ne peut viser le Capitaine actuel. |
| Porte du messager | La prochaine attaque collective ne peut viser le Garde Champêtre actuel. |
| Talisman | Une personne tirée au sort publiquement est à l’abri de la prochaine attaque collective. |
| Flacon scellé | La Sorcière conserve son poison mais ne peut l’utiliser cette nuit. |
| Grand Loup au repos | Le Grand Méchant Loup saute son attaque supplémentaire cette nuit. |
| Loup Blanc au repos | Le Loup Blanc saute son attaque solitaire cette nuit. |
| Plume légère | La marque du Corbeau apporte une voix au lieu de deux aux verdicts du jour. |
| Plume muette | La marque du Corbeau n’ajoute aucune voix aux verdicts du jour. |
| Oracle voilé | Cette nuit, la Voyante apprend seulement si sa cible appartient à la meute. |
| Miroir | Cette nuit, la Voyante peut aussi inspecter sa propre carte. |
| Soin altruiste | La Sorcière ne peut sauver qu’une autre personne cette nuit ; sa potion reste disponible. |
| Mélodie courte | Le Joueur de Flûte ne peut charmer qu’une personne cette nuit. |
| Justice unique | Le Juge garde son pouvoir mais ne peut demander un second verdict aujourd’hui. |
| Urne de brume | Les intentions de vote du verdict sont privées aujourd’hui. |
| Urne de verre | Les intentions de vote du verdict sont publiques aujourd’hui. |
| Accord du village | Une condamnation exige les bulletins d’au moins la moitié des électeurs, arrondie au supérieur. |
| Mémoire des cendres | L’esprit annonce si un membre de la meute figure parmi les morts. |
| Résonance | L’esprit annonce si une personne vivante est charmée. |
| Mue | L’esprit annonce si une personne vivante a changé de carte depuis la distribution. |
| Cloche de la lisière | L’esprit annonce s’il reste au moins deux membres vivants de la meute. |
« Accord du village » compte le nombre d’électeurs distincts soutenant le candidat, sans doubler le bulletin du Capitaine : un candidat doit atteindre la moitié des électeurs, arrondie au supérieur. Les abstentions ne valent pas un vote contre une personne. Les urnes de brume/verre changent la publicité des intentions de verdict, sans révéler les votes nocturnes. Les protections de verdict restent actives dans le tribunal et dans un éventuel second verdict du Juge.

Les informations des présages sont publiques et limitées à un booléen ; les informations de la Voyante voilée restent privées. Le statut « meute » tient compte de l’infection et des conversions. Aucune carte ne promet l’équilibrage compétitif pour toutes les compositions : les essais indépendants doivent vérifier le rythme, les choix sans effet et l’impact des protections.

## Essai humain simple

1. Sur une copie du serveur, réunir au moins six joueurs officiels. Activer les variantes, inclure une Gitane, un Loup et des Villageois. Garder les rôles privés.
2. Laisser survenir un premier décès. Élire un Capitaine et nommer un Garde pendant le débat. Vérifier qu’il ne peut pas annoncer d’événement le jour de sa nomination.
3. La nuit suivante, la Gitane choisit une question et un Spirite. À l’aube, vérifier les trois vues : un vivant tiers voit la question, le mort voit la réponse, le Spirite la reçoit après accord du mort seulement. Publier une fois, puis tester le silence lors d’une autre séance.
4. Le lendemain de la nomination, annoncer un événement, constater son effet et son libellé « variante Nocturne ». Reconnecter le Garde, tenter une seconde annonce, puis vérifier l’expiration à l’aube.
5. Revenir au lobby ; vérifier la restitution des joueurs et l’absence d’effets résiduels. Consigner JAR, composition, phase, résultat et incident sans publier les rôles secrets.

La recette technique Paper et les tests du moteur ne constituent pas une validation humaine collective. La Petite Fille conserve son [parcours humain D06 distinct](player-test.md#d06--recette-humaine-petite-fille) et son verrou de distribution ordinaire. Le [suivi de finalisation](finalization-1.0.1.md) porte les preuves et limites actuelles.
