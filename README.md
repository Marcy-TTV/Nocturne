<div align="center">

# NOCTURNE

**Le village s’endort. Les soupçons restent éveillés.**

Loup-Garou autonome pour Minecraft Java · Candidat correctif 1.0.1 · 6 à 24 joueurs

[Installer](docs/guides/installation.md) · [Règles et rôles](docs/guides/gameplay.md) · [Documentation](docs/README.md)

</div>

![Le conseil et le moulin à la nuit tombée, dans Minecraft Java](docs/images/conseil-nuit.png)

Dans un village médiéval, chaque visage cache une allégeance. Le jour, les habitants débattent et désignent un suspect. La nuit, la Meute chasse et les pouvoirs s’éveillent. Nocturne orchestre la partie : attribution secrète des rôles, votes, actions nocturnes, succession du Capitaine et victoire.

Tout se joue dans le **client officiel Minecraft Java**, sans mod obligatoire. Le serveur applique les règles ; aucun meneur extérieur, aucune IA générative, aucune API ni aucun service payant supplémentaire n’est nécessaire au jeu.

**Nocturne `1.0.1`** est le candidat correctif en cours de validation, sur la branche `codex/nocturne-finalisation`. Le mode **Classique V9.1** reste disponible ; le profil **Thiercelieux** ajoute les personnages et le module Village. Consultez le [suivi V10](docs/v10/implementation-status.md) pour les disponibilités et les validations restantes, et les [notes du candidat](docs/releases/1.0.1.md) pour les preuves et limites. Le statut public de la release v1.0.0 n’a pas encore été modifié ; cette branche ne change ni son tag ni ses assets.

## Une soirée au village

- **De 6 à 24 participants.** Compositions de rôles configurables, parties entre joueurs et laboratoire avec clients automatisés pour les essais.
- **Un Journal personnel.** Rôle secret, pouvoirs, vote, carnet privé et repères du village accessibles depuis la boussole ; accès conservé aux spectateurs par commande.
- **Des débats qui vivent.** Déplacement dans le village selon les réglages, chuchotements de proximité, vote public et arbitrage du Capitaine.
- **Une mise en scène sombre.** Révélation du rôle, transitions de nuit et d’aube, panoramas, annonce des morts et finale avec titres, particules et bande-son originale. Le mouvement réduit est disponible.
- **Une partie suivie jusqu’au bout.** Pause, reconnexion, bilan, chroniques et statistiques ; sauvegarde puis restitution de l’état des joueurs.
- **Une administration en jeu.** Préparation de l’arène, compositions, durées et supervision depuis les menus natifs de Minecraft.

![Le conseil de jour, au pied du moulin](docs/images/conseil-jour.png)

## Les dix rôles du mode Classique

| Rôle | Pouvoir ou objectif |
|---|---|
| Villageois | Observer, convaincre et démasquer la Meute. |
| Loup-Garou | Choisir une victime avec la Meute pendant la nuit. |
| Voyante | Découvrir en privé le rôle d’un autre habitant. |
| Sorcière | Employer ses potions de vie et de mort. |
| Salvateur | Protéger un habitant pendant la nuit. |
| Chasseur | Emporter une cible lorsqu’il meurt. |
| Cupidon | Lier deux destins amoureux. |
| Corbeau | Peser sur le prochain scrutin. |
| Loup-Garou Blanc | Trahir la Meute pour gagner seul. |
| Bouffon | Se faire condamner par le village. |

Les [règles détaillées](docs/guides/gameplay.md) décrivent les conditions de victoire et les variantes, dont les Veillées du Tribunal.

<details>
<summary>Quand le village s’endort…</summary>

![Première nuit : annonce de phase et rôle privé de la Voyante](docs/images/premiere-nuit.png)

Capture d’une partie de démonstration : le rôle affiché appartient uniquement au joueur qui reçoit ce message.

</details>

## Installer

**Minecraft Java 26.3 · Paper 26.3 build 242 · Java 25.** Aucun autre plugin requis.

1. Téléchargez le [JAR stable 1.0.0](https://github.com/Marcy-TTV/Nocturne/releases/download/v1.0.0/Nocturne-1.0.0.jar), puis copiez-le dans `plugins/` de votre serveur Paper arrêté. Une compilation locale produit `build/libs/Nocturne-1.0.0-dev.jar` ; son descripteur porte également la version **1.0.0**.
2. Démarrez Paper, puis ouvrez `/nocturne admin` avec la permission `nocturne.admin` (opérateur par défaut).
3. Préparez une arène et choisissez une composition adaptée à votre groupe. Rejoignez le lobby avec `/nocturne join`.

Le pack de ressources est embarqué dans le JAR et également produit en ZIP. Il apporte les icônes et la bande-son ; les objets vanilla restent utilisables sans pack. Consultez le [guide d’installation](docs/guides/installation.md) pour le proposer aux joueurs.

**La carte des captures n’est pas incluse.** Epic Medieval Village est une création de Lemon-Fox, avec cocofox3, Splekh, Mikki4000 et Monraelis12. Son utilisation demande une copie obtenue auprès de l’auteur et le respect de ses conditions. Nocturne propose aussi ses arènes générées. [Carte, crédits et installation](docs/v9/epic-medieval-village.md) · [Publication originale](https://www.planetminecraft.com/project/epic-medieval-village--download--3465028/).

## Compiler

Avec un **JDK 25** dans `JAVA_HOME` et un accès aux dépôts Gradle/Maven :

```sh
git clone https://github.com/Marcy-TTV/Nocturne.git
cd Nocturne
./gradlew build engineTest
```

Sous Windows, remplacez la dernière commande par :

```powershell
.\gradlew.bat build engineTest
```

Le wrapper fournit Gradle ; aucune installation globale de Gradle n’est nécessaire. Le plugin se trouve dans `build/libs/` et le pack dans `build/distributions/`.

## Autour du feu

| Commande | Usage |
|---|---|
| `/nocturne join` · `/nocturne leave` | Rejoindre ou quitter la partie. |
| `/nocturne journal` | Retrouver son Journal, y compris en spectateur. |
| `/nocturne admin` | Préparer et superviser la partie (`nocturne.admin`). |
| `/nocturne test` | Ouvrir le laboratoire ou les essais avec bots (`nocturne.admin`). |

L’alias `/lg` est disponible pour ces commandes.

La [documentation](docs/README.md) rassemble l’administration, l’architecture et les outils de test. Le [rapport V9.1](docs/v9.1/validation.md) distingue les parties testées jusqu’à 24 clients des vérifications dans le client officiel. Une soirée réunissant 24 personnes reste à valider.

---

Captures F2 du client officiel Minecraft Java 26.3, sans shaders ni pack tiers. [Origine des images et crédits](docs/images/README.md). Nocturne est un projet indépendant, non affilié à Mojang ou Microsoft.
