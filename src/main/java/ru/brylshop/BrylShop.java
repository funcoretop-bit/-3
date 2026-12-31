package ru.brylshop;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class BrylShop extends JavaPlugin {
    private Items items;
    private Balance balance;
    private ShopMenu shop;
    private Abilities abilities;
    private Hud hud;

    Items items() { return items; }
    Balance balance() { return balance; }
    Abilities abilities() { return abilities; }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        items = new Items(this);
        balance = new Balance(this);
        shop = new ShopMenu(this);
        abilities = new Abilities(this);
        hud = new Hud(this);
        getServer().getPluginManager().registerEvents(shop, this);
        getServer().getPluginManager().registerEvents(abilities, this);
        abilities.restoreAll(); // убрать блоки, оставшиеся после краша
        getServer().getScheduler().runTaskTimer(this, hud::tick, 20L, 10L);
    }

    @Override
    public void onDisable() {
        if (abilities != null) abilities.restoreAll();
        if (hud != null) hud.clear();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName()) {
            case "shop":
                if (sender instanceof Player) shop.openMain((Player) sender);
                return true;
            case "dgive": {
                Player target = args.length == 2 ? Bukkit.getPlayerExact(args[0]) : null;
                ItemStack item = args.length == 2 ? items.create(args[1]) : null;
                if (target == null || item == null) sender.sendMessage(Text.c("&c/dgive <игрок онлайн> <id предмета>"));
                else target.getInventory().addItem(item);
                return true;
            }
            default:
                return bryl(sender, args);
        }
    }

    @SuppressWarnings("deprecation")
    private boolean bryl(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player) sender.sendMessage(Text.c("&fТвои брюлики: &b" + balance.get(((Player) sender).getUniqueId())));
            return true;
        }
        if (!sender.hasPermission("brylshop.admin")) {
            sender.sendMessage(Text.c("&cНет прав."));
            return true;
        }
        if (args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            sender.sendMessage(Text.c("&aКонфиг перезагружен."));
            return true;
        }
        long amount;
        try {
            amount = args.length == 3 ? Long.parseLong(args[2]) : -1;
        } catch (NumberFormatException e) {
            amount = -1;
        }
        String action = args[0].toLowerCase();
        if (amount < 0 || !(action.equals("give") || action.equals("take") || action.equals("set"))) {
            sender.sendMessage(Text.c("&c/bryl give|take|set <игрок> <число>"));
            return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        long now = balance.get(target.getUniqueId());
        long result = action.equals("set") ? amount : action.equals("give") ? now + amount : now - amount;
        balance.set(target.getUniqueId(), result);
        sender.sendMessage(Text.c("&aБаланс " + args[1] + ": &b" + balance.get(target.getUniqueId())));
        return true;
    }
}
