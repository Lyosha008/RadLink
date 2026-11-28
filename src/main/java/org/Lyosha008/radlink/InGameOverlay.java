package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class InGameOverlay {

    public static class InGameElement {
        final int x;
        final int y;
        final ResourceLocation texture;
        final JsonElement text;
        final int textureWidth;
        final int textureHeight;

        InGameElement(int x, int y, ResourceLocation texture, JsonElement text, int textureWidth, int textureHeight) {
            this.x = x;
            this.y = y;
            this.texture = texture;
            this.text = text;
            this.textureWidth = textureWidth;
            this.textureHeight = textureHeight;
        }
    }

    private static final List<InGameElement> elements = new ArrayList<>();
    private static final Map<ResourceLocation, int[]> textureSizes = new HashMap<>();
    private static final Set<ResourceLocation> dynamicTextures = new HashSet<>();
    private static Path cachedWorldDir = null;

    public static void reloadCustomGuis() {
        Minecraft minecraft = Minecraft.getInstance();
        for (ResourceLocation texture : dynamicTextures) {
            minecraft.getTextureManager().release(texture);
        }
        dynamicTextures.clear();
        textureSizes.clear();
        elements.clear();
        cachedWorldDir = null;
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        Path worldDir = resolveWorldDir();
        if (worldDir == null) return;

        if (cachedWorldDir == null || !cachedWorldDir.equals(worldDir)) {
            cachedWorldDir = worldDir;
            elements.clear();
            textureSizes.clear();
            loadInGameElements(worldDir);
        }

        if (elements.isEmpty()) return;

        GuiGraphics graphics = event.getGuiGraphics();
        int screenHeight = mc.getWindow().getGuiScaledHeight();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        for (InGameElement elem : elements) {
            int drawX = elem.x;
            int drawY = screenHeight - elem.y;

            if (drawY < 0) drawY = 0;
            if (drawX < 0) drawX = 0;

            if (elem.texture != null) {
                graphics.blit(
                    elem.texture,
                    drawX,drawY,
                    elem.textureWidth, elem.textureHeight,
                    0.0F, 0.0F,
                    elem.textureWidth, elem.textureHeight,
                    elem.textureWidth, elem.textureHeight
                );
                drawX += elem.textureWidth + 4;
            }

            if (elem.text != null) {
                String resolvedText = TextJoiner.join(elem.text, part -> ClientTextResolver.resolve(part, mc.player));
                if (!resolvedText.isEmpty()) {
                    graphics.drawString(
                        mc.font,
                        resolvedText,
                        drawX, drawY + 4,
                        0xFFFFFFFF,
                        false
                    );
                }
            }
        }

        RenderSystem.disableBlend();
    }

    private static Path resolveWorldDir() {
        Path gameDir = Minecraft.getInstance().gameDirectory.toPath();

        String configTarget = StartupContentPack.getConfiguredServerAddress();
        if (!configTarget.isEmpty()) {
            Path worldPath = StartupContentPack.getLocalWorldContentDirectory(gameDir, configTarget);
            if (worldPath != null && Files.isDirectory(worldPath)) {
                return worldPath;
            }
        }

        Path worldDataDir = Radlink.resolveWorldDataDir();
        if (worldDataDir != null) return worldDataDir;

        if (StartupContentPack.isRemoteTargetSelected()) {
            Path downloaded = StartupContentPack.getDownloadedDirectory();
            if (downloaded != null) return downloaded;
        }

        Path savesDir = gameDir.resolve("saves");
        if (Files.exists(savesDir)) {
            try (var stream = Files.list(savesDir)) {
                return stream.filter(Files::isDirectory)
                    .max((p1, p2) -> Long.compare(p1.toFile().lastModified(), p2.toFile().lastModified()))
                    .map(p -> p.resolve("radlink"))
                    .orElse(null);
            } catch (Exception ignored) {}
        }
        return null;
    }

    private static void loadInGameElements(Path worldDir) {
        System.out.println("[RadLink] Загрузка in_game элементов из: " + worldDir.toAbsolutePath());
        Path menuJsonFile = worldDir.resolve("menu_background.json");
        if (!Files.exists(menuJsonFile)) {
            System.out.println("[RadLink] menu_background.json не найден");
            return;
        }

        try (Reader reader = Files.newBufferedReader(menuJsonFile, StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();

            if (!json.has("in_game") || !json.get("in_game").isJsonArray()) return;

            JsonArray inGameArray = json.getAsJsonArray("in_game");
            for (JsonElement elem : inGameArray) {
                if (!elem.isJsonObject()) continue;
                JsonObject obj = elem.getAsJsonObject();

                int x = obj.has("x") ? obj.get("x").getAsInt() : 0;
                int y = obj.has("y") ? obj.get("y").getAsInt() : 0;
                JsonElement text = obj.has("text") ? obj.get("text") : null;
                String image = obj.has("image") ? obj.get("image").getAsString() : null;

                ResourceLocation texture = null;
                int texW = 16;
                int texH = 16;

                if (image != null && !image.isEmpty()) {
                    System.out.println("[RadLink] Загрузка текстуры in_game: " + image);
                    texture = registerOrGetTexture(worldDir, image, "ingame_" + image.replace("/", "_"));
                    if (texture != null) {
                        System.out.println("[RadLink] Текстура загружена: " + texture + " размер " + texW + "x" + texH);
                        int[] size = textureSizes.get(texture);
                        if (size != null) {
                            texW = size[0];
                            texH = size[1];
                        }
                    } else {
                        System.out.println("[RadLink] Текстура вернула null");
                    }
                }

                elements.add(new InGameElement(x, y, texture, text, texW, texH));
            }
        } catch (Exception e) {
            System.err.println("[RadLink] Ошибка загрузки in_game элементов: " + e.getMessage());
        }
    }

    private static ResourceLocation registerOrGetTexture(Path worldDir, String textureStr, String uniqueKey) {
        if (textureStr == null || textureStr.isEmpty()) return null;

        if (textureStr.contains(":") && !textureStr.startsWith("assets/")) {
            return new ResourceLocation(textureStr);
        }

        if (worldDir != null) {
            System.out.println("[RadLink] Поиск текстуры: " + textureStr + " в " + worldDir.toAbsolutePath());
            String filename = textureStr;
            if (filename.contains("/")) {
                filename = filename.substring(filename.lastIndexOf('/') + 1);
            }

            Path imagePath = worldDir.resolve(textureStr);
            if (!Files.exists(imagePath)) {
                imagePath = worldDir.resolve(filename);
            }
            if (!Files.exists(imagePath) && !textureStr.contains("/") && !textureStr.contains("\\")) {
                imagePath = worldDir.resolve("assets").resolve("radlink").resolve("textures").resolve("gui").resolve(filename);
            }

            if (Files.exists(imagePath)) {
                try (InputStream is = Files.newInputStream(imagePath)) {
                    NativeImage nativeImage = NativeImage.read(is);
                    int imageWidth = nativeImage.getWidth();
                    int imageHeight = nativeImage.getHeight();
                    DynamicTexture dynamicTexture = new DynamicTexture(nativeImage);
                    System.out.println("[RadLink] Загружена текстура in_game: " + imagePath.toAbsolutePath());
                    ResourceLocation registered = Minecraft.getInstance().getTextureManager()
                        .register("radlink_ingame_" + uniqueKey, dynamicTexture);
                    dynamicTextures.add(registered);
                    textureSizes.put(registered, new int[]{imageWidth, imageHeight});
                    return registered;
                } catch (Exception e) {
                    System.err.println("[RadLink] Ошибка чтения текстуры in_game: " + e.getMessage());
                }
            } else {
                System.err.println("[RadLink] Текстура in_game не найдена: " + imagePath.toAbsolutePath());
            }
        }
        return null;
    }
}
