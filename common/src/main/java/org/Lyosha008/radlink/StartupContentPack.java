package org.Lyosha008.radlink;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.FileSystem;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.CipherOutputStream;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class StartupContentPack {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final String CACHE_EXTENSION = ".radlinkcache";
    private static final String ENCRYPTED_CACHE_PREFIX = "radlinkcache-v4:";
    private static final String CACHE_METADATA_ENTRY = "META-INF/radlink-cache.properties";
    private static final String LEGACY_CACHE_HEADER = "radlinkcache-v1";
    private static final byte[] CACHE_MAGIC = {'R', 'L', 'C', '2'};
    private static final String HASH_FILE = ".radlink-content-hash";
    private static final String CURRENT_FILE = "current.txt";
    private static final String LEGACY_PACK_DIRECTORY_PATTERN = "pack-[a-f0-9]{64}-[a-f0-9-]{36}";
    private static final int MAX_HEADER_FIELD_SIZE = 1024;
    private static final int MAX_CACHES = 3;
    private static final int GCM_NONCE_SIZE = 12;
    private static final int GCM_TAG_SIZE_BITS = 128;
    private static final String CACHE_KEY_FILE = "radlink-cache.key";

    private static Path downloadedDirectory;
    private static FileSystem downloadedFileSystem;
    private static Path decryptedCacheFile;
    private static Path activeCacheFile;
    private static String manifestHash;
    private static boolean remoteTargetSelected;

    private StartupContentPack() {}

    public static void loadBeforeRegistries() {
        downloadedDirectory = null;
        manifestHash = null;
        remoteTargetSelected = false;

        if (FMLEnvironment.dist != net.minecraftforge.api.distmarker.Dist.CLIENT) {
            LOGGER.info("[RadLink] Startup resource selection skipped: running on server.");
            return;
        }

        cleanupLegacyRuntimeDirectory();
        String target = getConfiguredServerAddress();
        if (target.isBlank()) {
            LOGGER.warn("[RadLink] No serverOrWorldName configured; no remote resource cache will be selected before registries.");
            return;
        }

        Path gameDir = FMLPaths.GAMEDIR.get();
        Path selectedLocalWorld = getConfiguredLocalWorldContentDirectory(gameDir, target);
        if (selectedLocalWorld != null) {
            LOGGER.info("[RadLink] Using local world resource directory instead of server cache: {}",
                selectedLocalWorld.toAbsolutePath());
            return;
        }

        remoteTargetSelected = true;
        Path cacheRoot = getCacheRoot();
        cleanupStagingDirectories(cacheRoot);
        LOGGER.info("[RadLink] Selecting single-file resource cache for '{}': {}",
            target, cacheRoot.toAbsolutePath());

        try {
            Path cachedPack = findCachedPack(cacheRoot, target);
            if (cachedPack != null) {
                cleanupLegacyCache(target);
                enforceCacheLimit(cacheRoot, cachedPack);
                return;
            }

            if (loadLegacyCache(target)) {
                LOGGER.info("[RadLink] Loaded a legacy RadLink cache; it will be migrated to the single-file format.");
                publishDownloadedPack(target, UUID.randomUUID(), manifestHash, downloadedDirectory);
                cleanupLegacyCache(target);
                return;
            }

            LOGGER.warn("[RadLink] No valid cache for '{}'; server content must be synchronized first.", target);
        } catch (IOException e) {
            LOGGER.error("[RadLink] Failed to select downloaded resource cache: {}", e.getMessage(), e);
        }
    }

    public static Path getDownloadedDirectory() {
        return downloadedDirectory;
    }

    public static String getManifestHash() {
        return manifestHash;
    }

    public static boolean isRemoteTargetSelected() {
        return remoteTargetSelected;
    }

    public static String getConfiguredServerAddress() {
        Path configFile = FMLPaths.CONFIGDIR.get().resolve("radlink-client.toml");
        if (Files.isRegularFile(configFile)) {
            try (Reader reader = Files.newBufferedReader(configFile, StandardCharsets.UTF_8)) {
                CommentedConfig config = new TomlParser().parse(reader);
                String address = config.get("Menu Settings.serverOrWorldName");
                if (address == null || address.isBlank()) {
                    address = config.get("NeoForge.serverOrWorldName");
                }
                return address == null ? "" : address.trim();
            } catch (IOException | RuntimeException e) {
                LOGGER.error("[RadLink] Failed to read early serverOrWorldName configuration: {}", e.getMessage(), e);
            }
        }

        try {
            return RadlinkConfig.SERVER_OR_WORLD_NAME.get().trim();
        } catch (IllegalStateException e) {
            return "";
        }
    }

    static Path createStagingDirectory(String serverAddress, UUID transferId) throws IOException {
        Path cacheRoot = getCacheRoot();
        Files.createDirectories(cacheRoot);
        return Files.createTempDirectory(cacheRoot, ".incoming-" + transferId + "-");
    }

    static void publishDownloadedPack(
        String serverAddress,
        UUID transferId,
        String contentHash,
        Path stagingDirectory
    ) throws IOException {
        LOGGER.info("[RadLink] Saving verified server pack as a single ZIP cache: transfer={}, hash={}, staging={}",
            transferId, contentHash, stagingDirectory.toAbsolutePath());
        Path cacheRoot = getCacheRoot();
        Files.createDirectories(cacheRoot);
        Path tempFile = Files.createTempFile(cacheRoot, ".incoming-", ".tmp");
        Path cacheFile = null;
        try {
            writeCompactCache(tempFile, serverAddress, contentHash, stagingDirectory);
            cacheFile = createCacheFilePath(cacheRoot, contentHash);
            moveAtomically(tempFile, cacheFile);
        } finally {
            Files.deleteIfExists(tempFile);
        }

        enforceCacheLimit(cacheRoot, cacheFile);
        mountCacheFile(cacheFile);
        manifestHash = contentHash;
        deleteTree(stagingDirectory);
        if (FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT
            && addressesMatch(getConfiguredServerAddress(), serverAddress)) {
            remoteTargetSelected = true;
        }
        LOGGER.info("[RadLink] Single-file cache saved and mounted directly: {} ({} bytes).",
            cacheFile.toAbsolutePath(), Files.size(cacheFile));
    }

    static boolean addressesMatch(String configuredAddress, String actualAddress) {
        if (hasExplicitPort(configuredAddress)) {
            return normalizeAddress(configuredAddress).equals(normalizeAddress(actualAddress));
        }
        return getAddressHost(configuredAddress).equalsIgnoreCase(getAddressHost(actualAddress));
    }

    private static Path findCachedPack(Path cacheRoot, String target) throws IOException {
        if (Files.notExists(cacheRoot)) {
            return null;
        }
        List<Path> caches;
        try (var entries = Files.list(cacheRoot)) {
            caches = entries.filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().endsWith(CACHE_EXTENSION))
                .sorted(Comparator.comparingLong(StartupContentPack::lastModified).reversed())
                .toList();
        }

        for (Path cacheFile : caches) {
            FileSystem cacheFileSystem = null;
            Path decryptedFile = null;
            try {
                if (!isEncryptedCache(cacheFile)) {
                    migrateCacheFile(cacheFile);
                }
                decryptedFile = decryptCacheFile(cacheFile);
                CacheHeader header = readCacheHeader(decryptedFile);
                if (!addressesMatch(target, header.serverAddress)) {
                    Files.deleteIfExists(decryptedFile);
                    continue;
                }
                cacheFileSystem = FileSystems.newFileSystem(decryptedFile);
                Path cacheRootPath = cacheFileSystem.getPath("/");
                List<RadlinkNetwork.FileEntry> files = readCacheManifest(cacheRootPath);
                String actualHash = calculateManifestHash(files);
                if (!actualHash.equals(header.contentHash)) {
                    throw new IOException("Cached RadLink content hash does not match");
                }
                downloadedFileSystem = cacheFileSystem;
                decryptedCacheFile = decryptedFile;
                downloadedDirectory = cacheRootPath;
                activeCacheFile = cacheFile;
                manifestHash = actualHash;
                registerTemporaryCacheCleanup(cacheFileSystem, decryptedFile);
                LOGGER.info("[RadLink] Encrypted single-file cache verified: path={}, hash={}, files={}.",
                    cacheFile.toAbsolutePath(), actualHash, files.size());
                return cacheFile;
            } catch (IOException | RuntimeException e) {
                if (cacheFileSystem != null && cacheFileSystem.isOpen()) {
                    try {
                        cacheFileSystem.close();
                    } catch (IOException closeError) {
                        e.addSuppressed(closeError);
                    }
                }
                if (decryptedFile != null && !decryptedFile.equals(decryptedCacheFile)) {
                    Files.deleteIfExists(decryptedFile);
                }
                LOGGER.warn("[RadLink] Ignoring invalid RadLink cache {}: {}",
                    cacheFile.toAbsolutePath(), e.getMessage());
            }
        }
        return null;
    }

    private static CacheHeader readCacheHeader(Path cacheFile) throws IOException {
        try (ZipFile zip = new ZipFile(cacheFile.toFile())) {
            ZipEntry metadata = zip.getEntry(CACHE_METADATA_ENTRY);
            if (metadata == null || metadata.getSize() > 4096) {
                throw new IOException("RadLink cache metadata is missing");
            }
            String metadataText;
            try (InputStream input = zip.getInputStream(metadata)) {
                metadataText = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
            String[] fields = metadataText.split("\n", -1);
            if (fields.length < 4 || !"radlinkcache-v3".equals(fields[0])
                || !fields[2].matches("[a-f0-9]{64}")) {
                throw new IOException("Invalid RadLink cache metadata");
            }
            String address;
            try {
                address = new String(Base64.getUrlDecoder().decode(fields[1]), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                throw new IOException("Invalid server address in RadLink cache", e);
            }
            if (address.isBlank() || address.getBytes(StandardCharsets.UTF_8).length > MAX_HEADER_FIELD_SIZE) {
                throw new IOException("Invalid server address in RadLink cache");
            }
            return new CacheHeader(address, fields[2], false);
        }
    }

    private static CacheHeader readLegacyCacheHeader(InputStream input) throws IOException {
        byte[] prefix = input.readNBytes(CACHE_MAGIC.length);
        if (prefix.length != CACHE_MAGIC.length) {
            throw new IOException("Incomplete RadLink cache header");
        }
        if (java.util.Arrays.equals(prefix, CACHE_MAGIC)) {
            int addressLengthHigh = input.read();
            int addressLengthLow = input.read();
            if (addressLengthHigh < 0 || addressLengthLow < 0) {
                throw new IOException("Incomplete RadLink cache header");
            }
            int addressLength = (addressLengthHigh << 8) | addressLengthLow;
            if (addressLength == 0 || addressLength > MAX_HEADER_FIELD_SIZE) {
                throw new IOException("Invalid server address in RadLink cache");
            }
            byte[] addressBytes = input.readNBytes(addressLength);
            byte[] hashBytes = input.readNBytes(32);
            if (addressBytes.length != addressLength || hashBytes.length != 32) {
                throw new IOException("Incomplete RadLink cache header");
            }
            return new CacheHeader(new String(addressBytes, StandardCharsets.UTF_8),
                HexFormat.of().formatHex(hashBytes), false);
        }

        if (input instanceof PushbackInputStream pushbackInput) {
            pushbackInput.unread(prefix);
        } else {
            throw new IOException("Unsupported RadLink cache format");
        }
        String magic = readHeaderField(input);
        String encodedAddress = readHeaderField(input);
        String hash = readHeaderField(input);
        if (!LEGACY_CACHE_HEADER.equals(magic) || !hash.matches("[a-f0-9]{64}")) {
            throw new IOException("Invalid RadLink cache header");
        }
        String address;
        try {
            address = new String(Base64.getUrlDecoder().decode(encodedAddress), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid server address in RadLink cache", e);
        }
        return new CacheHeader(address, hash, true);
    }

    private static String readHeaderField(InputStream input) throws IOException {
        byte[] field = new byte[MAX_HEADER_FIELD_SIZE];
        int length = 0;
        int value;
        while ((value = input.read()) != -1 && value != '|') {
            if (value > 0x7f || length == field.length) {
                throw new IOException("Invalid or oversized RadLink cache header");
            }
            field[length++] = (byte) value;
        }
        if (value != '|' || length == 0) {
            throw new IOException("Incomplete RadLink cache header");
        }
        return new String(field, 0, length, StandardCharsets.US_ASCII);
    }

    private static List<RadlinkNetwork.FileEntry> readCacheManifest(Path root) throws IOException {
        List<RadlinkNetwork.FileEntry> files = new ArrayList<>();
        long totalSize = 0;
        try (var entries = Files.walk(root)) {
            for (Path file : entries.filter(Files::isRegularFile).toList()) {
                String relativePath = root.relativize(file).toString().replace('\\', '/');
                if (relativePath.equals(CACHE_METADATA_ENTRY) || relativePath.equals(HASH_FILE)) {
                    continue;
                }
                long size = Files.size(file);
                totalSize += size;
                if (!isSafeRelativePath(relativePath) || relativePath.equals(CACHE_METADATA_ENTRY)
                    || size > RadlinkNetwork.MAX_FILE_SIZE
                    || totalSize > RadlinkNetwork.MAX_TOTAL_SIZE || files.size() >= RadlinkNetwork.MAX_FILES) {
                    throw new IOException("Invalid or oversized file in RadLink cache: " + relativePath);
                }
                files.add(new RadlinkNetwork.FileEntry(relativePath, size, hashFile(file)));
            }
        }
        if (files.isEmpty()) {
            throw new IOException("RadLink cache archive contains no content");
        }
        files.sort(Comparator.comparing(RadlinkNetwork.FileEntry::path));
        return files;
    }

    private static boolean isZipFile(Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file)) {
            return input.read() == 'P' && input.read() == 'K';
        }
    }

    private static boolean isEncryptedCache(Path file) throws IOException {
        byte[] expected = ENCRYPTED_CACHE_PREFIX.getBytes(StandardCharsets.US_ASCII);
        try (InputStream input = Files.newInputStream(file)) {
            return java.util.Arrays.equals(input.readNBytes(expected.length), expected);
        }
    }

    private static void migrateCacheFile(Path cacheFile) throws IOException {
        if (!isZipFile(cacheFile)) {
            migrateLegacyCache(cacheFile);
        }

        CacheHeader header = readCacheHeader(cacheFile);
        Path encryptedFile = Files.createTempFile(cacheFile.getParent(), ".encrypt-", ".tmp");
        try {
            try (FileSystem legacyFileSystem = FileSystems.newFileSystem(cacheFile)) {
                Path root = legacyFileSystem.getPath("/");
                List<RadlinkNetwork.FileEntry> files = readCacheManifest(root);
                if (!calculateManifestHash(files).equals(header.contentHash)) {
                    throw new IOException("Legacy cache content hash does not match");
                }
                writeCompactCache(encryptedFile, header.serverAddress, header.contentHash, root);
            }
            moveReplacing(encryptedFile, cacheFile);
            LOGGER.info("[RadLink] Encrypted an existing plaintext cache: {}", cacheFile.toAbsolutePath());
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(encryptedFile);
            throw e;
        }
    }

    private static Path decryptCacheFile(Path cacheFile) throws IOException {
        if (Files.size(cacheFile) > RadlinkNetwork.MAX_TOTAL_SIZE * 2L + 1024 * 1024) {
            throw new IOException("Encrypted RadLink cache exceeds the allowed size");
        }
        Path decryptedFile = Files.createTempFile("radlink-cache-", ".zip");
        decryptedFile.toFile().deleteOnExit();
        try (InputStream fileInput = new BufferedInputStream(Files.newInputStream(cacheFile))) {
            byte[] expectedPrefix = ENCRYPTED_CACHE_PREFIX.getBytes(StandardCharsets.US_ASCII);
            if (!java.util.Arrays.equals(fileInput.readNBytes(expectedPrefix.length), expectedPrefix)) {
                throw new IOException("Invalid encrypted RadLink cache prefix");
            }
            InputStream decoded = Base64.getDecoder().wrap(fileInput);
            byte[] nonce = decoded.readNBytes(GCM_NONCE_SIZE);
            if (nonce.length != GCM_NONCE_SIZE) {
                throw new IOException("Incomplete encrypted RadLink cache");
            }
            Cipher cipher = createCacheCipher(Cipher.DECRYPT_MODE, nonce);
            long total = 0;
            try (OutputStream output = new BufferedOutputStream(Files.newOutputStream(decryptedFile))) {
                byte[] buffer = new byte[RadlinkNetwork.MAX_CHUNK_SIZE];
                int count;
                while ((count = decoded.read(buffer)) != -1) {
                    total += count;
                    if (total > RadlinkNetwork.MAX_TOTAL_SIZE * 2L + 1024 * 1024) {
                        throw new IOException("Encrypted RadLink cache exceeds the allowed size");
                    }
                    byte[] plaintext = cipher.update(buffer, 0, count);
                    if (plaintext != null) {
                        output.write(plaintext);
                    }
                }
                try {
                    byte[] finalPlaintext = cipher.doFinal();
                    if (finalPlaintext.length > RadlinkNetwork.MAX_TOTAL_SIZE + 1024 * 1024) {
                        throw new IOException("Decrypted RadLink cache exceeds the allowed size");
                    }
                    output.write(finalPlaintext);
                } catch (java.security.GeneralSecurityException e) {
                    throw new IOException("RadLink cache authentication failed", e);
                }
            }
            return decryptedFile;
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(decryptedFile);
            throw e;
        }
    }

    private static Cipher createCacheCipher(int mode, byte[] nonce) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(getCacheEncryptionKey(), "AES"),
                new GCMParameterSpec(GCM_TAG_SIZE_BITS, nonce));
            return cipher;
        } catch (java.security.GeneralSecurityException e) {
            throw new IOException("Could not initialize RadLink cache encryption", e);
        }
    }

    private static byte[] getCacheEncryptionKey() throws IOException {
        Path keyFile = FMLPaths.CONFIGDIR.get().resolve(CACHE_KEY_FILE);
        if (Files.isRegularFile(keyFile)) {
            return readCacheEncryptionKey(keyFile);
        }

        Files.createDirectories(keyFile.getParent());
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        Path temporaryKey = Files.createTempFile(keyFile.getParent(), ".radlink-key-", ".tmp");
        try {
            Files.writeString(temporaryKey, Base64.getEncoder().encodeToString(key), StandardCharsets.US_ASCII);
            try {
                moveAtomically(temporaryKey, keyFile);
                LOGGER.info("[RadLink] Generated local AES cache key at {}.", keyFile.toAbsolutePath());
                return key;
            } catch (FileAlreadyExistsException e) {
                return readCacheEncryptionKey(keyFile);
            }
        } finally {
            Files.deleteIfExists(temporaryKey);
        }
    }

    private static byte[] readCacheEncryptionKey(Path keyFile) throws IOException {
        try {
            byte[] key = Base64.getDecoder().decode(Files.readString(keyFile, StandardCharsets.US_ASCII).trim());
            if (key.length != 32) {
                throw new IOException("Invalid RadLink cache key length");
            }
            return key;
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid RadLink cache key file", e);
        }
    }

    private static void migrateLegacyCache(Path cacheFile) throws IOException {
        Path tempFile = Files.createTempFile(cacheFile.getParent(), ".migrate-", ".tmp");
        try (PushbackInputStream input = new PushbackInputStream(
                 new BufferedInputStream(Files.newInputStream(cacheFile)), CACHE_MAGIC.length);
             OutputStream output = new BufferedOutputStream(Files.newOutputStream(tempFile))) {
             CacheHeader header = readLegacyCacheHeader(input);
             InputStream archive = header.base64Archive ? Base64.getDecoder().wrap(input) : input;
            List<RadlinkNetwork.FileEntry> files = new ArrayList<>();
            Set<String> seenPaths = new HashSet<>();
            long totalSize = 0;
            try (ZipOutputStream zip = new ZipOutputStream(new NonClosingOutputStream(output))) {
                writeCacheMetadata(zip, header.serverAddress, header.contentHash);
                try (ZipInputStream oldZip = new ZipInputStream(archive)) {
                    ZipEntry entry;
                    byte[] buffer = new byte[RadlinkNetwork.MAX_CHUNK_SIZE];
                    while ((entry = oldZip.getNextEntry()) != null) {
                        String relativePath = entry.getName();
                        if (entry.isDirectory() || !isSafeRelativePath(relativePath)
                            || !seenPaths.add(relativePath) || files.size() >= RadlinkNetwork.MAX_FILES) {
                            throw new IOException("Invalid file path in legacy RadLink cache");
                        }
                        MessageDigest digest = newSha256();
                        long size = 0;
                        zip.putNextEntry(new ZipEntry(relativePath));
                        int count;
                        while ((count = oldZip.read(buffer)) != -1) {
                            size += count;
                            totalSize += count;
                            if (size > RadlinkNetwork.MAX_FILE_SIZE || totalSize > RadlinkNetwork.MAX_TOTAL_SIZE) {
                                throw new IOException("Legacy RadLink cache exceeds the allowed size");
                            }
                            digest.update(buffer, 0, count);
                            zip.write(buffer, 0, count);
                        }
                        zip.closeEntry();
                        files.add(new RadlinkNetwork.FileEntry(relativePath, size,
                            HexFormat.of().formatHex(digest.digest())));
                        oldZip.closeEntry();
                    }
                }
            }
            if (!calculateManifestHash(files).equals(header.contentHash)) {
                throw new IOException("Legacy RadLink cache content hash does not match");
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(tempFile);
            throw e;
        }
        Files.move(tempFile, cacheFile, StandardCopyOption.REPLACE_EXISTING);
        LOGGER.info("[RadLink] Migrated legacy cache file in place: {}", cacheFile.toAbsolutePath());
    }

    private static void writeCacheMetadata(ZipOutputStream zip, String serverAddress, String contentHash)
        throws IOException {
        byte[] address = serverAddress.getBytes(StandardCharsets.UTF_8);
        String metadata = "radlinkcache-v3\n"
            + Base64.getUrlEncoder().withoutPadding().encodeToString(address) + "\n"
            + contentHash + "\n";
        zip.putNextEntry(new ZipEntry(CACHE_METADATA_ENTRY));
        zip.write(metadata.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void writeCompactCache(Path cacheFile, String serverAddress, String contentHash, Path source)
        throws IOException {
        if (!contentHash.matches("[a-f0-9]{64}") || !Files.isDirectory(source)) {
            throw new IOException("Invalid RadLink cache source");
        }
        List<Path> paths;
        try (var entries = Files.walk(source)) {
            paths = entries.filter(Files::isRegularFile)
                .filter(path -> !path.getFileName().toString().equals(HASH_FILE))
                .sorted(Comparator.comparing(path -> source.relativize(path).toString().replace('\\', '/')))
                .toList();
        }
        if (paths.isEmpty() || paths.size() > RadlinkNetwork.MAX_FILES) {
            throw new IOException("Invalid number of files in RadLink cache");
        }

        List<RadlinkNetwork.FileEntry> manifest = new ArrayList<>(paths.size());
        long totalSize = 0;
        for (Path path : paths) {
            String relativePath = source.relativize(path).toString().replace('\\', '/');
            long size = Files.size(path);
            totalSize += size;
            if (!isSafeRelativePath(relativePath) || size > RadlinkNetwork.MAX_FILE_SIZE
                || totalSize > RadlinkNetwork.MAX_TOTAL_SIZE) {
                throw new IOException("Invalid file in RadLink cache source: " + relativePath);
            }
            manifest.add(new RadlinkNetwork.FileEntry(relativePath, size, hashFile(path)));
        }
        if (!calculateManifestHash(manifest).equals(contentHash)) {
            throw new IOException("RadLink cache source changed after it was verified");
        }

        byte[] address = serverAddress.getBytes(StandardCharsets.UTF_8);
        if (address.length == 0 || address.length > MAX_HEADER_FIELD_SIZE) {
            throw new IOException("Invalid RadLink cache server address");
        }
        byte[] nonce = new byte[GCM_NONCE_SIZE];
        new SecureRandom().nextBytes(nonce);
        Cipher cipher = createCacheCipher(Cipher.ENCRYPT_MODE, nonce);
        try (OutputStream output = new BufferedOutputStream(Files.newOutputStream(cacheFile))) {
            output.write(ENCRYPTED_CACHE_PREFIX.getBytes(StandardCharsets.US_ASCII));
            OutputStream encoded = Base64.getEncoder().wrap(new NonClosingOutputStream(output));
            encoded.write(nonce);
            try (ZipOutputStream zip = new ZipOutputStream(new CipherOutputStream(encoded, cipher))) {
                writeCacheMetadata(zip, serverAddress, contentHash);
                byte[] buffer = new byte[RadlinkNetwork.MAX_CHUNK_SIZE];
                for (int index = 0; index < paths.size(); index++) {
                    Path path = paths.get(index);
                    String relativePath = manifest.get(index).path();
                    zip.putNextEntry(new ZipEntry(relativePath));
                    try (InputStream fileInput = Files.newInputStream(path)) {
                        int count;
                        while ((count = fileInput.read(buffer)) != -1) {
                            zip.write(buffer, 0, count);
                        }
                    }
                    zip.closeEntry();
                }
            }
        }
    }

    private static boolean loadLegacyCache(String target) throws IOException {
        Path legacyRoot = getLegacyServerCacheRoot(target);
        Path currentFile = legacyRoot.resolve(CURRENT_FILE);
        if (Files.notExists(currentFile)) {
            return false;
        }
        String directoryName = Files.readString(currentFile, StandardCharsets.UTF_8).trim();
        if (!directoryName.matches(LEGACY_PACK_DIRECTORY_PATTERN)) {
            throw new IOException("Invalid legacy RadLink cache pointer");
        }
        Path packDirectory = legacyRoot.resolve(directoryName).normalize();
        if (!packDirectory.startsWith(legacyRoot.normalize()) || !Files.isDirectory(packDirectory)) {
            throw new IOException("Legacy RadLink cache directory is missing");
        }
        String cachedHash = Files.readString(packDirectory.resolve(HASH_FILE), StandardCharsets.UTF_8).trim();
        String expectedHash = directoryName.substring("pack-".length(), "pack-".length() + 64);
        if (!cachedHash.equals(expectedHash)) {
            throw new IOException("Legacy RadLink cache hash does not match");
        }
        downloadedDirectory = packDirectory;
        manifestHash = cachedHash;
        return true;
    }

    private static void cleanupLegacyCache(String target) {
        Path legacyRoot = getLegacyServerCacheRoot(target);
        if (Files.notExists(legacyRoot)) {
            return;
        }
        try (var entries = Files.list(legacyRoot)) {
            for (Path entry : entries.toList()) {
                String name = entry.getFileName().toString();
                if (name.equals(CURRENT_FILE) || name.matches(LEGACY_PACK_DIRECTORY_PATTERN)) {
                    deleteTree(entry);
                }
            }
            Files.deleteIfExists(legacyRoot);
            LOGGER.info("[RadLink] Removed migrated directory-based cache for '{}'.", target);
        } catch (IOException e) {
            LOGGER.warn("[RadLink] Could not remove legacy RadLink cache for '{}': {}", target, e.getMessage());
        }
    }

    private static Path createCacheFilePath(Path cacheRoot, String contentHash) throws IOException {
        String timestamp = java.time.LocalDateTime.now()
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS"));
        Path candidate = cacheRoot.resolve(timestamp + "-" + contentHash.substring(0, 8) + CACHE_EXTENSION);
        int suffix = 1;
        while (Files.exists(candidate)) {
            candidate = cacheRoot.resolve(timestamp + "-" + contentHash.substring(0, 8) + "-" + suffix++
                + CACHE_EXTENSION);
        }
        return candidate;
    }

    private static void enforceCacheLimit(Path cacheRoot, Path newestCache) throws IOException {
        List<Path> caches;
        try (var entries = Files.list(cacheRoot)) {
            caches = entries.filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().endsWith(CACHE_EXTENSION))
                .sorted(Comparator.comparingLong(StartupContentPack::lastModified))
                .toList();
        }
        int removeCount = Math.max(0, caches.size() - MAX_CACHES);
        for (Path cache : caches) {
            if (removeCount == 0) {
                break;
            }
            if (cache.equals(newestCache) || cache.equals(activeCacheFile)) {
                continue;
            }
            Files.deleteIfExists(cache);
            LOGGER.info("[RadLink] Removed oldest cache file: {}", cache.getFileName());
            removeCount--;
        }
        if (removeCount > 0) {
            throw new IOException("Could not remove enough old RadLink cache files");
        }
    }

    private static long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            LOGGER.warn("[RadLink] Could not read cache file timestamp for {}: {}", path, e.getMessage());
            return Long.MIN_VALUE;
        }
    }

    private static void cleanupStagingDirectories(Path cacheRoot) {
        if (Files.notExists(cacheRoot)) {
            return;
        }
        try (var entries = Files.list(cacheRoot)) {
            for (Path entry : entries.toList()) {
                String name = entry.getFileName().toString();
                if (Files.isDirectory(entry) && name.startsWith(".incoming-")) {
                    deleteTree(entry);
                }
            }
        } catch (IOException e) {
            LOGGER.warn("[RadLink] Could not clean incomplete cache transfers: {}", e.getMessage());
        }
    }

    private static void cleanupLegacyRuntimeDirectory() {
        Path legacyRuntimeRoot = getCacheRoot().getParent().resolve("runtime");
        if (Files.exists(legacyRuntimeRoot)) {
            deleteTree(legacyRuntimeRoot);
        }
    }

    private static Path getCacheRoot() {
        return FMLPaths.GAMEDIR.get().resolve("radlink").resolve("cache").normalize();
    }

    private static void mountCacheFile(Path cacheFile) throws IOException {
        Path plaintextArchive = decryptCacheFile(cacheFile);
        FileSystem fileSystem;
        try {
            fileSystem = FileSystems.newFileSystem(plaintextArchive);
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(plaintextArchive);
            throw e;
        }
        downloadedFileSystem = fileSystem;
        decryptedCacheFile = plaintextArchive;
        downloadedDirectory = fileSystem.getPath("/");
        activeCacheFile = cacheFile;
        registerTemporaryCacheCleanup(fileSystem, plaintextArchive);
    }

    private static void registerTemporaryCacheCleanup(FileSystem fileSystem, Path plaintextArchive) {
        plaintextArchive.toFile().deleteOnExit();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                fileSystem.close();
                Files.deleteIfExists(plaintextArchive);
            } catch (IOException e) {
                LOGGER.warn("[RadLink] Could not remove temporary decrypted cache archive: {}", e.getMessage());
            }
        }, "RadLink cache cleanup"));
    }

    private static Path getLegacyServerCacheRoot(String serverAddress) {
        String safeName = getAddressHost(serverAddress).replaceAll("[^a-zA-Z0-9_\\-]", "_");
        return FMLPaths.GAMEDIR.get().resolve("radlink").resolve("servers").resolve(safeName).normalize();
    }

    static Path getLocalWorldContentDirectory(Path gameDir, String worldName) {
        if (worldName == null || worldName.isBlank()) {
            return null;
        }

        try {
            Path name = Path.of(worldName);
            if (name.isAbsolute() || name.getNameCount() != 1) {
                return null;
            }

            Path savesDirectory = gameDir.resolve("saves").normalize();
            Path worldDirectory = savesDirectory.resolve(name).normalize();
            if (!worldDirectory.startsWith(savesDirectory) || worldDirectory.equals(savesDirectory)) {
                return null;
            }
            return worldDirectory.resolve("radlink");
        } catch (InvalidPathException e) {
            return null;
        }
    }

    static Path getConfiguredLocalWorldContentDirectory(Path gameDir, String target) {
        if (target == null || target.isBlank()) {
            return null;
        }

        Path localWorld = getLocalWorldContentDirectory(gameDir, target);
        if (localWorld != null && Files.isDirectory(localWorld)) {
            return localWorld;
        }

        String safeName = target.replaceAll("[^a-zA-Z0-9_\\-]", "_");
        Path sanitizedLocalWorld = getLocalWorldContentDirectory(gameDir, safeName);
        return sanitizedLocalWorld != null && Files.isDirectory(sanitizedLocalWorld)
            ? sanitizedLocalWorld : null;
    }

    static Path resolveConfiguredContentDirectory(Path gameDir, String target, Path remoteCacheDirectory) {
        if (target == null || target.isBlank()) {
            return null;
        }

        Path localWorld = getConfiguredLocalWorldContentDirectory(gameDir, target);
        return localWorld != null ? localWorld : remoteCacheDirectory;
    }

    private static boolean isSafeRelativePath(String value) {
        if (value == null || value.isBlank() || value.length() > 512
            || value.startsWith("/") || value.contains("\\") || value.contains(":")) {
            return false;
        }
        for (String segment : value.split("/", -1)) {
            if (segment.isBlank() || segment.equals(".") || segment.equals("..")
                || segment.chars().anyMatch(Character::isISOControl)) {
                return false;
            }
        }
        try {
            Path path = Path.of(value).normalize();
            return !path.isAbsolute() && !path.startsWith("..");
        } catch (InvalidPathException e) {
            return false;
        }
    }

    private static String calculateManifestHash(List<RadlinkNetwork.FileEntry> entries) {
        MessageDigest digest = newSha256();
        for (RadlinkNetwork.FileEntry entry : entries.stream()
            .sorted(Comparator.comparing(RadlinkNetwork.FileEntry::path)).toList()) {
            digest.update(entry.path().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(ByteBuffer.allocate(Long.BYTES).putLong(entry.size()).array());
            digest.update(HexFormat.of().parseHex(entry.sha256()));
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String hashFile(Path path) throws IOException {
        MessageDigest digest = newSha256();
        try (InputStream input = Files.newInputStream(path)) {
            byte[] buffer = new byte[RadlinkNetwork.MAX_CHUNK_SIZE];
            int count;
            while ((count = input.read(buffer)) != -1) {
                digest.update(buffer, 0, count);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private static void deleteTree(Path path) {
        if (path == null || Files.notExists(path)) {
            return;
        }
        try (var entries = Files.walk(path)) {
            for (Path entry : entries.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(entry);
            }
        } catch (IOException e) {
            LOGGER.warn("[RadLink] Could not remove temporary cache path {}: {}", path, e.getMessage());
        }
    }

    private static boolean hasExplicitPort(String address) {
        if (address == null || address.isBlank()) {
            return false;
        }
        String normalized = address.trim();
        int closingBracket = normalized.startsWith("[") ? normalized.indexOf(']') : -1;
        if (closingBracket >= 0) {
            return normalized.length() > closingBracket + 2
                && normalized.charAt(closingBracket + 1) == ':'
                && isNumericPort(normalized.substring(closingBracket + 2));
        }
        int firstColon = normalized.indexOf(':');
        return firstColon >= 0 && firstColon == normalized.lastIndexOf(':')
            && isNumericPort(normalized.substring(firstColon + 1));
    }

    private static String getAddressHost(String address) {
        if (address == null) {
            return "";
        }
        String normalized = address.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalized.startsWith("[")) {
            int closingBracket = normalized.indexOf(']');
            if (closingBracket > 0) {
                return normalized.substring(0, closingBracket + 1);
            }
        }
        int firstColon = normalized.indexOf(':');
        if (firstColon >= 0 && firstColon == normalized.lastIndexOf(':')
            && isNumericPort(normalized.substring(firstColon + 1))) {
            return normalized.substring(0, firstColon);
        }
        return normalized;
    }

    private static boolean isNumericPort(String value) {
        return !value.isEmpty() && value.chars().allMatch(Character::isDigit);
    }

    private static String normalizeAddress(String address) {
        if (address == null) {
            return "";
        }
        String normalized = address.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalized.isEmpty()) {
            return "";
        }
        if (normalized.startsWith("[")) {
            int closingBracket = normalized.indexOf(']');
            if (closingBracket > 0) {
                return normalized.indexOf(':', closingBracket) >= 0 ? normalized : normalized + ":25565";
            }
        }
        long colons = normalized.chars().filter(character -> character == ':').count();
        if (colons == 0) {
            return normalized + ":25565";
        }
        if (colons > 1) {
            return "[" + normalized + "]:25565";
        }
        return normalized;
    }

    private static void moveAtomically(Path source, Path destination) throws IOException {
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, destination);
        }
    }

    private static void moveReplacing(Path source, Path destination) throws IOException {
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private record CacheHeader(String serverAddress, String contentHash, boolean base64Archive) {}

    private static final class NonClosingOutputStream extends OutputStream {
        private final OutputStream delegate;

        private NonClosingOutputStream(OutputStream delegate) {
            this.delegate = delegate;
        }

        @Override
        public void write(int value) throws IOException {
            delegate.write(value);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            delegate.write(bytes, offset, length);
        }

        @Override
        public void flush() throws IOException {
            delegate.flush();
        }

        @Override
        public void close() throws IOException {
            delegate.flush();
        }
    }
}
