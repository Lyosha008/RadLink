package org.Lyosha008.radlink.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.Lyosha008.radlink.TextJoiner;
import org.Lyosha008.radlink.fabric.config.FabricContentConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class FabricHudOverlay {
    private record Element(int x, int y, JsonElement text, ResourceLocation texture, int textureWidth,
                           int textureHeight) {}

    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/FabricHud");
    private static final List<Element> ELEMENTS = new ArrayList<>();
    private static final Set<ResourceLocation> DYNAMIC_TEXTURES = new HashSet<>();
    private static Path loadedContentDirectory;
    private static Path resolvedContentDirectory;
    private static long lastDirectoryCheckNanos;

    private FabricHudOverlay() {}

    public static void register() {
        HudRenderCallback.EVENT.register((graphics, tickDelta) -> render(Minecraft.getInstance(), graphics));
    }

    public static void reload() {
        Minecraft minecraft = Minecraft.getInstance();
        for (ResourceLocation texture : DYNAMIC_TEXTURES) minecraft.getTextureManager().release(texture);
        DYNAMIC_TEXTURES.clear();
        ELEMENTS.clear();
        loadedContentDirectory = null;
        resolvedContentDirectory = null;
        lastDirectoryCheckNanos = 0L;
    }

    private static void render(Minecraft minecraft, GuiGraphics graphics) {
        if (minecraft.player == null) return;
        Path contentDirectory = resolveContentDirectory();
        if (contentDirectory == null) return;
        if (!contentDirectory.equals(loadedContentDirectory)) {
            loadedContentDirectory = contentDirectory;
            loadElements(contentDirectory, minecraft);
        }
        if (ELEMENTS.isEmpty()) return;

        int screenHeight = minecraft.getWindow().getGuiScaledHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (Element element : ELEMENTS) {
            int x = Math.max(0, element.x());
            int y = Math.max(0, screenHeight - element.y());
            if (element.texture() != null) {
                graphics.blit(element.texture(), x, y, element.textureWidth(), element.textureHeight(),
                    0.0F, 0.0F, element.textureWidth(), element.textureHeight(),
                    element.textureWidth(), element.textureHeight());
                x += element.textureWidth() + 4;
            }
            if (element.text() != null) {
                String text = TextJoiner.join(element.text(), FabricDynamicText::resolve);
                if (!text.isEmpty()) graphics.drawString(minecraft.font, text, x, y + 4, 0xFFFFFFFF, false);
            }
        }
        RenderSystem.disableBlend();
    }

    private static Path resolveContentDirectory() {
        long now = System.nanoTime();
        if (now - lastDirectoryCheckNanos >= 1_000_000_000L) {
            Path contentDirectory = FabricContentConfig.getContentDirectory();
            resolvedContentDirectory = contentDirectory == null ? null : contentDirectory.toAbsolutePath().normalize();
            lastDirectoryCheckNanos = now;
        }
        return resolvedContentDirectory;
    }

    private static void loadElements(Path contentDirectory, Minecraft minecraft) {
        Path config = contentDirectory.resolve("menu_background.json");
        if (!Files.isRegularFile(config)) return;
        try (var reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) return;
            JsonElement overlay = parsed.getAsJsonObject().get("in_game");
            if (overlay == null || !overlay.isJsonArray()) return;
            for (JsonElement element : overlay.getAsJsonArray()) {
                if (!element.isJsonObject()) continue;
                JsonObject object = element.getAsJsonObject();
                int x = object.has("x") ? object.get("x").getAsInt() : 0;
                int y = object.has("y") ? object.get("y").getAsInt() : 0;
                JsonElement text = object.get("text");
                String image = object.has("image") ? object.get("image").getAsString() : null;
                Texture texture = loadTexture(contentDirectory, image, minecraft);
                ELEMENTS.add(new Element(x, y, text, texture == null ? null : texture.location(),
                    texture == null ? 16 : texture.width(), texture == null ? 16 : texture.height()));
            }
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Unable to load Fabric HUD config from {}.", config, exception);
        }
    }

    private static Texture loadTexture(Path contentDirectory, String image, Minecraft minecraft) {
        if (image == null || image.isBlank()) return null;
        if (image.contains(":") && !image.startsWith("assets/")) {
            ResourceLocation location = ResourceLocation.tryParse(image);
            return location == null ? null : new Texture(location, 16, 16);
        }

        String fileName = image.substring(image.lastIndexOf('/') + 1);
        Path imagePath = contentDirectory.resolve(image).normalize();
        if (!imagePath.startsWith(contentDirectory) || Files.isSymbolicLink(imagePath)
            || !Files.isRegularFile(imagePath)) {
            imagePath = contentDirectory.resolve(fileName).normalize();
        }
        if (!imagePath.startsWith(contentDirectory) || Files.isSymbolicLink(imagePath)
            || !Files.isRegularFile(imagePath)) return null;

        try (InputStream input = Files.newInputStream(imagePath)) {
            NativeImage nativeImage = NativeImage.read(input);
            int width = nativeImage.getWidth();
            int height = nativeImage.getHeight();
            String textureName = "hud_" + Integer.toUnsignedString(imagePath.toString().hashCode(), 16);
            ResourceLocation location = minecraft.getTextureManager().register(textureName,
                new DynamicTexture(nativeImage));
            DYNAMIC_TEXTURES.add(location);
            return new Texture(location, width, height);
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Unable to load Fabric HUD image {}.", imagePath, exception);
            return null;
        }
    }

    private record Texture(ResourceLocation location, int width, int height) {}
}