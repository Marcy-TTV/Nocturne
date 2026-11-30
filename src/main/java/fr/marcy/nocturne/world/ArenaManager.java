package fr.marcy.nocturne.world;

import fr.marcy.nocturne.config.ConfigService;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.function.Consumer;

/** Dedicated, bounded arena generation. Existing worlds are never regenerated. */
public final class ArenaManager implements AutoCloseable {
    public static final String WORLD_NAME = "nocturne_arena";
    private static final int BASE_Y = ArenaProtection.FLOOR;
    private static final NamespacedKey WORLD_KEY = NamespacedKey.minecraft(WORLD_NAME);
    private static final long WORLD_SEED = 0x4E4F435455524E45L;
    private final JavaPlugin plugin;
    private final ConfigService config;
    private final List<Location> spawns = new ArrayList<>();
    private BukkitTask generationTask;
    private TextDisplay title;
    private World selectedWorld;
    private boolean generating;

    public ArenaManager(JavaPlugin plugin, ConfigService config) {
        this.plugin = plugin;
        this.config = config;
        load();
    }

    private void load() {
        String worldName = config.arenas().getString("world", WORLD_NAME);
        selectedWorld = Bukkit.getWorld(worldName);
        // Loading an existing dedicated world is safe: no generator or blocks are changed.
        if (selectedWorld == null && WORLD_NAME.equals(worldName)
                && dedicatedWorldExists()) {
            try {
                WorldCreator creator = WorldCreator.ofKey(WORLD_KEY);
                if (config.arenas().getBoolean("generated", false)) creator.seed(WORLD_SEED).generator(new EmptyGenerator());
                selectedWorld = creator.createWorld();
            } catch (RuntimeException error) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Impossible de charger le village existant.", error);
            }
        }
        for (Map<?, ?> map : config.arenas().getMapList("spawns")) {
            try {
                String name = String.valueOf(map.get("world"));
                World world = Bukkit.getWorld(name);
                if (world == null) throw new IllegalArgumentException("monde absent : " + name);
                double x = coordinate(map, "x"), y = coordinate(map, "y"), z = coordinate(map, "z");
                float yaw = (float) coordinate(map, "yaw");
                if (y < world.getMinHeight() || y >= world.getMaxHeight()) throw new IllegalArgumentException("hauteur hors du monde");
                if (selectedWorld != null && !selectedWorld.equals(world)) throw new IllegalArgumentException("plusieurs mondes d’arène");
                if (spawns.size() >= 24) throw new IllegalArgumentException("24 emplacements au maximum");
                Location candidate = new Location(world, x, y, z, yaw, 0);
                for (Location existing : spawns) if (existing.distanceSquared(candidate) < 1) {
                    throw new IllegalArgumentException("emplacements superposés");
                }
                selectedWorld = world;
                spawns.add(candidate);
            } catch (IllegalArgumentException error) {
                plugin.getLogger().warning("Emplacement d’arène ignoré : " + error.getMessage());
            }
        }
        if (ready()) createTitle();
    }

    private boolean dedicatedWorldExists() {
        if (Files.exists(Bukkit.getWorldContainer().toPath().resolve(WORLD_NAME))) return true;
        return Files.exists(dimensionPath(Bukkit.getServer().getLevelDirectory()));
    }

    static Path dimensionPath(Path worldFolder) {
        return worldFolder.resolve("dimensions").resolve(WORLD_KEY.getNamespace()).resolve(WORLD_KEY.getKey());
    }

    private static double coordinate(Map<?, ?> map, String name) {
        Object value = map.get(name);
        if (!(value instanceof Number number) || !Double.isFinite(number.doubleValue())) {
            throw new IllegalArgumentException("coordonnée invalide : " + name);
        }
        double coordinate = number.doubleValue();
        if (Math.abs(coordinate) > 29_000_000) throw new IllegalArgumentException("coordonnée hors limites");
        return coordinate;
    }

    public boolean ready() { return !generating && selectedWorld != null && spawns.size() >= 6; }
    public boolean generating() { return generating; }
    public World world() { return selectedWorld; }

    public Location fallRecovery(Location to, org.bukkit.GameMode mode) {
        if (selectedWorld == null || to.getWorld() != selectedWorld
                || !WORLD_NAME.equals(selectedWorld.getName()) || !config.arenas().getBoolean("generated", false)
                || !needsFallRecovery(to.getY(), mode)) return null;
        Location destination = center();
        destination.setYaw(to.getYaw()); destination.setPitch(to.getPitch());
        return destination;
    }

    static boolean needsFallRecovery(double y, org.bukkit.GameMode mode) {
        return y < BASE_Y - 4 && (mode == org.bukkit.GameMode.ADVENTURE || mode == org.bukkit.GameMode.SURVIVAL);
    }
    public List<Location> spawns() { return spawns.stream().map(Location::clone).toList(); }
    public Location spawn(int index) {
        if (index < 0 || index >= spawns.size()) throw new IllegalArgumentException("Emplacement non configuré : " + (index + 1));
        return spawns.get(index).clone();
    }
    public Location center() {
        if (selectedWorld == null) return null;
        if (WORLD_NAME.equals(selectedWorld.getName())) return new Location(selectedWorld, 0.5, BASE_Y + 1, 0.5);
        if (spawns.isEmpty()) return selectedWorld.getSpawnLocation();
        double x = 0, y = 0, z = 0;
        for (Location spawn : spawns) { x += spawn.getX(); y += spawn.getY(); z += spawn.getZ(); }
        return new Location(selectedWorld, x / spawns.size(), y / spawns.size(), z / spawns.size());
    }
    public Location lobbySpawn() {
        if (center() != null) return center();
        return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst().getSpawnLocation();
    }

    /** Adds/replaces an indexed custom spawn from the administrator's current position. */
    public void saveSpawn(int index, Location location) {
        if (generating) throw new IllegalStateException("L’arène est en cours de génération.");
        if (index < 0 || index >= 24 || index > spawns.size()) throw new IllegalArgumentException("Les emplacements doivent être ajoutés dans l’ordre, de 1 à 24.");
        if (location.getWorld() == null || !Double.isFinite(location.getX()) || !Double.isFinite(location.getY()) || !Double.isFinite(location.getZ())) {
            throw new IllegalArgumentException("Position invalide.");
        }
        if (!spawns.isEmpty() && !spawns.getFirst().getWorld().equals(location.getWorld())) {
            throw new IllegalArgumentException("Tous les emplacements doivent être dans le même monde. Effacez les emplacements avant de changer de carte.");
        }
        for (int i = 0; i < spawns.size(); i++) {
            if (i != index && spawns.get(i).distanceSquared(location) < 1.0) {
                throw new IllegalArgumentException("Cet emplacement chevauche déjà celui d’un autre participant.");
            }
        }
        selectedWorld = location.getWorld();
        Location copy = location.clone(); copy.setPitch(0);
        if (index == spawns.size()) spawns.add(copy); else spawns.set(index, copy);
        persist();
    }
    public void addSpawn(Location location) { saveSpawn(spawns.size(), location); }
    public void clearSpawns() {
        if (generating) throw new IllegalStateException("La génération est en cours.");
        spawns.clear();
        if (title != null) { title.remove(); title = null; }
        persist();
    }

    /** Completion is called on the server thread; null means success. */
    public void generate(Consumer<String> completion) {
        if (generating) { completion.accept("Une génération est déjà en cours."); return; }
        if (Bukkit.getWorld(WORLD_NAME) != null || dedicatedWorldExists()) {
            boolean hasSpawns = !spawns.isEmpty() && selectedWorld != null;
            if (hasSpawns) {
                completion.accept("Le monde nocturne_arena existe déjà avec des emplacements valides. Il ne sera pas écrasé.");
            } else {
                completion.accept("Le monde nocturne_arena existe déjà. Vérifiez son chargement et ses emplacements avant de relancer.");
            }
            return;
        }
        generating = true;
        try {
            World arena = WorldCreator.ofKey(WORLD_KEY).seed(WORLD_SEED).generator(new EmptyGenerator()).createWorld();
            if (arena == null) throw new IllegalStateException("Création du monde refusée par le serveur.");
            arena.setSpawnLocation(0, BASE_Y + 1, 0);
            arena.setTime(6000);
            arena.setStorm(false); arena.setThundering(false);
            Queue<Placement> placements = layout();
            generationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                try {
                    for (int count = 0; count < 220 && !placements.isEmpty(); count++) {
                        Placement block = placements.remove();
                        arena.getBlockAt(block.x, block.y, block.z).setType(block.material, false);
                    }
                    if (!placements.isEmpty()) return;
                    generationTask.cancel(); generationTask = null;
                    selectedWorld = arena;
                    spawns.clear();
                    for (int i = 0; i < 24; i++) {
                        double angle = 2 * Math.PI * i / 24;
                        int x = (int) Math.round(15 * Math.cos(angle)), z = (int) Math.round(15 * Math.sin(angle));
                        float yaw = (float) Math.toDegrees(Math.atan2(x, -z));
                        spawns.add(new Location(arena, x + 0.5, BASE_Y + 1, z + 0.5, yaw, 0));
                    }
                    config.arenas().set("generated", true);
                    persist();
                    protect(arena, warning -> {
                        createTitle();
                        completion.accept(warning);
                    });
                } catch (RuntimeException error) {
                    if (generationTask != null) generationTask.cancel();
                    generationTask = null; generating = false;
                    completion.accept("La génération a échoué : " + error.getMessage());
                    plugin.getLogger().severe("Génération d’arène interrompue : " + error.getMessage());
                }
            }, 1, 1);
        } catch (RuntimeException error) {
            generating = false;
            completion.accept("Impossible de créer l’arène : " + error.getMessage());
        }
    }

    public void repairProtection(Consumer<String> completion) {
        if (generating) { completion.accept("L’arène est déjà en cours de préparation."); return; }
        if (selectedWorld == null || !WORLD_NAME.equals(selectedWorld.getName()) || !config.arenas().getBoolean("generated", false)) {
            completion.accept("Cette protection concerne le village généré par Nocturne.");
            return;
        }
        protect(selectedWorld, completion);
    }

    static boolean canPlaceBarrier(Material type) {
        return type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR;
    }

    private void protect(World arena, Consumer<String> completion) {
        generating = true;
        Queue<ArenaProtection.Cell> cells = new ArrayDeque<>(ArenaProtection.cells());
        List<String> hazards = new ArrayList<>();
        generationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            try {
                for (int count = 0; count < 220 && !cells.isEmpty(); count++) {
                    var cell = cells.remove();
                    var block = arena.getBlockAt(cell.x(), cell.y(), cell.z());
                    if (spawns.stream().anyMatch(seat -> seat.getBlockX() == cell.x() && seat.getBlockZ() == cell.z()
                            && (seat.getBlockY() == cell.y() || seat.getBlockY() + 1 == cell.y()))) {
                        hazards.add("siège en bordure ou dans un trou " + cell);
                        continue;
                    }
                    Material type = block.getType();
                    if (canPlaceBarrier(type)) block.setType(Material.BARRIER, false);
                    else if (type != Material.BARRIER && (!type.isOccluding() || isHazard(type))) hazards.add(type + " " + cell);
                    if (ArenaProtection.inside(cell.x(), cell.z())) {
                        for (int dy = 1; dy <= 2; dy++) {
                            var surface = block.getRelative(0, dy, 0);
                            Material material = surface.getType();
                            if (isHazard(material)) hazards.add(material + " " + cell.x() + "," + (cell.y() + dy) + "," + cell.z());
                        }
                    }
                }
                if (!cells.isEmpty()) return;
                arena.save();
                generationTask.cancel();
                generationTask = null;
                generating = false;
                if (!hazards.isEmpty()) plugin.getLogger().warning("Protection d’arène : zones conservées à vérifier : " + hazards);
                completion.accept(hazards.isEmpty() ? null : "Barrières installées. " + hazards.size()
                        + " zones conservées à vérifier dans le journal du serveur.");
            } catch (RuntimeException error) {
                if (generationTask != null) generationTask.cancel();
                generationTask = null;
                generating = false;
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Protection d’arène interrompue.", error);
                completion.accept("Protection interrompue. Vous pouvez la relancer.");
            }
        }, 1L, 1L);
    }

    static boolean isHazard(Material material) {
        return switch (material) {
            case WATER, LAVA, FIRE, SOUL_FIRE, MAGMA_BLOCK, CACTUS, CAMPFIRE, SOUL_CAMPFIRE,
                    POWDER_SNOW, SWEET_BERRY_BUSH, WITHER_ROSE, POINTED_DRIPSTONE -> true;
            default -> false;
        };
    }

    private Queue<Placement> layout() {
        Queue<Placement> blocks = new ArrayDeque<>();
        for (int x = -22; x <= 22; x++) for (int z = -22; z <= 22; z++) {
            int radius = x * x + z * z;
            if (!ArenaProtection.inside(x, z)) continue;
            Material floor = radius < 8 * 8 ? Material.POLISHED_ANDESITE
                    : ((x + z) % 5 == 0 ? Material.SPRUCE_PLANKS : Material.STONE_BRICKS);
            blocks.add(new Placement(x, BASE_Y - 1, z, Material.COBBLESTONE));
            blocks.add(new Placement(x, BASE_Y, z, floor));
            if (radius > 21 * 21 && Math.abs(x) > 2 && Math.abs(z) > 2) {
                blocks.add(new Placement(x, BASE_Y + 1, z, Material.COBBLESTONE_WALL));
            }
        }
        // A small ceremonial centre, original geometry with no imported structures.
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (Math.abs(x) == 2 || Math.abs(z) == 2) blocks.add(new Placement(x, BASE_Y, z, Material.CHISELED_STONE_BRICKS));
        }
        blocks.add(new Placement(0, BASE_Y, 0, Material.LODESTONE));
        for (int i = 0; i < 24; i++) {
            double angle = 2 * Math.PI * i / 24;
            int x = (int) Math.round(15 * Math.cos(angle)), z = (int) Math.round(15 * Math.sin(angle));
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                blocks.add(new Placement(x + dx, BASE_Y, z + dz, dx == 0 && dz == 0 ? Material.CHISELED_STONE_BRICKS : Material.DARK_OAK_PLANKS));
            }
            if (i % 3 == 0) {
                int lx = (int) Math.round(18 * Math.cos(angle)), lz = (int) Math.round(18 * Math.sin(angle));
                blocks.add(new Placement(lx, BASE_Y + 1, lz, Material.SPRUCE_FENCE));
                blocks.add(new Placement(lx, BASE_Y + 2, lz, Material.SPRUCE_FENCE));
                blocks.add(new Placement(lx, BASE_Y + 3, lz, Material.LANTERN));
            }
        }
        // Light forest at fixed interstitial angles; it never overlaps the 24 participant pads.
        for (int i = 0; i < 8; i++) {
            double angle = 2 * Math.PI * (i + 0.5) / 8;
            int x = (int) Math.round(20 * Math.cos(angle)), z = (int) Math.round(20 * Math.sin(angle));
            for (int y = 1; y <= 4; y++) blocks.add(new Placement(x, BASE_Y + y, z, Material.SPRUCE_LOG));
            for (int y = 3; y <= 6; y++) {
                int radius = y == 6 ? 0 : y == 5 ? 1 : 2;
                for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                    if ((dx != 0 || dz != 0 || y > 4) && Math.abs(dx) + Math.abs(dz) <= radius + 1) {
                        blocks.add(new Placement(x + dx, BASE_Y + y, z + dz, Material.SPRUCE_LEAVES));
                    }
                }
            }
        }
        return blocks;
    }

    private void persist() {
        List<Map<String, Object>> positions = new ArrayList<>();
        for (Location spawn : spawns) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("world", spawn.getWorld().getName());
            value.put("x", spawn.getX()); value.put("y", spawn.getY()); value.put("z", spawn.getZ());
            value.put("yaw", spawn.getYaw()); positions.add(value);
        }
        config.arenas().set("world", selectedWorld == null ? WORLD_NAME : selectedWorld.getName());
        config.arenas().set("spawns", positions);
        config.saveArenas();
    }

    private void createTitle() {
        // Decorations are scoped to the dedicated generated map, never a custom world.
        if (selectedWorld == null || !WORLD_NAME.equals(selectedWorld.getName()) || title != null) return;
        title = selectedWorld.spawn(new Location(selectedWorld, 0.5, BASE_Y + 4, 0.5), TextDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setBillboard(Display.Billboard.CENTER);
            entity.text(Component.text("NOCTURNE | LOUP-GAROU"));
            entity.setViewRange(0.8f);
            entity.setShadowed(true);
        });
    }

    @Override public void close() {
        if (generationTask != null) generationTask.cancel();
        generationTask = null; generating = false;
        if (title != null) { title.remove(); title = null; }
    }

    private record Placement(int x, int y, int z, Material material) { }
    private static final class EmptyGenerator extends ChunkGenerator {
        @Override public boolean shouldGenerateNoise() { return false; }
        @Override public boolean shouldGenerateSurface() { return false; }
        @Override public boolean shouldGenerateBedrock() { return false; }
        @Override public boolean shouldGenerateCaves() { return false; }
        @Override public boolean shouldGenerateDecorations() { return false; }
        @Override public boolean shouldGenerateMobs() { return false; }
        @Override public boolean shouldGenerateStructures() { return false; }
    }
}
