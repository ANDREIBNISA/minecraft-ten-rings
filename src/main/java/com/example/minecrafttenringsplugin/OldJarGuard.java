package com.example.minecrafttenringsplugin;

import net.kyori.adventure.text.logger.slf4j.ComponentLogger;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Stops the server when more than one version of this plugin is in the plugins folder. With several,
 * Paper picks one of them by itself, and it may well be the old one.
 * Runs while the server is starting, before any world is loaded.
 */
public final class OldJarGuard {

    private static final String PLUGIN_NAME = "MinecraftTenRingsPlugin";

    private record Jar(Path path, String version, long modified) { }

    private OldJarGuard() {
    }

    /** Moves every jar of this plugin except the newest out of the way, then stops the server if there were any. */
    public static void check(Path pluginsFolder, Path dataFolder, ComponentLogger logger) {
        List<Jar> jars = findJars(pluginsFolder, logger);
        if (jars.size() < 2) {
            return;
        }
        jars.sort(Comparator.comparing(Jar::version, OldJarGuard::compareVersions).thenComparingLong(Jar::modified));
        Jar newest = jars.removeLast();

        logger.error("==================== SERVER STOPPED ====================");
        logger.error("More than one version of {} is in the plugins folder.", PLUGIN_NAME);
        logger.error("Keeping the newest: {} (version {})", newest.path().getFileName(), newest.version());
        boolean allMoved = true;
        for (Jar old : jars) {
            try {
                Path folder = Files.createDirectories(dataFolder.resolve("old-jars"));
                // Not ending in .jar, so nothing can load it from there by accident.
                Files.move(old.path(), folder.resolve(old.path().getFileName() + ".old"), StandardCopyOption.REPLACE_EXISTING);
                logger.error("Moved the old one away: {} (version {})", old.path().getFileName(), old.version());
            } catch (IOException e) {
                allMoved = false;
                logger.error("DELETE THIS FILE YOURSELF: {} (version {})", old.path(), old.version());
            }
        }
        logger.error(allMoved ? "Fixed. Start the server again." : "Delete the file(s) above, then start the server again.");
        logger.error("No worlds were touched.");
        logger.error("========================================================");
        System.exit(1);
    }

    private static List<Jar> findJars(Path pluginsFolder, ComponentLogger logger) {
        List<Jar> jars = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(pluginsFolder, "*.jar")) {
            for (Path file : files) {
                String version = versionIfOurs(file);
                if (version != null) {
                    jars.add(new Jar(file, version, Files.getLastModifiedTime(file).toMillis()));
                }
            }
        } catch (IOException e) {
            logger.warn("Couldn't check the plugins folder for old versions", e);
        }
        return jars;
    }

    /** The jar's version if it is this plugin, otherwise null. */
    private static String versionIfOurs(Path file) {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            ZipEntry info = zip.getEntry("paper-plugin.yml");
            if (info == null) {
                info = zip.getEntry("plugin.yml");
            }
            if (info == null) {
                return null;
            }
            String name = "";
            String version = "0";
            try (BufferedReader in = new BufferedReader(
                    new InputStreamReader(zip.getInputStream(info), StandardCharsets.UTF_8))) {
                for (String line; (line = in.readLine()) != null; ) {
                    if (line.startsWith("name:")) {
                        name = value(line);
                    } else if (line.startsWith("version:")) {
                        version = value(line);
                    }
                }
            }
            return name.equals(PLUGIN_NAME) ? version : null;
        } catch (IOException e) {
            return null; // Not a readable jar, so Paper can't load it either.
        }
    }

    private static String value(String line) {
        return line.substring(line.indexOf(':') + 1).replace("'", "").replace("\"", "").trim();
    }

    /** Compares number by number, so 1.5.10 is newer than 1.5.9. */
    private static int compareVersions(String a, String b) {
        return Arrays.compare(numbers(a), numbers(b));
    }

    private static int[] numbers(String version) {
        return Arrays.stream(version.split("\\D+")).filter(s -> !s.isEmpty()).mapToInt(Integer::parseInt).toArray();
    }
}
