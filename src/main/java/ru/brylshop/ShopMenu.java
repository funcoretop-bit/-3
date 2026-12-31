package ru.brylshop;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class ShopMenu implements Listener {
    /** Наш инвентарь: помнит, что делает каждый слот */
    private static final class Menu implements InventoryHolder {
        final Map<Integer, Runnable> actions = new HashMap<>();
        Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }

    private final BrylShop plugin;

    ShopMenu(BrylShop plugin) { this.plugin = plugin; }

    private Menu menu(int size, String title) {
        Menu m = new Menu();
        m.inventory = Bukkit.createInventory(m, size, Text.c(title));
        ItemStack pane = icon(Material.RED_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < size; i++) m.inventory.setItem(i, pane);
        return m;
    }

    private ItemStack icon(Material type, String name, String... lore) {
        ItemStack item = new ItemStack(type);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Text.c(name));
        meta.setLore(Text.c(Arrays.asList(lore)));
        item.setItemMeta(meta);
        return item;
    }

    private void button(Menu m, int slot, ItemStack item, Runnable action) {
        m.inventory.setItem(slot, item);
        if (action != null) m.actions.put(slot, action);
    }

    private String money(Player p) { return "&fБаланс: &b" + plugin.balance().get(p.getUniqueId()) + " брюликов"; }

    void openMain(Player p) {
        Menu m = menu(54, "&#8b0000&lДонат-шоп за брюлики");
        button(m, 4, icon(Material.DIAMOND, money(p)), null);
        category(m, p, 20, "armor", Material.NETHERITE_CHESTPLATE, "&#ffb347&lБроня");
        category(m, p, 22, "talismans", Material.TOTEM_OF_UNDYING, "&#ffe066&lТалисманы");
        category(m, p, 24, "spheres", Material.PLAYER_HEAD, "&#ff6b81&lСферы");
        category(m, p, 30, "potions", Material.SPLASH_POTION, "&#7dff6b&lЗелья");
        category(m, p, 32, "items", Material.NETHERITE_SCRAP, "&#6bf0ff&lПредметы");
        p.openInventory(m.inventory);
    }

    private void category(Menu m, Player p, int slot, String id, Material type, String name) {
        button(m, slot, icon(type, name, "&7Нажми, чтобы открыть"), () -> openCategory(p, id, name));
    }

    private void openCategory(Player p, String category, String title) {
        Menu m = menu(54, title);
        button(m, 4, icon(Material.DIAMOND, money(p)), null);
        ConfigurationSection all = plugin.getConfig().getConfigurationSection("items");
        if (all != null) {
            for (String id : all.getKeys(false)) {
                ConfigurationSection s = all.getConfigurationSection(id);
                if (s == null || !category.equals(s.getString("category"))) continue;
                ItemStack shown = plugin.items().create(id);
                ItemMeta meta = shown.getItemMeta();
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add("");
                lore.add(Text.c("&fЦена: &b" + s.getLong("price") + " брюликов"));
                lore.add(Text.c("&aЛКМ — купить"));
                meta.setLore(lore);
                shown.setItemMeta(meta);
                button(m, s.getInt("slot"), shown, () -> openConfirm(p, id, category, title));
            }
        }
        button(m, 49, icon(Material.ARROW, "&fНазад"), () -> openMain(p));
        p.openInventory(m.inventory);
    }

    private void openConfirm(Player p, String id, String category, String title) {
        ConfigurationSection s = plugin.items().section(id);
        if (s == null) return;
        long price = s.getLong("price");
        Menu m = menu(27, "&#8b0000&lПодтверди покупку");
        m.inventory.setItem(13, plugin.items().create(id));
        button(m, 11, icon(Material.LIME_WOOL, "&a&lКупить", "&fЦена: &b" + price + " брюликов", money(p)), () -> {
            buy(p, id, price);
            openCategory(p, category, title);
        });
        button(m, 15, icon(Material.BARRIER, "&c&lОтмена"), () -> openCategory(p, category, title));
        p.openInventory(m.inventory);
    }

    private void buy(Player p, String id, long price) {
        ConfigurationSection s = plugin.items().section(id);
        if (s == null) return;
        List<String> parts = s.getStringList("contains");
        if (parts.isEmpty()) parts = Arrays.asList(id);
        long free = Arrays.stream(p.getInventory().getStorageContents()).filter(i -> i == null || i.getType() == Material.AIR).count();
        if (free < parts.size()) {
            p.sendMessage(Text.c("&cОсвободи место в инвентаре: нужно слотов " + parts.size()));
            return;
        }
        if (!plugin.balance().take(p.getUniqueId(), price)) {
            p.sendMessage(Text.c("&cНе хватает брюликов."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        for (String part : parts) {
            ItemStack item = plugin.items().create(part);
            if (item != null) p.getInventory().addItem(item);
        }
        plugin.getLogger().info(p.getName() + " купил " + id + " за " + price);
        p.sendMessage(Text.c("&aПокупка: " + s.getString("name") + " &7(-" + price + " брюликов)"));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu)) return;
        e.setCancelled(true);
        Menu m = (Menu) e.getView().getTopInventory().getHolder();
        Runnable action = m.actions.get(e.getRawSlot());
        // открывать новое меню прямо в обработчике клика нельзя — делаем на следующем тике
        if (action != null && (e.isLeftClick() || e.isRightClick())) {
            Player p = (Player) e.getWhoClicked();
            Bukkit.getScheduler().runTask(plugin, () -> {
                // защита от двойного клика: выполняем, только если это меню ещё открыто
                if (p.getOpenInventory().getTopInventory().getHolder() == m) action.run();
            });
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }
}
