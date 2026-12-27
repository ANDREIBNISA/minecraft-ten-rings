package com.example.minecrafttenringsplugin;

import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** How a player wears the rings: five or ten, whose style, and which color. Kept with the player. */
final class Worn {

    /** Only a look: both hurt the same. */
    enum Style {
        /** Warm and flowing: smooth trails, and the rings lag a little behind. */
        SHANG_CHI("Shang-Chi"),
        /** Cold and sharp: lightning, and a charged throw spins like a buzz saw. */
        WENWU("Wenwu");

        final String title;

        Style(String title) {
            this.title = title;
        }

        static Style of(String name) {
            for (Style style : values()) {
                if (style.title.equalsIgnoreCase(name)) {
                    return style;
                }
            }
            return null;
        }
    }

    static final Map<String, Color> COLORS = new LinkedHashMap<>();

    static {
        COLORS.put("gold", Color.fromRGB(0xFFAA2B));
        COLORS.put("blue", Color.fromRGB(0x4FA8FF));
        COLORS.put("red", Color.fromRGB(0xF0403E));
        COLORS.put("green", Color.fromRGB(0x6FC22A));
        COLORS.put("purple", Color.fromRGB(0x8B7BFF));
        COLORS.put("white", Color.fromRGB(0xF2F4FF));
    }

    private static final NamespacedKey COUNT = new NamespacedKey(RingItem.NAMESPACE, "count");
    private static final NamespacedKey STYLE = new NamespacedKey(RingItem.NAMESPACE, "style");
    private static final NamespacedKey COLOR = new NamespacedKey(RingItem.NAMESPACE, "color");

    boolean ten = true;
    Style style = Style.SHANG_CHI;
    /** Null: the style's own. */
    private Color chosen;

    static Worn of(Player player) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        Worn worn = new Worn();
        worn.ten = data.getOrDefault(COUNT, PersistentDataType.INTEGER, 10) != 5;
        Style style = Style.of(data.getOrDefault(STYLE, PersistentDataType.STRING, ""));
        worn.style = style == null ? Style.SHANG_CHI : style;
        Integer color = data.get(COLOR, PersistentDataType.INTEGER);
        worn.chosen = color == null ? null : Color.fromRGB(color & 0xFFFFFF);
        return worn;
    }

    void save(Player player) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        data.set(COUNT, PersistentDataType.INTEGER, ten ? 10 : 5);
        data.set(STYLE, PersistentDataType.STRING, style.title);
        if (chosen == null) {
            data.remove(COLOR);
        } else {
            data.set(COLOR, PersistentDataType.INTEGER, chosen.asRGB());
        }
    }

    boolean calm() {
        return style == Style.SHANG_CHI;
    }

    Color color() {
        return chosen != null ? chosen : calm() ? Settings.SHANG_CHI_COLOR : Settings.WENWU_COLOR;
    }

    /** A style brings its own color. */
    void style(Style style) {
        this.style = style;
        chosen = null;
    }

    void color(Color color) {
        chosen = color;
    }

    /** One of the names, "default" for null, or a code like #FF8800. Throws when it's none of them. */
    static Color parse(String text) {
        String name = text.toLowerCase(Locale.ROOT);
        if (name.equals("default")) {
            return null;
        }
        if (COLORS.containsKey(name)) {
            return COLORS.get(name);
        }
        if (name.matches("#[0-9a-f]{6}")) {
            return Color.fromRGB(Integer.parseInt(name.substring(1), 16));
        }
        throw new IllegalArgumentException(text);
    }
}
