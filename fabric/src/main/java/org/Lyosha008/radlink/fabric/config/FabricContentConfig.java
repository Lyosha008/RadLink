package org.Lyosha008.radlink.fabric.config;

import net.fabricmc.loader.api.FabricLoader;
import org.Lyosha008.radlink.fabric.FabricContentSync;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class FabricContentConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/Fabric");
    private static final Path CONFIG_FILE = FabricLoader.getInstance().getConfigDir().resolve("radlink-fabric.properties");
    private static Boolean menuBackgroundEnabledCache;

    private FabricContentConfig() {}

    public static Path getContentDirectory() {
        String serverAddress = getServerAddress();
        if (!serverAddress.isBlank()) {
            Path cachedContent = FabricContentSync.getCachedContentDirectory(serverAddress);
            if (cachedContent != null) {
                LOGGER.info("Using synchronized Fabric content for server '{}': {}", serverAddress,
                    cachedContent.toAbsolutePath());
                return cachedContent;
            }
            LOGGER.warn("No synchronized Fabric content cache is available for server '{}'.", serverAddress);
            return null;
        }
        return getConfiguredContentDirectory();
    }

    public static synchronized Path getConfiguredContentDirectory() {
        Properties properties = loadProperties();
        if (properties == null) {
            return null;
        }

        String configuredDirectory = properties.getProperty("contentDirectory", "").trim();
        if (configuredDirectory.isEmpty()) {
            LOGGER.info("No Fabric contentDirectory configured; custom definitions are not registered.");
            return null;
        }

        Path contentDirectory;
        try {
            contentDirectory = Path.of(configuredDirectory).toAbsolutePath().normalize();
        } catch (RuntimeException exception) {
            LOGGER.error("Invalid Fabric contentDirectory: {}", configuredDirectory, exception);
            return null;
        }
        if (!Files.isDirectory(contentDirectory)) {
            LOGGER.error("Fabric contentDirectory does not exist: {}", contentDirectory);
            return null;
        }
        return contentDirectory;
    }

    public static synchronized String getConfiguredContentDirectoryValue() {
        Properties properties = loadProperties();
        return properties == null ? "" : properties.getProperty("contentDirectory", "").trim();
    }

    public static synchronized String getServerAddress() {
        Properties properties = loadProperties();
        return properties == null ? "" : properties.getProperty("serverAddress", "").trim();
    }

    public static synchronized boolean isMenuBackgroundEnabled() {
        if (menuBackgroundEnabledCache != null) {
            return menuBackgroundEnabledCache;
        }
        Properties properties = loadProperties();
        menuBackgroundEnabledCache = properties != null
            && Boolean.parseBoolean(properties.getProperty("menuBackgroundEnabled", "false"));
        return menuBackgroundEnabledCache;
    }

    public static synchronized boolean isCreativeTabEnabled() {
        Properties properties = loadProperties();
        return properties != null && Boolean.parseBoolean(properties.getProperty("creativeTabEnabled", "false"));
    }

    public static synchronized void setServerAddress(String address) throws IOException {
        Properties properties = loadProperties();
        if (properties == null) {
            throw new IOException("Unable to load Fabric content configuration.");
        }
        properties.setProperty("serverAddress", address.trim());
        saveProperties(properties);
    }

    public static synchronized void saveSettings(String contentDirectory, String serverAddress,
                                                 boolean menuBackgroundEnabled, boolean creativeTabEnabled)
        throws IOException {
        Properties properties = loadProperties();
        if (properties == null) {
            throw new IOException("Unable to load Fabric content configuration.");
        }
        properties.setProperty("contentDirectory", contentDirectory.trim());
        properties.setProperty("serverAddress", serverAddress.trim());
        properties.setProperty("menuBackgroundEnabled", Boolean.toString(menuBackgroundEnabled));
        properties.setProperty("creativeTabEnabled", Boolean.toString(creativeTabEnabled));
        saveProperties(properties);
        menuBackgroundEnabledCache = menuBackgroundEnabled;
    }

    private static void saveProperties(Properties properties) throws IOException {
        Files.createDirectories(CONFIG_FILE.getParent());
        Path temporaryFile = CONFIG_FILE.resolveSibling(CONFIG_FILE.getFileName() + ".tmp");
        try (var writer = Files.newBufferedWriter(temporaryFile, StandardCharsets.UTF_8)) {
            properties.store(writer, "RadLink Fabric content configuration");
        }
        try {
            Files.move(temporaryFile, CONFIG_FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException exception) {
            Files.move(temporaryFile, CONFIG_FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Properties loadProperties() {
        Properties properties = new Properties();
        try {
            Files.createDirectories(CONFIG_FILE.getParent());
            if (Files.notExists(CONFIG_FILE)) {
                Files.writeString(CONFIG_FILE,
                    "# Absolute path to the server's radlink data folder (items.json, blocks.json, mobs.json, assets/).\n"
                        + "contentDirectory=\n"
                        + "# Optional multiplayer server address; RadLink fills this after the first sync.\n"
                        + "serverAddress=\n"
                        + "# Enable menu_background.json customization on the title screen.\n"
                        + "menuBackgroundEnabled=false\n"
                        + "# Show the RadLink creative tab (requires a game restart after changing).\n"
                        + "creativeTabEnabled=false\n",
                    StandardCharsets.UTF_8);
                LOGGER.info("Created {}. Set contentDirectory for local content, or connect to a server to sync it.",
                    CONFIG_FILE.toAbsolutePath());
                return properties;
            }
            try (Reader reader = Files.newBufferedReader(CONFIG_FILE, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        } catch (IOException exception) {
            LOGGER.error("Unable to read Fabric content configuration {}", CONFIG_FILE.toAbsolutePath(), exception);
            return null;
        }
        return properties;
    }
}