package ru.brylshop;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.util.*;

final class Abilities implements Listener {
    private static final String[] NEGATIVE = {"SLOW", "SLOW_DIGGING", "CONFUSION", "BLINDNESS", "HUNGER",
            "WEAKNESS", "POISON", "WITHER", "GLOWING", "LEVITATION"};

    private final BrylShop plugin;
    private final NamespacedKey snowKey;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<Block, String> temp = new LinkedHashMap<>(); // блок -> что было раньше
    private final File tempFile;

    Abilities(BrylShop plugin) {
        this.plugin = plugin;
        this.snowKey = new NamespacedKey(plugin, "snow");
        this.tempFile = new File(plugin.getDataFolder(), "temp-blocks.yml");
    }

    // ---------- использование предметов ----------

    private ConfigurationSection usable(ItemStack item) {
        ConfigurationSection s = plugin.items().section(plugin.items().id(item));
        return s != null && s.contains("type") ? s : null;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        ConfigurationSection s = usable(item);
        if (e.useItemInHand() == Event.Result.DENY) return; // другой плагин запретил
        if (s == null) return;
        e.setUseItemInHand(Event.Result.DENY);
        Player p = e.getPlayer();
        Block clicked = e.getClickedBlock();
        if (clicked != null && clicked.getType().isInteractable() && !p.isSneaking()) return; // сундуки и двери открываются
        e.setCancelled(true);
        use(p, item, s, e.getHand());
    }

    private void use(Player p, ItemStack item, ConfigurationSection s, EquipmentSlot hand) {
        if (hand == null) return;
        if (blockedHere(p)) {
            p.sendMessage(Text.c("&cЗдесь нельзя использовать спец. предметы."));
            return;
        }
        String key = p.getUniqueId() + ":" + s.getName();
        long left = cooldowns.getOrDefault(key, 0L) - System.currentTimeMillis();
        if (left > 0) {
            p.sendMessage(Text.c("&cПерезарядка: " + (left / 1000 + 1) + " сек."));
            return;
        }
        int cooldown = s.getInt("cooldown", 30);
        int duration = s.getInt("duration", 15);
        double radius = s.getDouble("radius", 10);
        switch (s.getString("type", "")) {
            case "trapka":
                if (!cage(p, s)) { p.sendMessage(Text.c("&cНет места для трапки.")); return; }
                break;
            case "plast":
                if (!wall(p, s)) { p.sendMessage(Text.c("&cНет места для пласта.")); return; }
                break;
            case "snowball":
                Snowball ball = p.launchProjectile(Snowball.class);
                ball.getPersistentDataContainer().set(snowKey, PersistentDataType.STRING, s.getName());
                break;
            case "dust":
            case "disorient":
                for (Player other : enemies(p, p.getLocation(), radius)) {
                    if (s.getString("type").equals("dust")) other.removePotionEffect(PotionEffectType.INVISIBILITY);
                    other.addPotionEffects(Items.effects(s));
                }
                effect(p.getLocation(), Particle.END_ROD, Sound.ENTITY_ILLUSIONER_CAST_SPELL);
                break;
            case "aura":
                cleanse(p);
                p.addPotionEffects(Items.effects(s));
                effect(p.getLocation(), Particle.VILLAGER_HAPPY, Sound.BLOCK_BEACON_ACTIVATE);
                break;
            case "firestorm":
                for (Player other : enemies(p, p.getLocation(), radius)) other.setFireTicks(duration * 20);
                effect(p.getLocation(), Particle.FLAME, Sound.ENTITY_BLAZE_SHOOT);
                break;
            default:
                return;
        }
        cooldowns.put(key, System.currentTimeMillis() + cooldown * 1000L);
        p.setCooldown(item.getType(), cooldown * 20);
        if (p.getGameMode() != GameMode.CREATIVE) {
            ItemStack held = hand == EquipmentSlot.OFF_HAND ? p.getInventory().getItemInOffHand() : p.getInventory().getItemInMainHand();
            held.setAmount(held.getAmount() - 1);
        }
    }

    private boolean blockedHere(Player p) {
        World w = p.getWorld();
        if (plugin.getConfig().getStringList("disabled-worlds").contains(w.getName())) return true;
        int radius = plugin.getConfig().getInt("spawn-protect-radius");
        Location spawn = w.getSpawnLocation();
        return radius > 0 && Math.abs(p.getLocation().getX() - spawn.getX()) <= radius
                && Math.abs(p.getLocation().getZ() - spawn.getZ()) <= radius;
    }

    private List<Player> enemies(Player user, Location center, double radius) {
        List<Player> list = new ArrayList<>();
        if (!center.getWorld().getPVP()) return list;
        for (Player other : center.getWorld().getPlayers()) {
            if (!other.equals(user) && other.getGameMode() != GameMode.SPECTATOR && other.getGameMode() != GameMode.CREATIVE
                    && other.getLocation().distanceSquared(center) <= radius * radius) list.add(other);
        }
        return list;
    }

    private void effect(Location at, Particle particle, Sound sound) {
        at.getWorld().spawnParticle(particle, at.clone().add(0, 1, 0), 120, 3, 1, 3, 0.05);
        at.getWorld().playSound(at, sound, 1f, 1f);
    }

    private static void cleanse(LivingEntity e) {
        for (String name : NEGATIVE) e.removePotionEffect(PotionEffectType.getByName(name));
    }

    // ---------- трапка и пласт ----------

    private boolean cage(Player p, ConfigurationSection s) {
        Block c = p.getLocation().getBlock();
        int r = 2;
        List<Block> blocks = new ArrayList<>();
        for (int x = -r; x <= r; x++)
            for (int y = -1; y <= 3; y++)
                for (int z = -r; z <= r; z++)
                    if (Math.abs(x) == r || Math.abs(z) == r || y == -1 || y == 3) blocks.add(c.getRelative(x, y, z));
        return build(blocks, s.getString("block", "CRYING_OBSIDIAN"), s.getInt("duration", 15));
    }

    private boolean wall(Player p, ConfigurationSection s) {
        Block c = p.getLocation().getBlock();
        float pitch = p.getLocation().getPitch();
        List<Block> blocks = new ArrayList<>();
        int seconds = s.getInt("duration", 20);
        if (Math.abs(pitch) > 50) { // горизонтальный: смотрим вверх или вниз
            int y = pitch < 0 ? 4 : -1;
            for (int x = -2; x <= 2; x++)
                for (int z = -2; z <= 2; z++) blocks.add(c.getRelative(x, y, z));
            seconds = s.getInt("duration-flat", 60);
        } else {
            BlockFace face = p.getFacing();
            BlockFace side = face == BlockFace.NORTH || face == BlockFace.SOUTH ? BlockFace.EAST : BlockFace.SOUTH;
            Block base = c.getRelative(face, 3);
            for (int w = -2; w <= 2; w++)
                for (int h = 0; h < 5; h++) blocks.add(base.getRelative(side, w).getRelative(BlockFace.UP, h));
        }
        return build(blocks, s.getString("block", "OBSIDIAN"), seconds);
    }

    /** Ставит временные блоки только в пустое место — постройки не ломаются */
    private boolean build(List<Block> blocks, String materialName, int seconds) {
        Material material = Material.matchMaterial(materialName);
        if (material == null) material = Material.OBSIDIAN;
        List<Block> placed = new ArrayList<>();
        for (Block b : blocks) {
            boolean free = b.getType().isAir() || b.isLiquid() || b.getType() == Material.GRASS || b.getType() == Material.SNOW;
            if (!free || temp.containsKey(b) || b.getY() < 0 || b.getY() > 255) continue;
            temp.put(b, b.getBlockData().getAsString());
            placed.add(b);
        }
        if (placed.isEmpty()) return false;
        saveTemp(); // сначала записываем на диск, потом ставим — на случай краша
        for (Block b : placed) b.setType(material, false);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Block b : placed) restore(b);
            saveTemp();
        }, seconds * 20L);
        return true;
    }

    private void restore(Block b) {
        String old = temp.remove(b);
        if (old != null) b.setBlockData(Bukkit.createBlockData(old), false);
    }

    private void saveTemp() {
        List<String> lines = new ArrayList<>();
        temp.forEach((b, old) -> lines.add(b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ() + ";" + old));
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("blocks", lines);
        try { yml.save(tempFile); } catch (IOException e) { plugin.getLogger().warning("temp-blocks.yml: " + e.getMessage()); }
    }

    void restoreAll() {
        for (Block b : new ArrayList<>(temp.keySet())) restore(b);
        for (String line : YamlConfiguration.loadConfiguration(tempFile).getStringList("blocks")) {
            String[] p = line.split(";", 5);
            World w = Bukkit.getWorld(p[0]);
            if (w != null) w.getBlockAt(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]))
                    .setBlockData(Bukkit.createBlockData(p[4]), false);
        }
        saveTemp();
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { if (temp.containsKey(e.getBlock())) e.setCancelled(true); }

    @EventHandler
    public void onBlockBoom(BlockExplodeEvent e) { e.blockList().removeIf(temp::containsKey); }

    @EventHandler
    public void onEntityBoom(EntityExplodeEvent e) { e.blockList().removeIf(temp::containsKey); }

    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent e) { if (temp.containsKey(e.getBlock())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onPush(BlockPistonExtendEvent e) { if (e.getBlocks().stream().anyMatch(temp::containsKey)) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onPull(BlockPistonRetractEvent e) { if (e.getBlocks().stream().anyMatch(temp::containsKey)) e.setCancelled(true); }

    // ---------- снежок и зелья ----------

    @EventHandler
    public void onHit(ProjectileHitEvent e) {
        String id = e.getEntity().getPersistentDataContainer().get(snowKey, PersistentDataType.STRING);
        ConfigurationSection s = plugin.items().section(id);
        if (s == null || !(e.getEntity().getShooter() instanceof Player)) return;
        Location at = e.getEntity().getLocation();
        for (Player other : enemies((Player) e.getEntity().getShooter(), at, s.getDouble("radius", 7)))
            other.addPotionEffects(Items.effects(s));
        effect(at, Particle.SNOWBALL, Sound.BLOCK_GLASS_BREAK);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSplash(PotionSplashEvent e) {
        ConfigurationSection s = plugin.items().section(plugin.items().id(e.getPotion().getItem()));
        if (s != null && s.getBoolean("cleanse")) e.getAffectedEntities().forEach(Abilities::cleanse);
    }

    // ---------- защита донат-предметов от случайной траты ----------

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { if (plugin.items().id(e.getItemInHand()) != null) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onUseOnEntity(PlayerInteractEntityEvent e) {
        ItemStack item = e.getHand() == EquipmentSlot.OFF_HAND
                ? e.getPlayer().getInventory().getItemInOffHand() : e.getPlayer().getInventory().getItemInMainHand();
        if (usable(item) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) { if (usable(e.getItem()) != null) e.setCancelled(true); }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack item : e.getInventory().getMatrix())
            if (plugin.items().id(item) != null) e.getInventory().setResult(null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBrew(BrewEvent e) { if (plugin.items().id(e.getContents().getIngredient()) != null) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onTotem(EntityResurrectEvent e) {
        if (plugin.getConfig().getBoolean("talisman-saves-from-death", true) || e.getEntity().getEquipment() == null) return;
        ItemStack main = e.getEntity().getEquipment().getItemInMainHand();
        ItemStack totem = main.getType() == Material.TOTEM_OF_UNDYING ? main : e.getEntity().getEquipment().getItemInOffHand();
        if (plugin.items().id(totem) != null) e.setCancelled(true);
    }

    // ---------- пассивные эффекты: сферы, талисманы, сеты брони ----------

    void passive(Player p) {
        ConfigurationSection held = plugin.items().section(plugin.items().id(p.getInventory().getItemInOffHand()));
        if (held != null) give(p, held.getStringList("passive"));
        ConfigurationSection sets = plugin.getConfig().getConfigurationSection("sets");
        if (sets == null) return;
        Set<String> worn = new HashSet<>();
        for (ItemStack armor : p.getInventory().getArmorContents()) {
            String id = plugin.items().id(armor);
            if (id != null) worn.add(id);
        }
        for (String name : sets.getKeys(false)) {
            if (worn.containsAll(sets.getStringList(name + ".pieces"))) give(p, sets.getStringList(name + ".passive"));
        }
    }

    private void give(Player p, List<String> lines) {
        for (String line : lines) {
            String[] parts = line.split(":");
            PotionEffectType type = PotionEffectType.getByName(parts[0]);
            if (type == null) continue;
            PotionEffect now = p.getPotionEffect(type);
            if (now == null || now.getDuration() < 100)
                p.addPotionEffect(new PotionEffect(type, 220, Integer.parseInt(parts[1]) - 1, true, false));
        }
    }

    /** Вызывается из Hud */
    void forget() { cooldowns.values().removeIf(until -> until < System.currentTimeMillis()); }
}
