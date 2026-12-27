package com.example.minecrafttenringsplugin;

import org.bukkit.Color;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * The numbers from config.yml: read when the plugin starts and again on /tenrings reload. The file is in the server
 * owner's units (hearts, blocks, seconds, percent); the fields here are in the code's (damage, blocks, ticks).
 */
final class Settings {

    static boolean HIT_PEACEFUL;
    static Color SHANG_CHI_COLOR;
    static Color WENWU_COLOR;

    static double MELEE_DAMAGE;
    static double MELEE_REACH;
    static int MELEE_TICKS;
    static double MELEE_KNOCKBACK;

    static double THROW_DAMAGE;
    static double THROW_RANGE;
    static int THROW_MOST;
    /** Blocks a tick. */
    static double THROW_SPEED;
    static double THROW_KNOCKBACK;
    /** For a ring that bounced into somebody else. */
    static double THROW_BOUNCE;
    /** How long rings bounce and lie around before they come back. Can be 0. */
    static int LOOSE_TICKS;

    static double CHARGED_DAMAGE;
    static double CHARGED_RANGE;
    static int CHARGE_TICKS;
    static double CHARGED_KNOCKBACK;
    static double CHARGING_WALK;
    /** For each of its five rings. */
    static double CHARGED_BOUNCE;

    static double BURST_RANGE;
    static double BURST_KNOCKBACK;
    static int BURST_COOLDOWN;

    static double DEFEND_ENERGY;
    static double DEFEND_ENERGY_FIVE;
    static double DEFEND_COST_RINGS;
    static double DEFEND_COST_OTHERS;
    static int DEFEND_COOLDOWN;

    /** For each ring. */
    static double BARRAGE_DAMAGE;
    static double BARRAGE_BOUNCE;
    static double BARRAGE_RANGE;
    static int BARRAGE_COOLDOWN;

    /** 1 is the usual strength. */
    static double DASH_POWER;
    static int DASH_COOLDOWN;
    /** How many times as strong as a dash. */
    static double WALL_PUSH;
    static int WALL_HOPS;

    private static YamlConfiguration file;
    private static YamlConfiguration defaults;
    private static List<String> problems;

    private Settings() {
    }

    /**
     * Reads config.yml. Numbers it doesn't have yet (from an older version) are added to it with their notes, keeping
     * the ones it has. Returns what was wrong with it, in plain words; those numbers keep their usual values.
     */
    static List<String> load(JavaPlugin plugin) {
        File path = new File(plugin.getDataFolder(), "config.yml");
        if (!path.exists()) {
            plugin.saveResource("config.yml", false);
        }
        try (InputStream first = plugin.getResource("config.yml"); InputStream second = plugin.getResource("config.yml")) {
            return load(path, yaml(first), yaml(second));
        } catch (IOException e) {
            throw new IllegalStateException("The plugin's own config.yml is missing", e);
        }
    }

    static YamlConfiguration yaml(InputStream in) {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    /** {@code usual} and {@code merged} are both the plugin's own file; the second one is written to. */
    static List<String> load(File path, YamlConfiguration usual, YamlConfiguration merged) {
        problems = new ArrayList<>();
        defaults = usual;
        file = new YamlConfiguration();
        try {
            file.load(path);
            addMissing(merged, path);
        } catch (IOException | InvalidConfigurationException e) {
            problems.add("config.yml couldn't be read, so nothing in it counts until it's fixed: "
                    + e.getMessage().lines().findFirst().orElse(""));
            file = defaults;
        }
        read();
        return problems;
    }

    /** Writes the plugin's own file with the server owner's numbers in it, so new numbers come with their notes. */
    private static void addMissing(YamlConfiguration merged, File path) throws IOException {
        if (defaults.getKeys(true).stream().allMatch(key -> defaults.isConfigurationSection(key) || file.contains(key))) {
            return;
        }
        for (String key : file.getKeys(true)) {
            if (!file.isConfigurationSection(key) && merged.contains(key) && !merged.isConfigurationSection(key)) {
                merged.set(key, file.get(key));
            }
        }
        Files.copy(path.toPath(), new File(path.getParentFile(), "config-before-update.yml").toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        merged.save(path);
        file = merged;
    }

    private static void read() {
        if (file.get("hit-peaceful-mobs") instanceof Boolean on) {
            HIT_PEACEFUL = on;
        } else {
            HIT_PEACEFUL = defaults.getBoolean("hit-peaceful-mobs");
            problems.add("hit-peaceful-mobs should be true or false: using " + HIT_PEACEFUL);
        }
        SHANG_CHI_COLOR = color("colors.shang-chi");
        WENWU_COLOR = color("colors.wenwu");

        MELEE_DAMAGE = number("melee.hearts", 0, 1000) * 2;
        MELEE_REACH = number("melee.reach-blocks", 0, 32);
        MELEE_TICKS = ticks("melee.seconds-between-swings", 0.05, 60);
        MELEE_KNOCKBACK = number("melee.knockback", 0, 5);

        THROW_DAMAGE = number("throw.hearts", 0, 1000) * 2;
        THROW_RANGE = number("throw.range-blocks", 1, 64);
        THROW_MOST = (int) Math.round(number("throw.rings-out", 1, 5));
        THROW_SPEED = number("throw.blocks-per-second", 5, 100) / 20;
        THROW_KNOCKBACK = number("throw.knockback", 0, 5);
        THROW_BOUNCE = number("throw.bounce-hearts", 0, 1000) * 2;
        LOOSE_TICKS = (int) Math.round(number("throw.seconds-before-coming-back", 0, 30) * 20);

        CHARGED_DAMAGE = number("charged-throw.hearts", 0, 1000) * 2;
        CHARGED_RANGE = number("charged-throw.range-blocks", 1, 64);
        CHARGE_TICKS = ticks("charged-throw.charge-seconds", 0.1, 60);
        CHARGED_KNOCKBACK = number("charged-throw.knockback", 0, 5);
        CHARGING_WALK = number("charged-throw.walking-speed-percent", 0, 100) / 100;
        CHARGED_BOUNCE = number("charged-throw.bounce-hearts", 0, 1000) * 2;

        BURST_RANGE = number("burst.range-blocks", 1, 32);
        BURST_KNOCKBACK = number("burst.knockback", 0, 5);
        BURST_COOLDOWN = ticks("burst.cooldown-seconds", 0, 600);

        DEFEND_ENERGY = number("defend.energy", 1, 10000);
        DEFEND_ENERGY_FIVE = number("defend.energy-five-rings", 1, 10000);
        DEFEND_COST_RINGS = number("defend.cost-ten-rings-hit", 0, 10000);
        DEFEND_COST_OTHERS = number("defend.cost-other-hit", 0, 10000);
        DEFEND_COOLDOWN = ticks("defend.cooldown-seconds", 0, 600);

        BARRAGE_DAMAGE = number("barrage.hearts", 0, 1000) * 2 / 10;
        BARRAGE_BOUNCE = number("barrage.bounce-hearts", 0, 1000) * 2;
        BARRAGE_RANGE = number("barrage.range-blocks", 1, 64);
        BARRAGE_COOLDOWN = ticks("barrage.cooldown-seconds", 0, 3600);

        DASH_POWER = number("dash.strength-percent", 0, 300) / 100;
        DASH_COOLDOWN = ticks("dash.cooldown-seconds", 0, 600);
        WALL_PUSH = 1 + number("dash.wall-push-extra-percent", 0, 300) / 100;
        WALL_HOPS = (int) Math.round(number("dash.wall-hops", 0, 100));
    }

    private static Color color(String key) {
        String given = String.valueOf(file.get(key)).trim();
        if (given.matches("#[0-9a-fA-F]{6}")) {
            return Color.fromRGB(Integer.parseInt(given.substring(1), 16));
        }
        String fallback = defaults.getString(key, "#FFFFFF");
        problems.add(key + " should be a color code in quotes, like '" + fallback + "': using that one");
        return Color.fromRGB(Integer.parseInt(fallback.substring(1), 16));
    }

    /** A number from the file between {@code min} and {@code max}, or the plugin's own when it isn't one. */
    private static double number(String key, double min, double max) {
        double fallback = defaults.getDouble(key);
        Object value = file.get(key);
        if (!(value instanceof Number number)) {
            problems.add(key + (value == null ? " is missing" : " should be a number") + ": using " + text(fallback));
            return fallback;
        }
        double given = number.doubleValue();
        if (given < min || given > max || Double.isNaN(given)) {
            problems.add(key + " should be from " + text(min) + " to " + text(max) + ": using " + text(fallback));
            return fallback;
        }
        return given;
    }

    private static int ticks(String key, double min, double max) {
        return (int) Math.max(1, Math.round(number(key, min, max) * 20));
    }

    // ---- Writing numbers in the item's description ----

    /** 7, 7.5 or 0.25: no ".0", and no long tails. */
    static String text(double value) {
        double rounded = Math.round(value * 100) / 100.0;
        return rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded);
    }

    /** Damage as hearts: "1 heart", "7.5 hearts". */
    static String hearts(double damage) {
        return text(damage / 2) + (damage == 2 ? " heart" : " hearts");
    }
}
