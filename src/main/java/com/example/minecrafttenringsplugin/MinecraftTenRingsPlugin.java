package com.example.minecrafttenringsplugin;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** Adds the Ten Rings: the /tenrings command, their look and how they fight. */
public final class MinecraftTenRingsPlugin extends JavaPlugin implements Listener, BasicCommand {

    private static final String GIVE = "minecrafttenringsplugin.give";
    private static final List<String> WORN = List.of("count", "color", "style");

    private Rings rings;

    @Override
    public void onEnable() {
        for (String problem : Settings.load(this)) {
            getSLF4JLogger().warn("config.yml: {}", problem);
        }
        rings = new Rings(this);
        OtherArm otherArm = new OtherArm(this, rings);
        for (Listener listener : List.of(this, new Combat(), rings, otherArm, new Moves(rings::find))) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
        rings.start();
        otherArm.start();
        registerCommand("tenrings", "How you wear the Ten Rings: five or ten, color and style.", this);
        try {
            TexturePack pack = TexturePack.create();
            PackServer.start(pack, getSLF4JLogger());
            getServer().getPluginManager().registerEvents(
                    new TexturePack.Sender(this, pack, getConfig().getString("public-address", "")), this);
        } catch (IOException e) {
            getSLF4JLogger().error("The Ten Rings will look like a Heart of the Sea", e);
        }
        getLogger().info("MinecraftTenRingsPlugin enabled!");
    }

    @Override
    public void onDisable() {
        if (rings != null) {
            rings.stop();
        }
        PackServer.stop();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        RingItem.updateAll(event.getPlayer());
    }

    // ---- /tenrings count, color, style for everyone; give, reload for ops ----

    @Override
    public void execute(CommandSourceStack source, String[] args) {
        CommandSender sender = source.getSender();
        String what = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        boolean op = sender.hasPermission(GIVE);
        if (op && what.equals("reload") && args.length == 1) {
            reload(sender);
        } else if (op && what.equals("give") && args.length <= 2) {
            give(sender, args);
        } else if (WORN.contains(what) && args.length <= 2) {
            if (sender instanceof Player player) {
                wear(player, what, args.length == 2 ? args[1] : null);
            } else {
                say(sender, "Only players can do that.", false);
            }
        } else {
            say(sender, "Usage: /tenrings count <5 | 10>, /tenrings color <color>, /tenrings style <Shang-Chi | Wenwu>"
                    + (op ? ", /tenrings give [player], /tenrings reload" : ""), false);
        }
    }

    private void give(CommandSender sender, String[] args) {
        Player player = args.length == 2 ? getServer().getPlayerExact(args[1]) : sender instanceof Player self ? self : null;
        if (player == null) {
            say(sender, args.length == 2 ? "No player called " + args[1] + " is online." : "Add a player's name at the end.", false);
            return;
        }
        player.getInventory().addItem(RingItem.create()).values()
                .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
        say(sender, player.equals(sender) ? "Here you go." : player.getName() + " has the Ten Rings now.", true);
    }

    /** Changes how a player wears the rings, or without a value says how it is now. */
    private void wear(Player player, String what, String value) {
        Worn worn = rings.worn(player);
        switch (what) {
            case "count" -> {
                if (value == null) {
                    say(player, "You use " + (worn.ten ? "ten" : "five") + " rings. Change it with /tenrings count <5 | 10>", true);
                } else if (!value.equals("5") && !value.equals("10")) {
                    say(player, "It's 5 or 10.", false);
                } else if (rings.count(player, value.equals("10"))) {
                    say(player, "You use " + (worn.ten ? "ten" : "five") + " rings now.", true);
                } else {
                    say(player, "Wait for the rings to come back first.", false);
                }
            }
            case "style" -> {
                Worn.Style style = value == null ? null : Worn.Style.of(value);
                if (value == null) {
                    say(player, "Your style is " + worn.style.title + ". Change it with /tenrings style <Shang-Chi | Wenwu>", true);
                } else if (style == null) {
                    say(player, "It's Shang-Chi or Wenwu.", false);
                } else {
                    worn.style(style);
                    worn.save(player);
                    say(player, "Your style is " + style.title + " now.", true);
                }
            }
            default -> {
                String colors = String.join(", ", Worn.COLORS.keySet());
                if (value == null) {
                    player.sendMessage(Component.text("This is your color. Change it with /tenrings color <" + colors
                            + ", default, or a code like #FF8800>", TextColor.color(worn.color().asRGB())));
                    return;
                }
                try {
                    worn.color(Worn.parse(value));
                } catch (IllegalArgumentException e) {
                    say(player, "Pick one of these: " + colors + ", default, or a code like #FF8800.", false);
                    return;
                }
                worn.save(player);
                player.sendMessage(Component.text("Your rings have this color now.", TextColor.color(worn.color().asRGB())));
            }
        }
    }

    private static void say(CommandSender to, String text, boolean good) {
        to.sendMessage(Component.text(text, good ? NamedTextColor.GREEN : NamedTextColor.RED));
    }

    /** The new numbers count at once. Whatever was wrong in the file is listed; those keep their usual values. */
    private void reload(CommandSender sender) {
        List<String> problems = Settings.load(this);
        getServer().getOnlinePlayers().forEach(RingItem::updateAll);
        if (problems.isEmpty()) {
            sender.sendMessage(Component.text("Reloaded config.yml.", NamedTextColor.GREEN));
            return;
        }
        sender.sendMessage(Component.text("Reloaded config.yml, but this wasn't right:", NamedTextColor.GOLD));
        for (String problem : problems) {
            sender.sendMessage(Component.text("- " + problem, NamedTextColor.RED));
            if (!(sender instanceof ConsoleCommandSender)) {
                getSLF4JLogger().warn("config.yml: {}", problem);
            }
        }
    }

    @Override
    public Collection<String> suggest(CommandSourceStack source, String[] args) {
        String typed = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        boolean op = source.getSender().hasPermission(GIVE);
        List<String> options = new ArrayList<>();
        if (args.length <= 1) {
            options.addAll(WORN);
            if (op) {
                options.addAll(List.of("give", "reload"));
            }
        } else if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "count" -> options.addAll(List.of("5", "10"));
                case "style" -> Arrays.stream(Worn.Style.values()).forEach(style -> options.add(style.title));
                case "color" -> {
                    options.addAll(Worn.COLORS.keySet());
                    options.add("default");
                }
                case "give" -> getServer().getOnlinePlayers().stream().filter(player -> op).map(Player::getName).forEach(options::add);
                default -> {
                }
            }
        }
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).contains(typed)).toList();
    }
}
