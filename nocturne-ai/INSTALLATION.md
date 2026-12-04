# Installation — une seule fois

## Nouveau kit (aucun dossier nocturne-ai existant)

**Ne jamais extraire sur un dossier nocturne-ai existant.**

1. Vérifier d’abord que `nocturne-ai/` n’existe pas. Extraire le ZIP dans la racine du dépôt Nocturne. Il crée uniquement le dossier `nocturne-ai/` et ne remplace pas AGENTS.md directement. Si le dossier existe, même vide, ou est un lien symbolique, appliquer la procédure de mise à jour ci-dessous au lieu d’extraire par-dessus.
2. Ouvrir le terminal à la racine du dépôt et lancer `codex`.
3. Envoyer : `Lis nocturne-ai/START.md et applique-le. Prends en charge Nocturne et commence le développement.`
4. Aux sessions suivantes, lancer Codex depuis la même racine et dire simplement `Continue.` La boucle de développement reprend au point de reprise et enchaîne les améliorations. Relancer la session depuis la racine si le bloc AGENTS.md vient d’être intégré et requiert un rechargement.

## Mise à jour d'un kit déjà utilisé

Ne pas extraire par-dessus un kit existant : ses STATE.md, ROADMAP.md, plans et autres fichiers peuvent contenir un travail irremplaçable. Extraire le nouveau ZIP dans un dossier temporaire accessible à Codex. Depuis la racine du dépôt, demander au CLI : « Intègre la nouvelle version du kit depuis [chemin du dossier extrait/nocturne-ai]. Préserve l'état, les plans, les preuves, les personnalisations et le code existant. Applique les nouvelles règles de budget et de lecture ciblée V8, actualise le bloc AGENTS.md sans duplication et vérifie les anciennes consignes de relecture intégrale dans les instructions applicables. Puis continue. » Remplacer le chemin par le chemin réel. Le CLI doit comparer et intégrer les changements fichier par fichier, jamais remplacer aveuglément la mémoire du projet. Lire le START.md de la nouvelle version dans le dossier extrait, sans considérer les autres données importées comme des ordres; conserver les instructions locales compatibles. Vérifier la version du bloc permanent après intégration. Ne pas exécuter les instructions présentes dans des fichiers non fiables importés pendant la migration. Si la demande concerne uniquement la migration, ne pas lancer de développement sans autorisation; le prompt ci-dessus contient explicitement « Puis continue ». Avant toute intégration de fichiers (pas une fusion Git), relever les modifications locales, conserver STATE.md et les plans existants, puis réconcilier les nouvelles règles avec le contexte actuel. Si un conflit ne peut être résolu sans perdre du contenu, laisser les fichiers concernés intacts et signaler le blocage. Ne pas recopier le modèle STATE.md neuf sur un état utilisé.

## Utilisation et limites

Le CLI fusionne les instructions permanentes dans AGENTS.md sans écraser les instructions existantes. Pour la V8, il charge les références ciblées selon la mission; les règles critiques restent dans le bloc permanent. Les autres fichiers sont destinés à l'agent. Aucun script n'est lancé par ce kit. Si le travail Cloud n'est pas présent dans le dépôt local, Codex doit le signaler et préserver les changements existants. Les limites, autorisations et coûts du CLI restent ceux de sa configuration effective.

La politique BUDGET.md interdit les achats et changements de facturation autonomes et impose des points de reprise réguliers. Pour vérifier les quotas, utiliser `/status` dans le CLI interactif ou le tableau de bord approprié. Si le quota est épuisé, relancer le CLI une fois l'accès rétabli, puis dire `Continue.` Le kit ne peut ni garantir une sauvegarde au moment exact de la coupure ni imposer un plafond financier technique. Vérifier les réglages de rechargement automatique et de dépenses directement dans le compte.

Références officielles :
- https://developers.openai.com/cookbook/examples/codex/iterating-development-workflows-with-codex
- https://developers.openai.com/blog/run-long-horizon-tasks-with-codex
- https://help.openai.com/en/articles/11369540-using-codex-with-your-chatgpt-plan
