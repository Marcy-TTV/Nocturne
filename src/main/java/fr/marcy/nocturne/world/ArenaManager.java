package fr.marcy.nocturne.world;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.presentation.VillagePanorama.Shot;
import fr.marcy.nocturne.presentation.VillagePanorama.View;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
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
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Dedicated, bounded arena generation. Existing worlds are never regenerated. */
public final class ArenaManager implements AutoCloseable {
    public static final String WORLD_NAME = "nocturne_arena";
    public static final String OBSERVATORY_NAME = "nocturne_observatoire";
    public static final String VILLAGE_NAME = "nocturne_val_de_la_lune";
    public static final String FORTIFIED_VILLAGE_NAME = "nocturne_val_fortifie";
    public static final String EPIC_VILLAGE_NAME = EpicVillageLayout.WORLD_NAME;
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
        try {
            selectedWorld = loadWorld(worldName, config.arenas().getBoolean("generated"));
            if (EpicVillageLayout.WORLD_NAME.equals(worldName)) {
                if (selectedWorld == null) throw new IllegalStateException("Copie Paper d’Epic Medieval Village absente.");
                spawns.addAll(importedSpawns(selectedWorld));
                return;
            }
        } catch (RuntimeException error) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Impossible de charger le village existant.", error);
            if (EpicVillageLayout.WORLD_NAME.equals(worldName)) return;
        }
        for (Map<?, ?> map : config.arenas().getMapList("spawns")) {
            try {
                Location candidate = readSpawn(map, selectedWorld, spawns);
                selectedWorld = candidate.getWorld();
                spawns.add(candidate);
            } catch (IllegalArgumentException error) {
                plugin.getLogger().warning("Emplacement d’arène ignoré : " + error.getMessage());
            }
        }
        if (ready()) createTitle();
    }

    private static Location readSpawn(Map<?, ?> map, World expected, List<Location> positions) {
        String name = String.valueOf(map.get("world"));
        World world = Bukkit.getWorld(name);
        if (world == null) throw new IllegalArgumentException("monde absent : " + name);
        if (expected != null && !expected.equals(world)) throw new IllegalArgumentException("plusieurs mondes d’arène");
        if (positions.size() >= ObservatoryLayout.SEATS) throw new IllegalArgumentException("24 emplacements au maximum");
        double x = coordinate(map, "x"), y = coordinate(map, "y"), z = coordinate(map, "z");
        if (y < world.getMinHeight() || y >= world.getMaxHeight()) throw new IllegalArgumentException("hauteur hors du monde");
        var candidate = new Location(world, x, y, z, (float) coordinate(map, "yaw"), 0);
        if (positions.stream().anyMatch(existing -> existing.distanceSquared(candidate) < 1)) {
            throw new IllegalArgumentException("emplacements superposés");
        }
        return candidate;
    }

    private static World loadWorld(String name, boolean generated) {
        World world = Bukkit.getWorld(name);
        if (world != null || !dedicatedName(name) || !dedicatedWorldExists(name)) return world;
        var creator = WorldCreator.ofKey(NamespacedKey.minecraft(name));
        if (generated && !EpicVillageLayout.WORLD_NAME.equals(name)) creator.seed(WORLD_SEED).generator(new EmptyGenerator());
        return creator.createWorld();
    }

    private static boolean dedicatedName(String name) {
        return WORLD_NAME.equals(name) || OBSERVATORY_NAME.equals(name) || isVillageWorld(name)
                || EpicVillageLayout.WORLD_NAME.equals(name);
    }

    private static boolean dedicatedWorldExists(String name) {
        if (Files.exists(Bukkit.getWorldContainer().toPath().resolve(name))) return true;
        return Files.exists(dimensionPath(Bukkit.getServer().getLevelDirectory(), NamespacedKey.minecraft(name)));
    }

    static Path dimensionPath(Path worldFolder) {
        return dimensionPath(worldFolder, WORLD_KEY);
    }

    private static Path dimensionPath(Path worldFolder, NamespacedKey key) {
        return worldFolder.resolve("dimensions").resolve(key.getNamespace()).resolve(key.getKey());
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
    public boolean generatedMap() {
        return selectedWorld != null && !importedVillage() && dedicatedName(selectedWorld.getName())
                && config.arenas().getBoolean("generated");
    }
    public boolean importedVillage() {
        return selectedWorld != null && EpicVillageLayout.WORLD_NAME.equals(selectedWorld.getName());
    }
    public boolean controlsTime() { return generatedMap() || importedVillage(); }
    public static boolean isVillageWorld(String name) {
        return VILLAGE_NAME.equals(name) || FORTIFIED_VILLAGE_NAME.equals(name);
    }
    public boolean villageMap() { return importedVillage() || generatedMap() && isVillageWorld(selectedWorld.getName()); }

    private static List<Location> importedSpawns(World world) {
        var positions = EpicVillageLayout.seats(world);
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        world.setStorm(false);
        world.setThundering(false);
        world.setTime(6000);
        return positions;
    }

    public void verifySeats() {
        if (importedVillage()) EpicVillageLayout.seats(selectedWorld);
    }
    private static int villageRadius(String name) {
        return FORTIFIED_VILLAGE_NAME.equals(name) ? VillageLayout.FORTIFIED_RADIUS : VillageLayout.RADIUS;
    }

    public boolean allowsDebateWalk(Location destination) {
        if (!villageMap() || destination.getWorld() != selectedWorld) return false;
        if (importedVillage()) return EpicVillageLayout.inDebateArea(destination);
        return inDebateArea(destination.getBlockX(), destination.getY(), destination.getBlockZ(),
                villageRadius(selectedWorld.getName()));
    }

    static boolean inDebateArea(int x, double y, int z, int radius) {
        return x >= -radius && x <= radius && z >= -radius && z <= radius
                && y >= BASE_Y - 1 && y <= BASE_Y + 30
                && ArenaProtection.inside(x, z, radius);
    }

    public enum Landmark {
        SQUARE("La place", 0, 0, 0),
        CATHEDRAL("La cathédrale", 25, 0, -90),
        MANOR("Le manoir", 0, -27, 180),
        CRYPT("Les cryptes", -32, 0, 90),
        BRIDGE("Le pont du hameau", 0, 25, 0),
        PINES("La forêt des pins", -23, -21, 135),
        RAMPART("Les remparts", 0, 58, 180, VillageLayout.RAMPART_ELEVATION),
        MILL("L’accueil au moulin", 107, -1297, -75, 129),
        COUNCIL("Le conseil des champs", 132, -1283, 0, 127),
        STANDS("Les gradins du sud", 132, -1268, 180, 127),
        HEDGES("Les bancs des haies", 105, -1318, 30, 129),
        MARKET("La place du marché", 138, -1335, 205, 130),
        DAWN("Le carrefour de l’aube", 135, -1314, 180, 129),
        VIGIL("Le chemin de veille", 143, -1354, 180, 130);

        public final String title;
        final int x;
        final int z;
        final int yaw;
        final int elevation;

        Landmark(String title, int x, int z, int yaw) {
            this(title, x, z, yaw, 0);
        }

        Landmark(String title, int x, int z, int yaw, int elevation) {
            this.title = title;
            this.x = x;
            this.z = z;
            this.yaw = yaw;
            this.elevation = elevation;
        }
    }

    public List<Landmark> landmarks() {
        if (!villageMap()) return List.of();
        if (importedVillage()) return List.of(Landmark.MILL, Landmark.COUNCIL, Landmark.STANDS,
                Landmark.HEDGES, Landmark.MARKET, Landmark.DAWN, Landmark.VIGIL);
        return FORTIFIED_VILLAGE_NAME.equals(selectedWorld.getName())
                ? List.of(Landmark.SQUARE, Landmark.CATHEDRAL, Landmark.MANOR, Landmark.CRYPT, Landmark.BRIDGE, Landmark.PINES, Landmark.RAMPART)
                : List.of(Landmark.SQUARE, Landmark.CATHEDRAL, Landmark.MANOR, Landmark.CRYPT, Landmark.BRIDGE, Landmark.PINES);
    }

    public Location landmark(Landmark landmark) {
        if (!ready() || !landmarks().contains(landmark)) return null;
        if (importedVillage()) {
            var point = EpicVillageLayout.point(selectedWorld, landmark.x, landmark.elevation, landmark.z, landmark.yaw);
            return EpicVillageLayout.safeFeet(point) ? point : null;
        }
        int y = BASE_Y + 1 + landmark.elevation;
        var feet = selectedWorld.getBlockAt(landmark.x, y, landmark.z);
        if (!feet.isPassable() || !feet.getRelative(0, 1, 0).isPassable()
                || !feet.getRelative(0, -1, 0).getType().isSolid()) return null;
        return new Location(selectedWorld, landmark.x + 0.5, y, landmark.z + 0.5, landmark.yaw, 0);
    }

    public List<Shot> panorama() {
        if (!villageMap() || !ready()) return List.of();
        if (importedVillage()) return EpicVillageLayout.panorama(selectedWorld);
        var shots = new ArrayList<>(List.of(shot(0.5, 91, 25.5, 0.5, 76, 0.5, View.MOON),
                shot(16.5, 83, 4.5, 40.5, 77, 0.5, View.CATHEDRAL),
                shot(-22.5, 82, 19.5, -38.5, 67, 4.5, View.CRYPT)));
        if (FORTIFIED_VILLAGE_NAME.equals(selectedWorld.getName())) {
            shots.add(shot(0.5, 89, 37.5, 0.5, 80, 56.5, View.RAMPART));
        }
        return List.copyOf(shots);
    }

    private Shot shot(double x, double y, double z, double lookX, double lookY, double lookZ, View view) {
        Location camera = new Location(selectedWorld, x, y, z);
        Location focus = new Location(selectedWorld, lookX, lookY, lookZ);
        camera.setDirection(focus.toVector().subtract(camera.toVector()));
        return new Shot(camera, focus, view);
    }
    private record SavedArena(String name, boolean generated, List<Map<?, ?>> positions) {}

    public List<String> archivedWorlds() { return archives().keySet().stream().toList(); }

    private Map<String, SavedArena> archives() {
        var maps = new LinkedHashMap<String, SavedArena>();
        var section = config.arenas().getConfigurationSection("archives");
        if (section != null) for (String index : section.getKeys(false)) {
            var entry = section.getConfigurationSection(index);
            if (entry == null) continue;
            String name = entry.getString("world");
            if (name != null && !name.isBlank()) maps.put(name, new SavedArena(name, entry.getBoolean("generated"), entry.getMapList("spawns")));
        }
        var alternate = config.arenas().getConfigurationSection("alternate");
        if (alternate != null) {
            String name = alternate.getString("world");
            if (name != null && !name.isBlank()) maps.putIfAbsent(name, new SavedArena(name,
                    alternate.getBoolean("generated"), alternate.getMapList("spawns")));
        }
        return maps;
    }

    public Location fallRecovery(Location to, org.bukkit.GameMode mode) {
        if (!controlsTime() || to.getWorld() != selectedWorld) return null;
        int threshold = importedVillage() ? 120 : BASE_Y - 4;
        if (!needsFallRecovery(to.getY(), mode, threshold)) return null;
        Location destination = center();
        if (destination == null) return null;
        destination.setYaw(to.getYaw()); destination.setPitch(to.getPitch());
        return destination;
    }

    static boolean needsFallRecovery(double y, org.bukkit.GameMode mode) {
        return needsFallRecovery(y, mode, BASE_Y - 4);
    }

    private static boolean needsFallRecovery(double y, org.bukkit.GameMode mode, int threshold) {
        return y < threshold && (mode == org.bukkit.GameMode.ADVENTURE || mode == org.bukkit.GameMode.SURVIVAL);
    }
    public List<Location> spawns() { return spawns.stream().map(Location::clone).toList(); }
    public Location spawn(int index) {
        if (index < 0 || index >= spawns.size()) throw new IllegalArgumentException("Emplacement non configuré : " + (index + 1));
        return spawns.get(index).clone();
    }
    public Location center() {
        if (selectedWorld == null) return null;
        if (importedVillage()) return ready() ? EpicVillageLayout.council(selectedWorld) : null;
        if (generatedMap() || WORLD_NAME.equals(selectedWorld.getName())) return new Location(selectedWorld, 0.5, BASE_Y + 1, 0.5);
        if (spawns.isEmpty()) return selectedWorld.getSpawnLocation();
        double x = 0, y = 0, z = 0;
        for (Location spawn : spawns) { x += spawn.getX(); y += spawn.getY(); z += spawn.getZ(); }
        return new Location(selectedWorld, x / spawns.size(), y / spawns.size(), z / spawns.size());
    }
    public Location lobbySpawn() {
        if (importedVillage() && ready()) return EpicVillageLayout.welcome(selectedWorld);
        if (center() != null) return center();
        return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst().getSpawnLocation();
    }

    /** Spread the imported village's arrivals without moving administrator-defined lobbies. */
    public List<Location> lobbySpawns(int count) {
        Location origin = lobbySpawn();
        if (origin == null) return List.of();
        if (!importedVillage()) return java.util.stream.IntStream.range(0, count).mapToObj(i -> origin.clone()).toList();
        return LobbyPlacement.find(origin, count, EpicVillageLayout::safeFeet);
    }

    public Location lobbySpawnAwayFrom(List<Location> occupied) {
        if (!importedVillage()) return lobbySpawn();
        return lobbySpawns(occupied.size() + 1).stream().filter(candidate -> occupied.stream().noneMatch(p ->
                p.getWorld() == candidate.getWorld() && LobbyPlacement.horizontalDistanceSquared(p, candidate) < 4))
                .findFirst().orElse(null);
    }

    public Location spectatorSpawn() {
        if (importedVillage() && ready()) return EpicVillageLayout.stands(selectedWorld);
        var center = center();
        return center == null ? null : center.add(0, 4, 0);
    }

    /** Adds/replaces an indexed custom spawn from the administrator's current position. */
    public void saveSpawn(int index, Location location) {
        if (importedVillage()) throw new IllegalStateException("Les 24 sièges du village importé sont fixes.");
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
        if (importedVillage()) throw new IllegalStateException("Les 24 sièges du village importé sont fixes.");
        if (generating) throw new IllegalStateException("La génération est en cours.");
        spawns.clear();
        if (title != null) { title.remove(); title = null; }
        persist();
    }

    /** Completion is called on the server thread; null means success. */
    public void generate(Consumer<String> completion) {
        generate(OBSERVATORY_NAME, ObservatoryLayout::blocks, completion);
    }

    public void generateVillage(Consumer<String> completion) {
        generate(VILLAGE_NAME, VillageLayout::blocks, completion);
    }

    public void generateFortifiedVillage(Consumer<String> completion) {
        generate(FORTIFIED_VILLAGE_NAME, VillageLayout::fortifiedBlocks, completion);
    }

    private void generate(String name, Supplier<Map<ArenaProtection.Cell, Material>> layout, Consumer<String> completion) {
        if (generating) { completion.accept("Une génération est déjà en cours."); return; }
        if (archives().containsKey(name)) { selectArchived(name, completion); return; }
        if (Bukkit.getWorld(name) != null || dedicatedWorldExists(name)) {
            completion.accept(selectedWorld != null && selectedWorld.getName().equals(name)
                    ? "Cette carte est déjà active."
                    : "Ce monde existe déjà. Vérifiez sa configuration avant de le réutiliser.");
            return;
        }
        generating = true;
        try {
            World arena = WorldCreator.ofKey(NamespacedKey.minecraft(name))
                    .seed(WORLD_SEED).generator(new EmptyGenerator()).createWorld();
            if (arena == null) throw new IllegalStateException("Création du monde refusée par le serveur.");
            arena.setSpawnLocation(0, BASE_Y + 1, 0);
            arena.setTime(6000);
            arena.setGameRule(GameRules.ADVANCE_TIME, false);
            arena.setGameRule(GameRules.ADVANCE_WEATHER, false);
            arena.setGameRule(GameRules.SPAWN_MOBS, false);
            arena.setStorm(false); arena.setThundering(false);
            var placements = layout.get().entrySet().iterator();
            generationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                try {
                    for (int count = 0; count < 220 && placements.hasNext(); count++) {
                        var placement = placements.next();
                        var cell = placement.getKey();
                        var block = arena.getBlockAt(cell.x(), cell.y(), cell.z());
                        Material material = placement.getValue();
                        if (material == Material.SPRUCE_LEAVES) {
                            var leaves = (org.bukkit.block.data.type.Leaves) material.createBlockData();
                            leaves.setPersistent(true);
                            block.setBlockData(leaves, false);
                        } else block.setType(material, false);
                    }
                    if (placements.hasNext()) return;
                    generationTask.cancel(); generationTask = null;
                    var newSpawns = new ArrayList<Location>();
                    for (int i = 0; i < ObservatoryLayout.SEATS; i++) {
                        var seat = ObservatoryLayout.seat(i);
                        int x = seat.x(), z = seat.z();
                        float yaw = (float) Math.toDegrees(Math.atan2(x, -z));
                        newSpawns.add(new Location(arena, x + 0.5, BASE_Y + 1, z + 0.5, yaw, 0));
                    }
                    protect(arena, newSpawns, (success, warning) -> {
                        if (success) select(arena, newSpawns, true);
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

    public void selectArchived(String name, Consumer<String> completion) {
        if (generating) { completion.accept("L’arène est en cours de préparation."); return; }
        var alternate = archives().get(name);
        if (alternate == null) { completion.accept("Aucune autre carte enregistrée."); return; }
        var positions = new ArrayList<Location>();
        try {
            World world = loadWorld(alternate.name(), alternate.generated());
            if (world == null) throw new IllegalArgumentException("monde absent : " + name);
            boolean imported = EpicVillageLayout.WORLD_NAME.equals(name);
            if (imported) positions.addAll(importedSpawns(world));
            else for (var map : alternate.positions()) {
                positions.add(readSpawn(map, world, positions));
            }
            select(world, positions, !imported && alternate.generated());
            completion.accept(null);
        } catch (RuntimeException error) {
            completion.accept("Impossible de changer de carte : " + error.getMessage());
        }
    }

    private void select(World world, List<Location> positions, boolean generated) {
        var archive = archives();
        archive.remove(world.getName());
        if (selectedWorld != null && !selectedWorld.equals(world)) {
            archive.put(selectedWorld.getName(), new SavedArena(selectedWorld.getName(), generatedMap(),
                    new ArrayList<>(serializeSpawns(spawns))));
        }
        config.arenas().set("alternate", null);
        config.arenas().set("archives", null);
        var section = config.arenas().createSection("archives");
        int index = 0;
        for (var saved : archive.values()) section.createSection(Integer.toString(index++), Map.of(
                "world", saved.name(), "generated", saved.generated(), "spawns", saved.positions()));
        if (title != null) { title.remove(); title = null; }
        selectedWorld = world;
        spawns.clear();
        spawns.addAll(positions);
        config.arenas().set("generated", generated);
        persist();
        if (ready()) createTitle();
    }

    public void repairProtection(Consumer<String> completion) {
        if (generating) { completion.accept("L’arène est déjà en cours de préparation."); return; }
        if (!generatedMap()) {
            completion.accept("Cette protection concerne le village généré par Nocturne.");
            return;
        }
        protect(selectedWorld, spawns, (success, warning) -> completion.accept(warning));
    }

    static boolean canPlaceBarrier(Material type) {
        return type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR;
    }

    private void protect(World arena, List<Location> positions, BiConsumer<Boolean, String> completion) {
        generating = true;
        boolean village = isVillageWorld(arena.getName());
        int radius = village ? villageRadius(arena.getName()) : ArenaProtection.RADIUS;
        Queue<ArenaProtection.Cell> cells = new ArrayDeque<>(village
                ? ArenaProtection.cells(radius, BASE_Y + 24) : ArenaProtection.cells());
        List<String> hazards = new ArrayList<>();
        generationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            try {
                for (int count = 0; count < 220 && !cells.isEmpty(); count++) {
                    var cell = cells.remove();
                    var block = arena.getBlockAt(cell.x(), cell.y(), cell.z());
                    if (positions.stream().anyMatch(seat -> seat.getBlockX() == cell.x() && seat.getBlockZ() == cell.z()
                            && (seat.getBlockY() == cell.y() || seat.getBlockY() + 1 == cell.y()))) {
                        hazards.add("siège en bordure ou dans un trou " + cell);
                        continue;
                    }
                    Material type = block.getType();
                    if (canPlaceBarrier(type)) block.setType(Material.BARRIER, false);
                    else if (type != Material.BARRIER && (!type.isOccluding() || isHazard(type))) hazards.add(type + " " + cell);
                    if (ArenaProtection.inside(cell.x(), cell.z(), radius)) {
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
                completion.accept(true, hazards.isEmpty() ? null : "Barrières installées. " + hazards.size()
                        + " zones conservées à vérifier dans le journal du serveur.");
            } catch (RuntimeException error) {
                if (generationTask != null) generationTask.cancel();
                generationTask = null;
                generating = false;
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Protection d’arène interrompue.", error);
                completion.accept(false, "Protection interrompue. Vérifiez la carte avant de réessayer.");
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

    private void persist() {
        config.arenas().set("world", selectedWorld == null ? WORLD_NAME : selectedWorld.getName());
        config.arenas().set("spawns", serializeSpawns(spawns));
        config.saveArenas();
    }

    private static List<Map<String, Object>> serializeSpawns(List<Location> spawns) {
        List<Map<String, Object>> positions = new ArrayList<>();
        for (Location spawn : spawns) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("world", spawn.getWorld().getName());
            value.put("x", spawn.getX()); value.put("y", spawn.getY()); value.put("z", spawn.getZ());
            value.put("yaw", spawn.getYaw()); positions.add(value);
        }
        return positions;
    }

    private void createTitle() {
        // Decorations are scoped to the dedicated generated map, never a custom world.
        if (!generatedMap() || title != null) return;
        title = selectedWorld.spawn(new Location(selectedWorld, 0.5, BASE_Y + 4, 0.5), TextDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setBillboard(Display.Billboard.CENTER);
            var gold = net.kyori.adventure.text.format.NamedTextColor.GOLD;
            entity.text(switch (selectedWorld.getName()) {
                case OBSERVATORY_NAME -> Component.text("L’OBSERVATOIRE", gold);
                case VILLAGE_NAME -> Component.text("LE VAL DE LA LUNE", gold);
                case FORTIFIED_VILLAGE_NAME -> Component.text("LE VAL FORTIFIÉ", gold);
                default -> Component.text("NOCTURNE | LOUP-GAROU");
            });
            entity.setViewRange(0.8f);
            entity.setShadowed(true);
        });
    }

    @Override public void close() {
        if (generationTask != null) generationTask.cancel();
        generationTask = null; generating = false;
        if (title != null) { title.remove(); title = null; }
    }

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
