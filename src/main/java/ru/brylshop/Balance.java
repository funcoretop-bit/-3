package ru.brylshop;

import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.UUID;

final class Balance {
    private final File file;
    private final YamlConfiguration data;

    Balance(BrylShop plugin) {
        file = new File(plugin.getDataFolder(), "balance.yml");
        data = YamlConfiguration.loadConfiguration(file);
    }

    long get(UUID id) { return data.getLong(id.toString()); }

    void set(UUID id, long value) {
        data.set(id.toString(), Math.max(0, value));
        try { data.save(file); } catch (IOException e) { throw new IllegalStateException("Не удалось сохранить balance.yml", e); }
    }

    boolean take(UUID id, long price) {
        long have = get(id);
        if (have < price) return false;
        set(id, have - price);
        return true;
    }
}
