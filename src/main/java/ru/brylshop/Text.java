package ru.brylshop;

import net.md_5.bungee.api.ChatColor;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Цвета: &a, &l и HEX вида &#ff55aa */
final class Text {
    private static final Pattern HEX = Pattern.compile("&#([0-9a-fA-F]{6})");

    static String c(String s) {
        if (s == null) return "";
        Matcher m = HEX.matcher(s);
        StringBuffer out = new StringBuffer();
        while (m.find()) m.appendReplacement(out, ChatColor.of("#" + m.group(1)).toString());
        m.appendTail(out);
        return ChatColor.translateAlternateColorCodes('&', out.toString());
    }

    static List<String> c(List<String> list) {
        List<String> out = new ArrayList<>();
        for (String s : list) out.add(c(s));
        return out;
    }

    /** Жирный переливающийся градиент */
    static String gradient(String text, int from, int to, int shift) {
        StringBuilder out = new StringBuilder();
        int n = Math.max(1, text.length());
        for (int i = 0; i < text.length(); i++) {
            double p = ((i + shift) % (n * 2)) / (double) n;
            if (p > 1) p = 2 - p;
            int rgb = 0;
            for (int bit = 16; bit >= 0; bit -= 8) {
                int a = (from >> bit) & 255, b = (to >> bit) & 255;
                rgb |= (int) (a + (b - a) * p) << bit;
            }
            out.append(ChatColor.of(String.format("#%06x", rgb))).append(ChatColor.BOLD).append(text.charAt(i));
        }
        return out.toString();
    }
}
