package org.Lyosha008.radlink.fabric;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import org.Lyosha008.radlink.fabric.config.FabricContentConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class FabricClientContentPacks {
    private static volatile String requiredPackId;

    private FabricClientContentPacks() {}

    public static boolean activateResources(Minecraft client, Path contentDirectory, String serverAddress)
        throws IOException {
        String packName = FabricContentPacks.clientPackName(serverAddress);
        Path resourcePacks = FabricLoader.getInstance().getGameDir().resolve("resourcepacks").toAbsolutePath().normalize();
        Files.createDirectories(resourcePacks);
        Path target = resourcePacks.resolve(packName).normalize();
        if (!target.startsWith(resourcePacks)) {
            throw new IOException("Invalid RadLink resource pack destination.");
        }

        FabricContentPacks.InstallResult installed = FabricContentPacks.installPack(contentDirectory, "assets", target,
            SharedConstants.RESOURCE_PACK_FORMAT, "RadLink server resources");
        List<String> selectedPacks = client.options.resourcePacks;
        String packId = "file/" + packName;
        requiredPackId = installed.available() ? packId : null;
        boolean optionsChanged = selectedPacks.removeIf(id -> FabricContentPacks.isManagedPackId(id)
            && !id.equals(packId));
        if (installed.available()) {
            if (!selectedPacks.contains(packId)) {
                optionsChanged |= selectedPacks.add(packId);
            }
        } else {
            optionsChanged |= selectedPacks.remove(packId);
        }
        if (optionsChanged) {
            client.options.save();
        }
        return installed.changed() || optionsChanged;
    }

    public static boolean isRequiredPack(String packId) {
        if (!FabricContentPacks.isManagedPackId(packId)) {
            return false;
        }

        String required = requiredPackId;
        if (required == null) {
            Path contentDirectory = FabricContentConfig.getContentDirectory();
            if (contentDirectory == null) {
                return false;
            }
            required = "file/" + FabricContentPacks.clientPackName(FabricContentConfig.getServerAddress());
            requiredPackId = required;
        }
        return required.equals(packId);
    }

    public static boolean deactivateManagedResources(Minecraft client) {
        requiredPackId = null;
        boolean optionsChanged = client.options.resourcePacks.removeIf(FabricContentPacks::isManagedPackId);
        if (optionsChanged) client.options.save();
        return optionsChanged;
    }
}