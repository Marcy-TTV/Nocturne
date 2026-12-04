package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.role.RoleId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Lobby exercises run against a private rules session with an entirely fictional village. */
final class NightWorkshop {
    private static final UUID ACTOR = new UUID(0, 1);
    private static final UUID WOLF = new UUID(0, 2);
    private static final UUID VICTIM = new UUID(0, 3);
    private static final List<String> NAMES = List.of("Vous", "Marceau", "Lina", "Ysée", "Aude", "Maël");

    enum Exercise {
        SEER(RoleId.SEER, "Observez une personne et lisez votre indice.", NightTurn.SEER),
        GUARD(RoleId.GUARD, "Prévenez une attaque. Un voisin a entendu la meute près de chez Lina.", NightTurn.GUARD),
        WITCH(RoleId.WITCH, "Sauvez Lina ou choisissez une personne à empoisonner.", NightTurn.WITCH);

        final RoleId role;
        final String prompt;
        final NightTurn turn;

        Exercise(RoleId role, String prompt, NightTurn turn) {
            this.role = role;
            this.prompt = prompt;
            this.turn = turn;
        }
    }

    static final class Lesson {
        private final GameSession game = new GameSession(GameRules.acceleratedDefaults(), 42);
        private final Exercise exercise;
        private boolean closed;

        Lesson(Exercise exercise) {
            this.exercise = exercise;
            for (int i = 0; i < NAMES.size(); i++) {
                UUID id = new UUID(0, i + 1);
                game.join(id, NAMES.get(i));
                game.ready(id, true);
            }
            game.start(Map.of(exercise.role, 1, RoleId.WEREWOLF, 1, RoleId.VILLAGER, 4),
                    Map.of(ACTOR, exercise.role, WOLF, RoleId.WEREWOLF));
            for (int tick = 0; game.turn() != exercise.turn && tick < 32; tick++) step();
            if (game.turn() != exercise.turn) throw new IllegalStateException("Exercice nocturne indisponible.");
        }

        List<ActionType> actions() {
            return closed ? List.of() : game.availableActions(ACTOR).stream().sorted().toList();
        }

        List<UUID> targets(ActionType action) { return game.eligibleTargets(ACTOR, action); }
        String name(UUID target) { return game.name(target); }

        boolean confirm(ActionType action, UUID target) {
            if (closed || !targets(action).contains(target)) return false;
            if (!game.submit(ACTOR, action, action.targetCount() == 0 ? List.of() : List.of(target), game.token())) return false;
            finish();
            return true;
        }

        boolean pass() {
            if (closed || !game.pass(ACTOR, game.token())) return false;
            finish();
            return true;
        }

        List<GameEvent> feedback() {
            return game.nightClues(ACTOR).stream().map(GameSession.NightClue::event).toList();
        }

        boolean linaSurvived() { return game.participants().get(VICTIM).alive(); }

        private void finish() {
            closed = true;
            // The Witch may retain a second choice. Close it to evaluate this exercise at dawn.
            if (game.turn() == exercise.turn) game.pass(ACTOR, game.token());
            for (int tick = 0; game.phase() == GamePhase.NIGHT_ACTIONS && tick < 32; tick++) step();
        }

        private void step() {
            if (game.turn() == NightTurn.PACK && game.selectedVote(WOLF) == null) {
                game.submit(WOLF, ActionType.PACK_VOTE, List.of(VICTIM), game.token());
            }
            game.tick();
        }
    }

    private final PlayerMenu.Context controller;
    private final Runnable back;

    NightWorkshop(PlayerMenu.Context controller, Runnable back) {
        this.controller = controller;
        this.back = back;
    }

    void open(Player player) {
        if (!controller.lobby()) return;
        var menu = controller.inventory(27, "Atelier de nuit");
        for (var exercise : Exercise.values()) {
            menu.button(11 + exercise.ordinal() * 2, RolePresentation.icon(exercise.role),
                    controller.messages().roleName(exercise.role), List.of(exercise.prompt),
                    click -> choose(player, new Lesson(exercise)));
        }
        menu.button(26, Material.ARROW, "Règles", List.of(), click -> back.run());
        menu.open(player);
    }

    private void choose(Player player, Lesson lesson) {
        if (!controller.lobby()) return;
        var menu = controller.inventory(27, "Atelier · Choisir un pouvoir");
        int slot = 11;
        for (ActionType action : lesson.actions()) {
            menu.button(slot, PlayerMenu.icon(action), PlayerMenu.label(action), List.of(lesson.exercise.prompt),
                    click -> targets(player, lesson, action));
            slot += 2;
        }
        menu.button(22, Material.GRAY_DYE, "Passer mon tour", List.of("Poursuivre la nuit en gardant vos pouvoirs."), click -> {
            if (controller.lobby() && lesson.pass()) result(player, lesson);
        });
        menu.button(26, Material.ARROW, "Atelier de nuit", List.of(), click -> open(player));
        menu.open(player);
    }

    private void targets(Player player, Lesson lesson, ActionType action) {
        if (!controller.lobby()) return;
        var menu = controller.inventory(27, "Atelier · " + PlayerMenu.label(action));
        var targets = lesson.targets(action);
        for (int i = 0; i < targets.size(); i++) {
            UUID target = targets.get(i);
            menu.button(10 + i, Material.NAME_TAG, lesson.name(target),
                    List.of("Sélectionner cette cible."), click -> confirm(player, lesson, action, target));
        }
        menu.button(26, Material.ARROW, "Pouvoirs", List.of(), click -> choose(player, lesson));
        menu.open(player);
    }

    private void confirm(Player player, Lesson lesson, ActionType action, UUID target) {
        if (!controller.lobby()) return;
        var menu = controller.inventory(27, "Atelier · Confirmer");
        menu.button(11, Material.LIME_DYE, "Confirmer", List.of(PlayerMenu.label(action) + " · " + lesson.name(target)),
                click -> {
                    if (controller.lobby() && lesson.confirm(action, target)) result(player, lesson);
                });
        menu.button(15, Material.ARROW, "Changer de cible", List.of(), click -> targets(player, lesson, action));
        menu.open(player);
    }

    private void result(Player player, Lesson lesson) {
        var messages = controller.messages();
        var menu = controller.inventory(27, "Atelier · Bilan de la nuit");
        var lines = new ArrayList<String>();
        for (GameEvent event : lesson.feedback()) {
            var values = new HashMap<>(event.values());
            if (values.containsKey("role")) values.put("role", messages.roleName(RoleId.valueOf(values.get("role"))));
            lines.add(PlainTextComponentSerializer.plainText().serialize(messages.text("events." + event.key(), values)));
        }
        if (lesson.exercise != Exercise.SEER) lines.add(lesson.linaSurvived() ? "Lina survit à la nuit." : "Lina manque à l’appel.");
        if (lines.isEmpty()) lines.add("Vous n’avez recueilli aucun indice cette nuit.");
        lines.add("En partie, vos choix de nuit sont privés.");
        menu.button(13, Material.WRITTEN_BOOK, "Votre exercice", lines, null);
        menu.button(22, Material.ENDER_EYE, "Recommencer", List.of(), click -> choose(player, new Lesson(lesson.exercise)));
        menu.button(26, Material.ARROW, "Atelier de nuit", List.of(), click -> open(player));
        menu.open(player);
    }
}
