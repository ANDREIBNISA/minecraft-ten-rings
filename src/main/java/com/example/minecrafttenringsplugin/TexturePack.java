package com.example.minecrafttenringsplugin;

import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.Plugin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** The rings' look: a small download, offered when a player joins. */
record TexturePack(byte[] bytes, String sha1) {

    static TexturePack create() throws IOException {
        // Every file in the pack, listed by textures/make-textures.js.
        List<String> files = new ArrayList<>();
        try (InputStream index = TexturePack.class.getResourceAsStream("/pack/files.txt")) {
            if (index == null) {
                throw new IOException("files.txt is missing from the plugin");
            }
            new String(index.readAllBytes(), StandardCharsets.UTF_8).lines().filter(line -> !line.isBlank())
                    .forEach(files::add);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String file : files) {
                try (InputStream in = TexturePack.class.getResourceAsStream("/pack/" + file)) {
                    if (in == null) {
                        throw new IOException(file + " is missing from the plugin");
                    }
                    // Always the same date, so players only download it again when something changed.
                    ZipEntry entry = new ZipEntry(file);
                    entry.setTimeLocal(LocalDateTime.of(2000, 1, 1, 0, 0));
                    zip.putNextEntry(entry);
                    in.transferTo(zip);
                    zip.closeEntry();
                }
            }
        }
        byte[] bytes = out.toByteArray();
        try {
            return new TexturePack(bytes, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    UUID uuid() {
        return UUID.nameUUIDFromBytes((RingItem.NAMESPACE + sha1).getBytes(StandardCharsets.UTF_8));
    }

    /** Sends the pack to everyone who joins. */
    record Sender(Plugin plugin, TexturePack pack, String publicAddress) implements Listener {

        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            try {
                player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                        .packs(ResourcePackInfo.resourcePackInfo(pack.uuid(),
                                URI.create("http://" + address(player) + PackServer.path(pack)), pack.sha1()))
                        .prompt(Component.text("Download the look of the Ten Rings? It's tiny."))
                        .required(false)
                        .replace(false)
                        .build());
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Can't send the texture to " + player.getName() + ": " + e.getMessage());
            }
        }

        /** Where the player's game can reach this server: the address they joined with, unless one is set. */
        private String address(Player player) {
            if (!publicAddress.isBlank()) {
                return publicAddress.trim();
            }
            InetSocketAddress joined = player.getVirtualHost();
            if (joined == null) {
                throw new IllegalArgumentException("set public-address in config.yml");
            }
            // Mod loaders add extra text after a zero character, and some addresses end in a dot.
            String host = joined.getHostString().split("\0", 2)[0].replaceFirst("\\.$", "");
            return (host.contains(":") ? "[" + host + "]" : host) + ":" + joined.getPort();
        }

        @EventHandler
        public void onStatus(PlayerResourcePackStatusEvent event) {
            if (!event.getID().equals(pack.uuid())) {
                return;
            }
            switch (event.getStatus()) {
                case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> plugin.getLogger().warning(
                        "The texture didn't load for " + event.getPlayer().getName() + " (" + event.getStatus()
                                + "). See public-address in config.yml.");
                default -> { }
            }
        }
    }
}
