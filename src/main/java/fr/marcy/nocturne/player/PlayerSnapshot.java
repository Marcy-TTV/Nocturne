package fr.marcy.nocturne.player;

import org.bukkit.GameMode;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Arrays;

/** Original player state retained independently of the journal and role menus. */
public final class PlayerSnapshot {
    private final Location location;
    private final String worldName;
    private final GameMode gameMode;
    private final ItemStack[] contents;
    private final ItemStack[] armor;
    private final ItemStack[] extra;
    private final List<PotionEffect> effects;
    private final float walkSpeed, flySpeed, exhaustion, exp;
    private final boolean allowFlight, flying, invulnerable, collidable;
    private final int food, level, heldSlot, fireTicks, totalExperience;
    private final float saturation;
    private final double health;

    private PlayerSnapshot(Player player) {
        location = player.getLocation().clone();
        worldName = player.getWorld().getName();
        gameMode = player.getGameMode();
        contents = cloneItems(player.getInventory().getStorageContents());
        armor = cloneItems(player.getInventory().getArmorContents());
        extra = cloneItems(player.getInventory().getExtraContents());
        effects = new ArrayList<>(player.getActivePotionEffects());
        walkSpeed = player.getWalkSpeed(); flySpeed = player.getFlySpeed();
        exhaustion = player.getExhaustion(); exp = player.getExp();
        allowFlight = player.getAllowFlight(); flying = player.isFlying();
        invulnerable = player.isInvulnerable(); collidable = player.isCollidable();
        food = player.getFoodLevel(); saturation = player.getSaturation();
        level = player.getLevel(); heldSlot = player.getInventory().getHeldItemSlot();
        fireTicks = player.getFireTicks(); health = Math.max(0.01, player.getHealth()); totalExperience = player.getTotalExperience();
    }

    private PlayerSnapshot(ConfigurationSection yaml, int extraSlots) {
        ConfigurationSection pos = yaml.getConfigurationSection("location");
        if (pos == null) throw new IllegalArgumentException("Position d’origine absente.");
        double x = number(pos, "x", -29_000_000, 29_000_000), y = number(pos, "y", -4096, 4096), z = number(pos, "z", -29_000_000, 29_000_000);
        worldName = pos.getString("world", "");
        location = new Location(null, x, y, z,
                (float) number(pos, "yaw", -36000, 36000), (float) number(pos, "pitch", -90, 90));
        try { gameMode = GameMode.valueOf(yaml.getString("game-mode", "SURVIVAL")); }
        catch (IllegalArgumentException error) { throw new IllegalArgumentException("Mode de jeu sauvegardé invalide."); }
        contents = readItems(yaml, "contents", 36);
        armor = readItems(yaml, "armor", 4);
        // Older Paper versions saved only the offhand in this list.
        List<?> savedExtra = yaml.getList("extra");
        int savedExtraSlots = savedExtra != null && savedExtra.size() == 1 ? 1 : extraSlots;
        extra = Arrays.copyOf(readItems(yaml, "extra", savedExtraSlots), extraSlots);
        walkSpeed = (float) number(yaml, "walk-speed", -1, 1); flySpeed = (float) number(yaml, "fly-speed", -1, 1);
        exhaustion = (float) number(yaml, "exhaustion", 0, 40); exp = (float) number(yaml, "exp", 0, 1);
        allowFlight = yaml.getBoolean("allow-flight"); flying = yaml.getBoolean("flying");
        invulnerable = yaml.getBoolean("invulnerable"); collidable = yaml.getBoolean("collidable", true);
        food = (int) number(yaml, "food", 0, 20); saturation = (float) number(yaml, "saturation", 0, 20);
        level = (int) number(yaml, "level", 0, Integer.MAX_VALUE); heldSlot = (int) number(yaml, "held-slot", 0, 8);
        fireTicks = (int) number(yaml, "fire-ticks", -10000, Integer.MAX_VALUE);
        health = number(yaml, "health", 0.01, 1_000_000);
        totalExperience = (int) number(yaml, "total-experience", 0, Integer.MAX_VALUE);
        effects = new ArrayList<>();
        for (Map<?, ?> effect : yaml.getMapList("effects")) {
            NamespacedKey key = NamespacedKey.fromString(String.valueOf(effect.get("type")));
            PotionEffectType type = key == null ? null : PotionEffectType.getByKey(key);
            if (type == null) continue;
            Object durationValue = effect.get("duration"), amplifierValue = effect.get("amplifier");
            if (!(durationValue instanceof Number duration) || !(amplifierValue instanceof Number amplifier)) continue;
            if (duration.intValue() < -1 || amplifier.intValue() < 0 || amplifier.intValue() > 255) continue;
            effects.add(new PotionEffect(type, duration.intValue(), amplifier.intValue(), Boolean.TRUE.equals(effect.get("ambient")),
                    Boolean.TRUE.equals(effect.get("particles")), Boolean.TRUE.equals(effect.get("icon"))));
        }
    }

    public static PlayerSnapshot deserialize(ConfigurationSection section, int extraSlots) {
        return new PlayerSnapshot(section, extraSlots);
    }

    public Map<String, Object> serialize() {
        Map<String, Object> yaml = new LinkedHashMap<>();
        Map<String, Object> position = new LinkedHashMap<>();
        position.put("world", worldName);
        position.put("x", location.getX()); position.put("y", location.getY()); position.put("z", location.getZ());
        position.put("yaw", location.getYaw()); position.put("pitch", location.getPitch()); yaml.put("location", position);
        yaml.put("game-mode", gameMode.name());
        yaml.put("contents", Arrays.asList(cloneItems(contents))); yaml.put("armor", Arrays.asList(cloneItems(armor))); yaml.put("extra", Arrays.asList(cloneItems(extra)));
        yaml.put("walk-speed", walkSpeed); yaml.put("fly-speed", flySpeed); yaml.put("exhaustion", exhaustion); yaml.put("exp", exp);
        yaml.put("allow-flight", allowFlight); yaml.put("flying", flying); yaml.put("invulnerable", invulnerable); yaml.put("collidable", collidable);
        yaml.put("food", food); yaml.put("saturation", saturation); yaml.put("level", level); yaml.put("held-slot", heldSlot);
        yaml.put("fire-ticks", fireTicks); yaml.put("health", health); yaml.put("total-experience", totalExperience);
        List<Map<String, Object>> savedEffects = new ArrayList<>();
        for (PotionEffect effect : effects) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("type", effect.getType().getKey().toString()); value.put("duration", effect.getDuration()); value.put("amplifier", effect.getAmplifier());
            value.put("ambient", effect.isAmbient()); value.put("particles", effect.hasParticles()); value.put("icon", effect.hasIcon()); savedEffects.add(value);
        }
        yaml.put("effects", savedEffects);
        return yaml;
    }

    private static double number(ConfigurationSection section, String key, double min, double max) {
        Object raw = section.get(key);
        if (!(raw instanceof Number value) || !Double.isFinite(value.doubleValue()) || value.doubleValue() < min || value.doubleValue() > max) {
            throw new IllegalArgumentException("Valeur d’état sauvegardé invalide : " + key);
        }
        return value.doubleValue();
    }

    private static ItemStack[] readItems(ConfigurationSection section, String key, int length) {
        List<?> list = section.getList(key);
        if (list == null || list.size() != length) throw new IllegalArgumentException("Inventaire sauvegardé invalide : " + key);
        ItemStack[] result = new ItemStack[length];
        for (int i = 0; i < length; i++) {
            Object value = list.get(i);
            if (value != null && !(value instanceof ItemStack)) throw new IllegalArgumentException("Objet sauvegardé invalide.");
            result[i] = value == null ? null : ((ItemStack) value).clone();
        }
        return result;
    }

    public static PlayerSnapshot capture(Player player) { return new PlayerSnapshot(player); }

    public void restore(Player player) {
        var world = Bukkit.getWorld(worldName);
        Location destination = location.clone();
        destination.setWorld(world);
        requireReturn(world != null, () -> player.teleport(destination), worldName);
        player.closeInventory();
        player.getInventory().clear();
        player.getInventory().setStorageContents(cloneItems(contents));
        player.getInventory().setArmorContents(cloneItems(armor));
        player.getInventory().setExtraContents(cloneItems(extra));
        player.getInventory().setHeldItemSlot(heldSlot);
        restoreAttributes(player);
    }

    /**
     * A lobby reset is still inside the same managed visit. Keep the original
     * inventory exclusively in the durable snapshot until the player leaves.
     * In particular, never expose it briefly before giving another journal.
     */
    public void restoreForLobby(Player player, Location destination) {
        requireReturn(destination != null && destination.getWorld() != null,
                () -> player.teleport(destination), "lobby");
        player.closeInventory();
        player.getInventory().clear();
        player.getInventory().setHeldItemSlot(heldSlot);
        restoreAttributes(player);
    }

    private void restoreAttributes(Player player) {
        player.setGameMode(gameMode);
        player.setWalkSpeed(walkSpeed); player.setFlySpeed(flySpeed);
        player.setAllowFlight(allowFlight);
        if (allowFlight) player.setFlying(flying);
        player.setInvulnerable(invulnerable); player.setCollidable(collidable);
        player.setFoodLevel(food); player.setSaturation(saturation); player.setExhaustion(exhaustion);
        player.setTotalExperience(totalExperience); player.setExp(exp); player.setLevel(level); player.setFireTicks(fireTicks);
        for (PotionEffect effect : player.getActivePotionEffects()) player.removePotionEffect(effect.getType());
        for (PotionEffect effect : effects) player.addPotionEffect(effect);
        var maximum = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(Math.max(0.01, Math.min(health, maximum == null ? 20 : maximum.getValue())));
    }

    static void requireReturn(boolean worldLoaded, java.util.function.BooleanSupplier teleport, String name) {
        if (!worldLoaded) throw new IllegalStateException("Monde d’origine indisponible : " + name + ".");
        if (!teleport.getAsBoolean()) throw new IllegalStateException("Téléportation vers le monde d’origine refusée : " + name + ".");
    }

    private static ItemStack[] cloneItems(ItemStack[] items) {
        ItemStack[] copies = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) copies[i] = items[i] == null ? null : items[i].clone();
        return copies;
    }
}
