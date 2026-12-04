package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.GameSession.ChronicleEntry;
import fr.marcy.nocturne.presentation.MessageService;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** A visual sequence of the public notices preserved by a completed match. */
final class ChronicleReplay {
    private static final int TIMELINE_WIDTH = 9;
    private static final int FIRST_TIMELINE_SLOT = 27;
    private static final int CHECK_TICKS = 5;
    static final int SCENE_TICKS = 60;

    private final GuiMenu menu;
    private final MessageService messages;
    private final Player viewer;
    private final Timeline timeline;
    private final BooleanSupplier current;
    private final Runnable back;
    private BukkitTask playback;

    static void open(PlayerMenu.Context controller, Player viewer, List<ChronicleEntry> history,
                     BooleanSupplier current, Runnable back) {
        var timeline = new Timeline(history);
        if (timeline.size() == 0) return;
        var replay = new ChronicleReplay(controller, viewer, timeline, current, back);
        replay.render();
        replay.menu.open(viewer);
    }

    private ChronicleReplay(PlayerMenu.Context controller, Player viewer, Timeline timeline,
                            BooleanSupplier current, Runnable back) {
        this.viewer = viewer;
        this.timeline = timeline;
        this.current = current;
        this.back = back;
        menu = controller.inventory(45, "Relecture des annonces");
        messages = controller.messages();
    }

    private void render() {
        var entry = timeline.entry();
        var scene = sceneFor(entry);
        for (int slot : new int[]{3, 4, 5, 11, 15, 21, 22, 23}) {
            menu.button(slot, scene.glass(), "", List.of(), null);
        }
        menu.button(12, scene.left(), "", List.of(), null);
        menu.button(14, scene.right(), "", List.of(), null);
        String caption = PlainTextComponentSerializer.plainText().serialize(messages.text(entry.key(), entry.values()));
        menu.button(13, scene.icon(), scene.title(), List.of(caption, "Cycle " + entry.night()), null);

        int first = timeline.index() / TIMELINE_WIDTH * TIMELINE_WIDTH;
        for (int offset = 0; offset < TIMELINE_WIDTH; offset++) {
            int index = first + offset;
            int slot = FIRST_TIMELINE_SLOT + offset;
            if (index >= timeline.size()) {
                menu.clear(slot);
                continue;
            }
            var marker = timeline.entry(index);
            var markerScene = sceneFor(marker);
            boolean selected = index == timeline.index();
            menu.button(slot, selected ? Material.AMETHYST_SHARD : markerScene.icon(), markerScene.title(),
                    List.of((selected ? "Scène affichée · " : "Afficher · ") + (index + 1) + " / " + timeline.size(),
                            "Cycle " + marker.night()), click -> seek(index));
        }
        menu.button(36, Material.ARROW, "Chronique archivée", List.of(), click -> {
            pause();
            back.run();
        });
        menu.button(37, Material.CLOCK, (timeline.index() + 1) + " / " + timeline.size(),
                List.of("Reconstitution des annonces publiques."), null);
        if (timeline.index() > 0) {
            menu.button(38, Material.SPECTRAL_ARROW, "Annonce précédente", List.of(), click -> seek(timeline.index() - 1));
        } else menu.clear(38);
        if (timeline.size() > 1) {
            menu.button(40, playback == null ? Material.LIME_DYE : Material.YELLOW_DYE,
                    playback != null ? "Pause" : timeline.hasNext() ? "Lecture" : "Rejouer",
                    List.of("Une annonce toutes les trois secondes."), click -> toggle());
        }
        if (timeline.hasNext()) {
            menu.button(42, Material.ARROW, "Annonce suivante", List.of(), click -> seek(timeline.index() + 1));
        } else menu.clear(42);
        menu.button(44, Material.BARRIER, "Fermer", List.of(), click -> {
            pause();
            viewer.closeInventory();
        });
    }

    private void toggle() {
        if (!current.getAsBoolean()) return;
        if (playback != null) pause();
        else {
            if (!timeline.hasNext()) timeline.seek(0);
            playback = Bukkit.getScheduler().runTaskTimer(JavaPlugin.getProvidingPlugin(ChronicleReplay.class),
                    this::tick, CHECK_TICKS, CHECK_TICKS);
        }
        render();
    }

    private void tick() {
        if (!viewer.isOnline() || viewer.getOpenInventory().getTopInventory() != menu.getInventory()) {
            pause();
            return;
        }
        if (!current.getAsBoolean()) {
            pause();
            viewer.closeInventory();
            return;
        }
        if (!timeline.advance(CHECK_TICKS)) return;
        if (!timeline.hasNext()) pause();
        render();
    }

    private void seek(int index) {
        if (!current.getAsBoolean()) return;
        timeline.seek(index);
        if (!timeline.hasNext()) pause();
        render();
    }

    private void pause() {
        if (playback == null) return;
        playback.cancel();
        playback = null;
    }

    private record Scene(String title, Material icon, Material glass, Material left, Material right) {}

    private static final Scene DEATH = new Scene("Décès annoncé", Material.SOUL_LANTERN,
            Material.CYAN_STAINED_GLASS_PANE, Material.IRON_BARS, Material.SOUL_CAMPFIRE);
    private static final Scene CAPTAIN = new Scene("Élection du Capitaine", Material.BELL,
            Material.YELLOW_STAINED_GLASS_PANE, Material.OAK_FENCE, Material.LANTERN);
    private static final Scene RAVEN = new Scene("Présage du Corbeau", Material.FEATHER,
            Material.PURPLE_STAINED_GLASS_PANE, Material.BLACKSTONE, Material.AMETHYST_CLUSTER);
    private static final Scene TRIBUNAL = new Scene("Tribunal", Material.LECTERN,
            Material.ORANGE_STAINED_GLASS_PANE, Material.IRON_BARS, Material.BELL);
    private static final Scene VOTE = new Scene("Clôture du scrutin", Material.WRITABLE_BOOK,
            Material.RED_STAINED_GLASS_PANE, Material.PAPER, Material.LECTERN);
    private static final Scene COUNCIL = new Scene("Annonce du conseil", Material.LANTERN,
            Material.YELLOW_STAINED_GLASS_PANE, Material.CHISELED_TUFF, Material.CANDLE);
    private static final Scene OUTCOME = new Scene("Victoire individuelle", Material.FIREWORK_STAR,
            Material.MAGENTA_STAINED_GLASS_PANE, Material.AMETHYST_CLUSTER, Material.CANDLE);
    private static final Scene VILLAGE = new Scene("Résultat final", Material.LANTERN,
            Material.YELLOW_STAINED_GLASS_PANE, Material.CANDLE, Material.BELL);
    private static final Scene WOLVES = new Scene("Résultat final", Material.REDSTONE,
            Material.RED_STAINED_GLASS_PANE, Material.BLACKSTONE, Material.NETHER_BRICKS);
    private static final Scene WHITE_WOLF = new Scene("Résultat final", Material.PACKED_ICE,
            Material.LIGHT_BLUE_STAINED_GLASS_PANE, Material.SNOW_BLOCK, Material.ICE);
    private static final Scene LOVERS = new Scene("Résultat final", Material.PINK_TULIP,
            Material.MAGENTA_STAINED_GLASS_PANE, Material.PEONY, Material.ALLIUM);
    private static final Scene DRAW = new Scene("Résultat final", Material.CLOCK,
            Material.GRAY_STAINED_GLASS_PANE, Material.STONE, Material.COBBLESTONE);

    private static Scene sceneFor(ChronicleEntry entry) {
        return switch (entry.key()) {
            case "death.announced" -> DEATH;
            case "events.mayor" -> CAPTAIN;
            case "events.raven" -> RAVEN;
            case "events.tribunal-open", "events.tribunal-finalists" -> TRIBUNAL;
            case "chronicle.vote-result" -> VOTE;
            case "events.individual" -> OUTCOME;
            case "end.village" -> VILLAGE;
            case "end.wolves" -> WOLVES;
            case "end.white-wolf" -> WHITE_WOLF;
            case "end.lovers" -> LOVERS;
            case "end.draw" -> DRAW;
            default -> COUNCIL;
        };
    }

    static final class Timeline {
        private final List<ChronicleEntry> entries;
        private int index;
        private int elapsed;

        Timeline(List<ChronicleEntry> history) {
            entries = history.stream()
                    .map(entry -> ChronicleEntry.visible(entry.night(), entry.key(), entry.values()))
                    .filter(Objects::nonNull)
                    .toList();
        }

        int index() { return index; }
        int size() { return entries.size(); }
        ChronicleEntry entry() { return entry(index); }
        ChronicleEntry entry(int position) { return entries.get(position); }
        boolean hasNext() { return index + 1 < size(); }

        void seek(int position) {
            index = Math.clamp(position, 0, Math.max(0, size() - 1));
            elapsed = 0;
        }

        boolean advance(int ticks) {
            if (!hasNext()) return false;
            elapsed += ticks;
            if (elapsed < SCENE_TICKS) return false;
            seek(index + 1);
            return true;
        }
    }
}
