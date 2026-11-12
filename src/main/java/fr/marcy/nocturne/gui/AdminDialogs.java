package fr.marcy.nocturne.gui;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** One-use native Minecraft dialog callbacks; every mutation returns to the primary thread. */
public final class AdminDialogs {
    private AdminDialogs() {}
    private static ClickCallback.Options options() {
        return ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(2)).build();
    }
    public static void confirm(JavaPlugin plugin, Player player, String title, BooleanSupplier valid, Runnable action) {
        player.closeInventory();
        player.showDialog(Dialog.create(builder -> builder.empty()
            .base(DialogBase.builder(Component.text(title))
                .body(List.of(DialogBody.plainMessage(Component.text("Cette action modifie la session. Elle ne sera exécutée qu'après confirmation."))))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(Component.text("Confirmer")).action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player respondent) || !respondent.getUniqueId().equals(player.getUniqueId())) return;
                    Bukkit.getScheduler().runTask(plugin, () -> { if (player.isOnline() && valid.getAsBoolean()) action.run(); });
                }, options())).build(),
                ActionButton.builder(Component.text("Annuler")).build()))));
    }
    public static void number(JavaPlugin plugin, Player player, String title, int current, int minimum, int maximum,
                              BooleanSupplier valid, IntConsumer save) {
        number(plugin, player, title, current, minimum, maximum, valid, save, null);
    }
    public static void number(JavaPlugin plugin, Player player, String title, int current, int minimum, int maximum,
                              BooleanSupplier valid, IntConsumer save, Runnable cancel) {
        player.closeInventory();
        player.showDialog(Dialog.create(builder -> builder.empty()
            .base(DialogBase.builder(Component.text(title)).inputs(List.of(
                DialogInput.numberRange("value", Component.text(title), minimum, maximum)
                    .initial((float) current).step(1.0F).width(300).build())).build())
            .type(DialogType.confirmation(
                ActionButton.builder(Component.text("Enregistrer")).action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player respondent) || !respondent.getUniqueId().equals(player.getUniqueId())) return;
                    Float value = view.getFloat("value");
                    if (value == null || !Float.isFinite(value)) return;
                    int selected = Math.round(value);
                    if (selected < minimum || selected > maximum) return;
                    Bukkit.getScheduler().runTask(plugin, () -> { if (player.isOnline() && valid.getAsBoolean()) save.accept(selected); });
                }, options())).build(), cancelButton(plugin, player, valid, cancel)))));
    }
    public static void text(JavaPlugin plugin, Player player, String title, String initial, int maximum,
                            BooleanSupplier valid, Consumer<String> save, Runnable cancel) {
        player.closeInventory();
        player.showDialog(Dialog.create(builder -> builder.empty()
            .base(DialogBase.builder(Component.text(title)).inputs(List.of(
                DialogInput.text("value", Component.text(title)).initial(initial).maxLength(maximum).width(300).build())).build())
            .type(DialogType.confirmation(
                ActionButton.builder(Component.text("Valider")).action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player respondent) || !respondent.getUniqueId().equals(player.getUniqueId())) return;
                    String value = view.getText("value");
                    if (value == null) return;
                    Bukkit.getScheduler().runTask(plugin, () -> { if (player.isOnline() && valid.getAsBoolean()) save.accept(value); });
                }, options())).build(),
                cancelButton(plugin, player, valid, cancel)))));
    }
    private static ActionButton cancelButton(JavaPlugin plugin, Player player, BooleanSupplier valid, Runnable cancel) {
        var button = ActionButton.builder(Component.text("Annuler"));
        if (cancel != null) button.action(DialogAction.customClick((view, audience) -> {
            if (!(audience instanceof Player respondent) || !respondent.getUniqueId().equals(player.getUniqueId())) return;
            Bukkit.getScheduler().runTask(plugin, () -> { if (player.isOnline() && valid.getAsBoolean()) cancel.run(); });
        }, options()));
        return button.build();
    }
    public static void settings(JavaPlugin plugin, Player player, boolean publicVote, boolean reveal, boolean sounds,
                                BooleanSupplier valid, Consumer<List<Boolean>> save) {
        player.closeInventory();
        player.showDialog(Dialog.create(builder -> builder.empty()
            .base(DialogBase.builder(Component.text("Règles et présentation")).inputs(List.of(
                DialogInput.bool("public", Component.text("Votes publics")).initial(publicVote).build(),
                DialogInput.bool("reveal", Component.text("Révéler les rôles des morts")).initial(reveal).build(),
                DialogInput.bool("sounds", Component.text("Sons d'ambiance")).initial(sounds).build())).build())
            .type(DialogType.confirmation(
                ActionButton.builder(Component.text("Enregistrer")).action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player respondent) || !respondent.getUniqueId().equals(player.getUniqueId())) return;
                    Boolean a = view.getBoolean("public"), b = view.getBoolean("reveal"), c = view.getBoolean("sounds");
                    if (a == null || b == null || c == null) return;
                    Bukkit.getScheduler().runTask(plugin, () -> { if (player.isOnline() && valid.getAsBoolean()) save.accept(List.of(a,b,c)); });
                }, options())).build(), ActionButton.builder(Component.text("Annuler")).build()))));
    }
}
