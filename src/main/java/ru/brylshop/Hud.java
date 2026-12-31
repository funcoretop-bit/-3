package ru.brylshop;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Statistic;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.List;

/** Скорборд справа и TAB */
final class Hud {
    private final BrylShop plugin;
    private int frame;

    Hud(BrylShop plugin) { this.plugin = plugin; }

    void tick() {
        frame++;
        Abilities abilities = plugin.abilities();
        abilities.forget();
        FileConfiguration cfg = plugin.getConfig();
        for (Player p : Bukkit.getOnlinePlayers()) {
            abilities.passive(p);
            if (cfg.getBoolean("scoreboard.enabled")) sidebar(p, cfg);
            if (cfg.getBoolean("tab.enabled")) {
                p.setPlayerListHeaderFooter(fill(p, String.join("\n", cfg.getStringList("tab.header"))),
                        fill(p, String.join("\n", cfg.getStringList("tab.footer"))));
                p.setPlayerListName(fill(p, cfg.getString("tab.name", "%player%")));
            }
        }
    }

    private void sidebar(Player p, FileConfiguration cfg) {
        List<String> lines = cfg.getStringList("scoreboard.lines");
        int count = Math.min(15, lines.size());
        Scoreboard board = p.getScoreboard();
        Objective obj = board.getObjective("bryl");
        if (obj == null || board.getTeams().size() != count) {
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            obj = board.registerNewObjective("bryl", "dummy", "bryl");
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
            for (int i = 0; i < count; i++) {
                String entry = ChatColor.values()[i].toString() + ChatColor.RESET;
                board.registerNewTeam("l" + i).addEntry(entry);
                obj.getScore(entry).setScore(count - i);
            }
            p.setScoreboard(board);
        }
        obj.setDisplayName(Text.gradient(cfg.getString("scoreboard.title", "SHOP"), 0xff2d2d, 0xffd56b, frame));
        for (int i = 0; i < count; i++) {
            Team team = board.getTeam("l" + i);
            if (team != null) team.setPrefix(fill(p, lines.get(i)));
        }
    }

    private String fill(Player p, String s) {
        int minutes = p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 1200;
        return Text.c(s)
                .replace("%player%", p.getName())
                .replace("%balance%", String.valueOf(plugin.balance().get(p.getUniqueId())))
                .replace("%online%", String.valueOf(Bukkit.getOnlinePlayers().size()))
                .replace("%max%", String.valueOf(Bukkit.getMaxPlayers()))
                .replace("%ping%", ping(p))
                .replace("%kills%", String.valueOf(p.getStatistic(Statistic.PLAYER_KILLS)))
                .replace("%deaths%", String.valueOf(p.getStatistic(Statistic.DEATHS)))
                .replace("%time%", minutes / 60 + "ч " + minutes % 60 + "м");
    }

    private String ping(Player p) {
        try {
            Object handle = p.getClass().getMethod("getHandle").invoke(p);
            return String.valueOf(handle.getClass().getField("ping").getInt(handle));
        } catch (ReflectiveOperationException e) {
            return "?";
        }
    }

    void clear() {
        for (Player p : Bukkit.getOnlinePlayers()) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }
}
