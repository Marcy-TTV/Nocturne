# Guide de Développement — Loup-Garou Nocturne

Ce guide détaille les étapes exactes pour étendre Nocturne : ajouter un rôle, un pouvoir nocturne, une mécanique ou un test.

---

## 1. Principes d'Architecture

Nocturne repose sur une séparation stricte en deux couches :

```
┌────────────────────────────────────────────────────────┐
│             Couche Paper / Minecraft                  │
│  (NocturnePlugin, GameController, GuiMenu, Listener)   │
└──────────────────────────┬─────────────────────────────┘
                           │ Appels synchrones scheduler (1s)
                           ▼
┌────────────────────────────────────────────────────────┐
│             Moteur Pur Java (Headless)                 │
│  (GameSession, RoleRegistry, WinConditionEvaluator)    │
│  * Zéro dépendance Bukkit/Paper                       │
│  * Entièrement déterministe et reproductible (graine)   │
└────────────────────────────────────────────────────────┘
```

> **Règle d'or :** Aucun import `org.bukkit.*` ni `io.papermc.*` ne doit être introduit dans les packages du moteur (`fr.marcy.nocturne.game` hors `GameController`, `fr.marcy.nocturne.role`, `fr.marcy.nocturne.player.Participant`).

---

## 2. Comment Ajouter un Nouveau Rôle

### Étape 1 : Identifiant dans `RoleId.java`
Ajoutez la constante dans l'énumération :
```java
public enum RoleId {
    VILLAGER, WEREWOLF, SEER, WITCH, GUARD, HUNTER, CUPID, RAVEN, WHITE_WOLF, JESTER,
    NOUVEAU_ROLE; // Ajoutez ici
    
    public Camp camp() { ... }
    public boolean isWolf() { return this == WEREWOLF || this == WHITE_WOLF; }
}
```

### Étape 2 : Déclaration dans `RoleRegistry.java`
Déclarez les métadonnées officielles (nom français, camp, icône de secours vanilla, description par défaut, unicité) :
```java
register(new Role(RoleId.NOUVEAU_ROLE, "Nouveau Rôle", Camp.VILLAGE, "EMERALD",
        "Description claire et concise de son pouvoir.", true));
```

### Étape 3 : Présentation et icône dans `RolePresentation.java`
Définissez le matériau vanilla de repli :
```java
public static Material icon(RoleId role) {
    return switch (role) {
        ...
        case NOUVEAU_ROLE -> Material.EMERALD;
    };
}
```

### Étape 4 : Textes et messages dans `src/main/resources/messages_fr.yml`
Ajoutez les entrées correspondantes dans la section `roles:` :
```yaml
roles:
  NOUVEAU_ROLE:
    name: "Nouveau Rôle"
    description: "Description concise affichée dans le Journal de Nocturne."
```

### Étape 5 : Intégration aux présélections dans `RoleAssignmentService.java`
Ajoutez votre rôle dans la méthode `preset(int count)` si vous souhaitez qu'il apparaisse dans les paliers standards (ex: 12, 16, 20 ou 24 joueurs).

---

## 3. Comment Ajouter un Pouvoir Nocturne

### Étape 1 : Type d'action dans `ActionType.java`
Ajoutez la valeur dans `ActionType` :
```java
public enum ActionType {
    VOTE, PACK_VOTE, CUPID, PROTECT, INSPECT, WHITE_KILL, HEAL, POISON, RAVEN, SHOOT, SUCCESSOR,
    NOUVEAU_POUVOIR;
}
```

### Étape 2 : Tour de nuit dans `NightTurn.java`
Si le pouvoir s'exécute la nuit lors d'un tour dédié, ajoutez-le dans `NightTurn` :
```java
public enum NightTurn {
    CUPID, GUARD, SEER, PACK, WHITE_WOLF, WITCH, RAVEN,
    NOUVEAU_TOUR;
}
```

### Étape 3 : Orchestration dans `GameSession.java`
1. Enregistrez le handler dans le constructeur :
   ```java
   handlers.put(ActionType.NOUVEAU_POUVOIR, this::nouveauPouvoir);
   ```
2. Définissez les actions disponibles pour l'acteur dans `availableActions(UUID actor)` :
   ```java
   case NOUVEAU_TOUR -> p.role() == RoleId.NOUVEAU_ROLE ? Set.of(ActionType.NOUVEAU_POUVOIR) : Set.of();
   ```
3. Définissez les cibles admissibles dans `eligibleTargets(UUID actor, ActionType action)` :
   ```java
   case NOUVEAU_POUVOIR -> !target.equals(actor); // exemple
   ```
4. Implémentez la méthode d'action :
   ```java
   private boolean nouveauPouvoir(UUID actor, List<UUID> targets) {
       // Validation et enregistrement de l'intention
       individualDone(actor);
       return true;
   }
   ```

### Étape 4 : Résolution à l'aube dans `NightActionResolver.java`
Si le pouvoir a un impact mortel ou protecteur résolu à l'aube :
1. Ajoutez le champ dans le record `NightActionResolver.Intentions`.
2. Appliquez les règles d'immunité, protection ou simultanéité dans `resolve()`.

### Étape 5 : Bouton et icône dans `PlayerMenu.java`
Ajoutez le libellé et l'icône pour l'interface du Journal :
```java
static String label(ActionType action) {
    return switch (action) {
        ...
        case NOUVEAU_POUVOIR -> "Nom de l'action";
    };
}
static Material icon(ActionType action) {
    return switch (action) {
        ...
        case NOUVEAU_POUVOIR -> Material.AMETHYST_SHARD;
    };
}
```

---

## 4. Comment Ajouter une Condition de Victoire

Les conditions de victoire sont centralisées dans `WinConditionEvaluator.java`.
L'ordre d'évaluation respecte les priorités suivantes :
1. **Extinction totale :** `alive.isEmpty()` → Égalité (`DRAW`).
2. **Victoire des Amoureux :** Deux survivants liés de camps opposés (`LOVERS`).
3. **Cas particulier Meute liée :** Loup Blanc et Loup normal amoureux restants → Égalité (`DRAW`).
4. **Victoire solitaire du Loup Blanc :** Seul survivant de la partie (`WHITE_WOLF`).
5. **Victoire du Village :** Plus aucun loup vivant (`wolves == 0`) et au moins un villageois en vie (`VILLAGE`).
6. **Victoire de la Meute :** Parité atteinte sans Loup Blanc vivant (`wolves >= village`) (`WOLVES`).

---

## 5. Workflow de Test et Validation

Avant de soumettre une modification :

1. **Tests du moteur pur (rapide, sans dépendance Paper) :**
   ```powershell
   .\gradlew.bat engineTest
   ```
2. **Suite complète de tests :**
   ```powershell
   .\gradlew.bat test
   ```
3. **Construction du JAR :**
   ```powershell
   .\gradlew.bat build
   ```
4. **Scénarios de simulation :**
   Vous pouvez ajouter des tests de simulation déterministes dans `ScenarioCatalogue.java` pour tester l'intégralité d'un cycle jour/nuit sans lancer de client Minecraft.
