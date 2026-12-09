# Banc protocolaire Paper 1.0.1

Le banc isole Paper 26.3 build 242 sur le port loopback 25661 et démarre huit clients protocolaires contrôlés. Il n’utilise pas de comptes Minecraft et ne valide pas le rendu visuel du client officiel ni une partie collective humaine.

Depuis la racine du dépôt, en PowerShell avec Java 25 :

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools/qa-1.0.1/prepare.ps1 -Recompile
$env:NOCTURNE_QA_SHA = '89399DA07E4A9619000BB9B4876A7067350C00C274B75113B0C1F9542A4B5CA3'
node tools/qa-1.0.1/run.cjs
```

Le mode par défaut couvre Gitane, Spiritisme, nomination du Garde, menu événementiel, clics réseau et expiration. Pour ne lancer que la recette technique D06 :

```powershell
$env:NOCTURNE_QA_MODE = 'd06'
node tools/qa-1.0.1/run.cjs
```

Le dossier de test préexistant est préservé par `prepare.ps1`; `-Recompile` ne recopie pas les mondes et recompilation seulement la sonde. Le runner refuse un JAR dont l’empreinte n’est pas celle explicitement configurée. Les journaux datés et résultats JSON sont écrits dans `build/qa-1.0.1/` (données locales ignorées par Git). Le script D06 envoie le statut Minecraft `SWAP_ITEM_WITH_OFFHAND` de la version protocolaire 26.3, et non `RELEASE_USE_ITEM`.
