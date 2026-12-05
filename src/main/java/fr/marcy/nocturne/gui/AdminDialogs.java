package fr.marcy.nocturne.gui;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.java.JavaPlugin;

/** Native dialogs with private, one-use callbacks revalidated on the server thread. */
public final class AdminDialogs {
    private static final String VALUE = "value";
    private static final int BUTTON_WIDTH = 110;
    private static final ClickCallback.Options OPTIONS = ClickCallback.Options.builder()
            .uses(1).lifetime(Duration.ofMinutes(2)).build();

    private AdminDialogs() {}

    public static void confirm(JavaPlugin plugin, Player player, String title, BooleanSupplier valid, Runnable action) {
        confirm(plugin, player, title, "", valid, action, null);
    }

    public static void confirm(JavaPlugin plugin, Player player, String title, String impact, BooleanSupplier valid,
                               Runnable action, Runnable cancel) {
        List<DialogBody> body = impact.isBlank() ? List.of() : List.of(DialogBody.plainMessage(Component.text(impact)));
        show(plugin, player, title, body, List.of(), "Confirmer", valid, view -> action.run(), cancel);
    }

    public static void number(JavaPlugin plugin, Player player, String title, int current, int minimum, int maximum,
                              BooleanSupplier valid, IntConsumer save) {
        number(plugin, player, title, current, minimum, maximum, valid, save, null);
    }

    public static void number(JavaPlugin plugin, Player player, String title, int current, int minimum, int maximum,
                              BooleanSupplier valid, IntConsumer save, Runnable cancel) {
        var input = DialogInput.numberRange(VALUE, Component.text("Valeur"), minimum, maximum)
                .initial((float) current).step(1.0F).width(220).build();
        show(plugin, player, title, List.of(), List.of(input), "Enregistrer", valid, view -> {
            Float value = view.getFloat(VALUE);
            if (value == null || !Float.isFinite(value)) return;
            int selected = Math.round(value);
            if (selected >= minimum && selected <= maximum) save.accept(selected);
        }, cancel);
    }

    public static void text(JavaPlugin plugin, Player player, String title, String initial, int maximum,
                            BooleanSupplier valid, Consumer<String> save, Runnable cancel) {
        var input = DialogInput.text(VALUE, Component.text("Texte")).initial(initial).maxLength(maximum)
                .width(220).build();
        show(plugin, player, title, List.of(), List.of(input), "Valider", valid, view -> {
            String value = view.getText(VALUE);
            if (value != null && value.length() <= maximum) save.accept(value);
        }, cancel);
    }

    public static void rules(JavaPlugin plugin, Player player, boolean publicVote, boolean reveal, BooleanSupplier valid,
                             BiConsumer<Boolean, Boolean> save, Runnable cancel) {
        var inputs = List.of(
                DialogInput.bool("public", Component.text("Votes publics")).initial(publicVote).build(),
                DialogInput.bool("reveal", Component.text("Révéler les rôles des morts")).initial(reveal).build());
        show(plugin, player, "Votes et révélations", List.of(), inputs, "Enregistrer", valid, view -> {
            Boolean ballots = view.getBoolean("public");
            Boolean reveals = view.getBoolean("reveal");
            if (ballots != null && reveals != null) save.accept(ballots, reveals);
        }, cancel);
    }

    private static void show(JavaPlugin plugin, Player player, String title, List<DialogBody> body,
                             List<? extends DialogInput> inputs, String acceptLabel, BooleanSupplier valid,
                             Consumer<DialogResponseView> accept, Runnable cancel) {
        player.closeInventory();
        UUID owner = player.getUniqueId();
        AtomicBoolean completed = new AtomicBoolean();
        Consumer<DialogResponseView> cancelAction = view -> { if (cancel != null) cancel.run(); };
        var no = button(plugin, owner, "Annuler", completed, valid, cancelAction);
        var yes = button(plugin, owner, acceptLabel, completed, valid, accept);
        var base = DialogBase.builder(Component.text(title)).canCloseWithEscape(true).pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE).body(body).inputs(List.copyOf(inputs)).build();
        var layout = DialogType.multiAction(List.of(no, yes)).columns(2);
        if (cancel != null) layout.exitAction(button(plugin, owner, "Retour", completed, valid, cancelAction));
        var type = layout.build();
        player.showDialog(Dialog.create(builder -> builder.empty().base(base).type(type)));
    }

    private static ActionButton button(JavaPlugin plugin, UUID owner, String label, AtomicBoolean completed,
                                       BooleanSupplier valid, Consumer<DialogResponseView> action) {
        return ActionButton.builder(Component.text(label)).width(BUTTON_WIDTH)
                .action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player respondent) || !owner.equals(respondent.getUniqueId())
                            || !plugin.isEnabled()) return;
                    try {
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            Player connected = Bukkit.getPlayer(owner);
                            if (connected == respondent && connected.isOnline() && completed.compareAndSet(false, true)
                                    && valid.getAsBoolean()) action.accept(view);
                        });
                    } catch (IllegalPluginAccessException ignored) {
                        // Paper has begun disabling this plugin.
                    }
                }, OPTIONS)).build();
    }
}
