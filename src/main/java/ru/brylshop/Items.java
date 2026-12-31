package ru.brylshop;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Собирает предметы из раздела items в config.yml */
final class Items {
    private final BrylShop plugin;
    private final NamespacedKey key;

    Items(BrylShop plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "id");
    }

    ConfigurationSection section(String id) {
        return id == null ? null : plugin.getConfig().getConfigurationSection("items." + id);
    }

    String id(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    ItemStack create(String id) {
        ConfigurationSection s = section(id);
        if (s == null) return null;
        Material material = Material.matchMaterial(s.getString("material", "STONE"));
        if (material == null) material = Material.STONE;
        ItemStack item = new ItemStack(material, s.getInt("amount", 1));
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Text.c(s.getString("name", id)));
        meta.setLore(Text.c(s.getStringList("lore")));
        if (s.contains("model")) meta.setCustomModelData(s.getInt("model"));

        if (meta instanceof SkullMeta && s.contains("texture")) {
            String value = s.getString("texture");
            PlayerProfile profile = Bukkit.createProfile(UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8)));
            profile.setProperty(new ProfileProperty("textures", value));
            ((SkullMeta) meta).setPlayerProfile(profile);
        }
        ConfigurationSection ench = s.getConfigurationSection("enchants");
        if (ench != null) {
            for (String name : ench.getKeys(false)) {
                Enchantment e = Enchantment.getByKey(NamespacedKey.minecraft(name));
                if (e != null) meta.addEnchant(e, ench.getInt(name), true);
            }
        }
        ConfigurationSection attrs = s.getConfigurationSection("attributes");
        if (attrs != null) {
            EquipmentSlot slot = slotOf(material);
            for (String name : attrs.getKeys(false)) add(meta, id, name, attrs.getDouble(name), slot);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        }
        if (meta instanceof PotionMeta) {
            PotionMeta potion = (PotionMeta) meta;
            potion.setColor(Color.fromRGB(Integer.parseInt(s.getString("color", "ffffff"), 16)));
            for (PotionEffect effect : effects(s)) potion.addCustomEffect(effect, true);
            meta.addItemFlags(ItemFlag.HIDE_POTION_EFFECTS);
        }
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    /** Формат строки эффекта: ТИП:уровень:секунды */
    static List<PotionEffect> effects(ConfigurationSection s) {
        List<PotionEffect> list = new ArrayList<>();
        for (String line : s.getStringList("effects")) {
            String[] p = line.split(":");
            PotionEffectType type = PotionEffectType.getByName(p[0]);
            if (type != null) list.add(new PotionEffect(type, Integer.parseInt(p[2]) * 20, Integer.parseInt(p[1]) - 1));
        }
        return list;
    }

    private static EquipmentSlot slotOf(Material m) {
        String n = m.name();
        if (n.endsWith("_HELMET")) return EquipmentSlot.HEAD;
        if (n.endsWith("_CHESTPLATE")) return EquipmentSlot.CHEST;
        if (n.endsWith("_LEGGINGS")) return EquipmentSlot.LEGS;
        if (n.endsWith("_BOOTS")) return EquipmentSlot.FEET;
        return EquipmentSlot.OFF_HAND;
    }

    private void add(ItemMeta meta, String id, String name, double value, EquipmentSlot slot) {
        Attribute attribute;
        AttributeModifier.Operation op = AttributeModifier.Operation.ADD_NUMBER;
        switch (name) {
            case "damage": attribute = Attribute.GENERIC_ATTACK_DAMAGE; break;
            case "armor": attribute = Attribute.GENERIC_ARMOR; break;
            case "toughness": attribute = Attribute.GENERIC_ARMOR_TOUGHNESS; break;
            case "health": attribute = Attribute.GENERIC_MAX_HEALTH; break;
            case "knockback": attribute = Attribute.GENERIC_KNOCKBACK_RESISTANCE; break;
            case "speed": attribute = Attribute.GENERIC_MOVEMENT_SPEED; op = AttributeModifier.Operation.ADD_SCALAR; break;
            case "attack_speed": attribute = Attribute.GENERIC_ATTACK_SPEED; op = AttributeModifier.Operation.ADD_SCALAR; break;
            default: plugin.getLogger().warning("Неизвестный атрибут: " + name); return;
        }
        UUID uuid = UUID.nameUUIDFromBytes((id + name).getBytes(StandardCharsets.UTF_8));
        meta.addAttributeModifier(attribute, new AttributeModifier(uuid, name, value, op, slot));
    }
}
