package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import java.io.InputStream;
import java.io.Reader;
import java.lang.reflect.Field;
import java.net.URI;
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
public class ClientMenuHandler {
    private static final String CUSTOM_BUTTON_HOVER_GROUP = "__radlink_hover_group";
    private static final List<ResourceLocation> animationFrames = new ArrayList<>();
    private static JsonObject buttonsConfig = null;
    private static JsonArray customButtonsJson = null;
    private static int currentFrameIndex = 0;
    private static long lastFrameTime = 0;
    private static int backgroundFps = 10;
    private static long frameDelayNanos = 100_000_000L;
    private static double referenceGuiScale = 3.0;
    private static Path activeWorldDir = null;
    private static final Map<ResourceLocation, int[]> textureSizes = new HashMap<>();
    private static final Set<ResourceLocation> dynamicTextures = new HashSet<>();

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof TitleScreen screen) {
            try {
                if (!RadlinkConfig.IS_MENU_CHANGE.get()) {
                    return;
                }
            } catch (Exception ignored) {return;}

            try {
                Field splashField = ObfuscationReflectionHelper.findField(TitleScreen.class, "splash");
                splashField.setAccessible(true);
                splashField.set(screen, null);
            } catch (Exception ignored) {}

            loadBackgroundFromWorldConfig();
            double uiScale = getMenuUiScaleFactor(screen);

            if (buttonsConfig != null) {
                for (var child : new ArrayList<>(screen.children())) {
                    if (child instanceof AbstractWidget widget) {
                        String buttonKey = getButtonIdentifier(widget);

                        if (buttonKey != null && buttonsConfig.has(buttonKey)) {
                            JsonElement btnElement = buttonsConfig.get(buttonKey);
                            if (shouldHideButton(btnElement)) {
                                widget.visible = false;
                                widget.active = false;
                                continue;
                            }

                            if (btnElement.isJsonObject()) {
                                JsonObject cfg = btnElement.getAsJsonObject();

                                int x = cfg.has("x") ? scaleMenuValue(cfg.get("x").getAsInt(), uiScale) : widget.getX();
                                int y = cfg.has("y") ? scaleMenuValue(cfg.get("y").getAsInt(), uiScale) : widget.getY();
                                int w = cfg.has("width") ? scaleMenuValue(cfg.get("width").getAsInt(), uiScale) : widget.getWidth();
                                int h = cfg.has("height") ? scaleMenuValue(cfg.get("height").getAsInt(), uiScale) : widget.getHeight();

                                widget.visible = false;
                                widget.active = false;

                                List<ResourceLocation> normalFrames = loadButtonFrames(cfg, "frames", null, buttonKey);
                                List<ResourceLocation> hoverFrames = loadButtonFrames(cfg, "hover_frames", "hoverFrames", buttonKey + "_hover");

                                if (cfg.has("texture")) {
                                    if (normalFrames == null) {
                                        String texPath = cfg.get("texture").getAsString();
                                        ResourceLocation texNormal = registerOrGetTexture(activeWorldDir, texPath, buttonKey);

                                        if (texNormal == null) {
                                            texNormal = new ResourceLocation(texPath.contains(":") ? texPath : "radlink:" + texPath);
                                        }
                                        normalFrames = List.of(texNormal);
                                    }

                                    if (hoverFrames == null && (cfg.has("textureHover") || cfg.has("hover_texture"))) {
                                        String hoverPath=cfg.has("textureHover")?cfg.get("textureHover").getAsString() :
                                                                                 cfg.get("hover_texture").getAsString();

                                        ResourceLocation loadedHover = registerOrGetTexture(activeWorldDir, hoverPath, buttonKey + "_hover");
                                        if (loadedHover == null) {
                                            loadedHover = new ResourceLocation(hoverPath.contains(":") ? hoverPath : "radlink:" + hoverPath);
                                        }
                                        hoverFrames = List.of(loadedHover);
                                    }
                                } else if (normalFrames == null && hoverFrames != null) {
                                    normalFrames = hoverFrames;
                                }

                                if (normalFrames != null) {
                                    final List<ResourceLocation> finalNormalFrames = normalFrames;
                                    final List<ResourceLocation> finalHoverFrames = hoverFrames;
                                    final int buttonFps = getButtonFps(cfg);
                                    final boolean drawText = shouldDrawButtonText(cfg, finalNormalFrames, finalHoverFrames);

                                    int texSrcW = getJsonInt(cfg, "textureWidth", "texture_width", textureDefaultWidth(finalNormalFrames.get(0)));
                                    int texSrcH = getJsonInt(cfg,"textureHeight","texture_height",textureDefaultHeight(finalNormalFrames.get(0)));

                                    event.addListener(new AbstractWidget(x, y, w, h, widget.getMessage()) {
                                        @Override
                                        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                                            RenderSystem.enableBlend();
                                            RenderSystem.defaultBlendFunc();

                                            ResourceLocation textureToDraw=pickFrame(finalNormalFrames,finalHoverFrames,this.isHoveredOrFocused(),buttonFps);
                                            if (textureToDraw != null) {
                                                graphics.blit(
                                                    textureToDraw,
                                                    this.getX(), this.getY(),
                                                    this.width, this.height,
                                                    0.0F, 0.0F,
                                                    texSrcW, texSrcH,
                                                    texSrcW, texSrcH
                                                );
                                            }

                                            if (drawText) {
                                                graphics.drawCenteredString(
                                                    Minecraft.getInstance().font,
                                                    this.getMessage(),
                                                    this.getX() + this.width / 2,
                                                    this.getY() + (this.height - 8) / 2,
                                                    this.isHoveredOrFocused() ? 0xFFFF16 : 0xFFFFFF
                                                );
                                            }
                                        }

                                        @Override
                                        public void onClick(double mouseX, double mouseY) {
                                            if (widget instanceof Button originalBtn) {
                                                originalBtn.onPress();
                                            }
                                        }

                                        @Override
                                        protected void updateWidgetNarration(NarrationElementOutput output) {}
                                    });
                                } else {
                                    event.addListener(new AbstractWidget(x, y, w, h, widget.getMessage()) {
                                        @Override
                                        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                                            int color = this.isHoveredOrFocused() ? 0xFFFF16 : 0xFFFFFF;

                                            graphics.drawCenteredString(
                                                Minecraft.getInstance().font,
                                                this.getMessage(),
                                                this.getX() + this.width / 2,
                                                this.getY() + (this.height - 8) / 2,
                                                color
                                            );
                                        }

                                        @Override
                                        public void onClick(double mouseX, double mouseY) {
                                            if (widget instanceof Button originalBtn) {
                                                originalBtn.onPress();
                                            }
                                        }

                                        @Override
                                        protected void updateWidgetNarration(NarrationElementOutput output) {}
                                    });
                                }
                            }
                            else if ("realms".equals(buttonKey) || "accessibility".equals(buttonKey) || "language".equals(buttonKey)) {
                                widget.visible = false;
                                widget.active = false;
                            }
                        }
                    }
                }
            }

            if (customButtonsJson != null) {
                List<JsonObject> expandedCustomButtons = expandCustomButtonGroups(customButtonsJson);
                Map<String, List<ButtonBounds>> customButtonHoverBounds = collectCustomButtonHoverBounds(
                    expandedCustomButtons,
                    uiScale
                );
                int customIndex = 0;
                for (JsonObject btnObj : expandedCustomButtons) {

                    if (shouldHideButton(btnObj)) {
                        continue;
                    }

                    String text = getCustomButtonText(btnObj);
                    ButtonBounds bounds = getCustomButtonBounds(btnObj, text, uiScale);
                    int x = bounds.x();
                    int y = bounds.y();
                    int w = bounds.width();
                    int h = bounds.height();
                    String url = btnObj.has("url") ? btnObj.get("url").getAsString() : null;
                    boolean textOnlyGroupLabel = isTextOnlyGroupLabel(btnObj);
                    String hoverGroupId = btnObj.has(CUSTOM_BUTTON_HOVER_GROUP)
                        ? btnObj.get(CUSTOM_BUTTON_HOVER_GROUP).getAsString()
                        : null;

                    List<ResourceLocation> normalFrames = loadButtonFrames(btnObj, "frames", null, "custom_" + customIndex);
                    List<ResourceLocation>hoverFrames=loadButtonFrames(btnObj,"hover_frames","hoverFrames","custom_"+customIndex+"_hover");

                    if (btnObj.has("texture")) {
                        if (normalFrames == null) {
                            String texPath = btnObj.get("texture").getAsString();
                            ResourceLocation texNormal = registerOrGetTexture(activeWorldDir, texPath, "custom_" + customIndex);

                            if (texNormal == null) {
                                texNormal = new ResourceLocation(texPath.contains(":") ? texPath : "radlink:" + texPath);
                            }
                            normalFrames = List.of(texNormal);
                        }

                        if (hoverFrames == null && (btnObj.has("textureHover") || btnObj.has("hover_texture"))) {
                            String hoverPath = btnObj.has("textureHover") ? btnObj.get("textureHover").getAsString() :
                                                                            btnObj.get("hover_texture").getAsString();

                            ResourceLocation loadedHover = registerOrGetTexture(activeWorldDir, hoverPath, "custom_" + customIndex + "_hover");
                            if (loadedHover == null) {
                                loadedHover = new ResourceLocation(hoverPath.contains(":") ? hoverPath : "radlink:" + hoverPath);
                            }
                            hoverFrames = List.of(loadedHover);
                        }
                    } else if (normalFrames == null && hoverFrames != null) {normalFrames = hoverFrames;}

                    if (normalFrames != null) {
                        final List<ResourceLocation> finalNormalFrames = normalFrames;
                        final List<ResourceLocation> finalHoverFrames = hoverFrames;
                        final int buttonFps = getButtonFps(btnObj);
                        final boolean drawText = shouldDrawButtonText(btnObj, finalNormalFrames, finalHoverFrames);

                        int texSrcW = getJsonInt(btnObj, "textureWidth", "texture_width", textureDefaultWidth(finalNormalFrames.get(0)));
                        int texSrcH = getJsonInt(btnObj, "textureHeight", "texture_height", textureDefaultHeight(finalNormalFrames.get(0)));

                        customIndex++;

                        event.addListener(new AbstractWidget(x, y, w, h, Component.literal(text)) {
                            @Override
                            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                                RenderSystem.enableBlend();
                                RenderSystem.defaultBlendFunc();

                                boolean hovered = isCustomButtonHovered(
                                    this.isHovered(),
                                    hoverGroupId,
                                    mouseX,
                                    mouseY,
                                    customButtonHoverBounds
                                );
                                ResourceLocation textureToDraw = pickFrame(finalNormalFrames, finalHoverFrames, hovered, buttonFps);
                                if (textureToDraw != null) {
                                    graphics.blit(
                                        textureToDraw,
                                        this.getX(), this.getY(),
                                        this.width, this.height,
                                        0.0F, 0.0F,
                                        texSrcW, texSrcH,
                                        texSrcW, texSrcH
                                    );
                                }

                                if (drawText) {
                                    graphics.drawCenteredString(
                                        Minecraft.getInstance().font,
                                        this.getMessage(),
                                        this.getX() + this.width / 2,
                                        this.getY() + (this.height - 8) / 2,
                                        hovered ? 0xFFFF16 : 0xFFFFFF
                                    );
                                }
                            }

                            @Override
                            public void onClick(double mouseX, double mouseY) {
                                if (url != null && !url.isEmpty()) {
                                    try {
                                        Util.getPlatform().openUri(new URI(url));
                                    } catch (Exception e) {
                                        System.err.println("[RadLink] Ошибка открытия ссылки: " + url);
                                    }
                                }
                            }

                            @Override protected void updateWidgetNarration(NarrationElementOutput output) {}
                        });
                    } else {
                        customIndex++;
                        event.addListener(new AbstractWidget(x, y, w, h, Component.literal(text)) {
                            @Override
                            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                                boolean hovered = isCustomButtonHovered(
                                    this.isHovered(),
                                    hoverGroupId,
                                    mouseX,
                                    mouseY,
                                    customButtonHoverBounds
                                );
                                int color = hovered ? 0xFFFF16 : 0xFFFFFF;

                                if (textOnlyGroupLabel) {
                                    graphics.drawString(
                                        Minecraft.getInstance().font,
                                        this.getMessage(),
                                        this.getX(),
                                        this.getY(),
                                        color
                                    );
                                } else {
                                    graphics.drawCenteredString(
                                        Minecraft.getInstance().font,
                                        this.getMessage(),
                                        this.getX() + this.width / 2,
                                        this.getY() + (this.height - 8) / 2,
                                        color
                                    );
                                }
                            }

                            @Override public void onClick(double mouseX, double mouseY) {
                                if (url != null && !url.isEmpty()) {
                                    try {
                                        Util.getPlatform().openUri(new URI(url));
                                    } catch (Exception e) {
                                        System.err.println("[RadLink] Ошибка открытия ссылки: " + url);
                                    }
                                }
                            }

                            @Override protected void updateWidgetNarration(NarrationElementOutput output) {}
                        });
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onScreenRenderPre(ScreenEvent.Render.Pre event) {
        if (event.getScreen() instanceof TitleScreen screen) {
            try {
                if (!RadlinkConfig.IS_MENU_CHANGE.get()) return;
            } catch (Exception ignored) { return; }

            Minecraft minecraft = Minecraft.getInstance();
            int currentWidth = minecraft.getWindow().getGuiScaledWidth();
            int currentHeight = minecraft.getWindow().getGuiScaledHeight();
            if (screen.width != currentWidth || screen.height != currentHeight) {
                screen.resize(minecraft, currentWidth, currentHeight);
            }

            if (animationFrames.isEmpty()) return;

            GuiGraphics graphics = event.getGuiGraphics();
            int mouseX = event.getMouseX();
            int mouseY = event.getMouseY();
            float partialTick = event.getPartialTick();

            long currentTime = System.nanoTime();
            if (currentTime - lastFrameTime >= frameDelayNanos) {
                currentFrameIndex = (currentFrameIndex + 1) % animationFrames.size();
                lastFrameTime = currentTime;
            }

            ResourceLocation currentTexture = animationFrames.get(currentFrameIndex);

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            int textureWidth = textureDefaultWidth(currentTexture);
            int textureHeight = textureDefaultHeight(currentTexture);
            graphics.blit(
                currentTexture,
                0, 0,
                screen.width, screen.height,
                0.0F, 0.0F,
                textureWidth, textureHeight,
                textureWidth, textureHeight
            );

            for (GuiEventListener child : screen.children()) {
                if (child instanceof AbstractWidget widget && widget.visible) {
                    widget.render(graphics, mouseX, mouseY, partialTick);
                }
            }

            event.setCanceled(true);
        }
    }

    private static boolean shouldHideButton(JsonElement element) {
        if (element == null) return false;

        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("use")) {
                JsonElement useElem = obj.get("use");
                if (useElem.isJsonPrimitive()) {
                    String useVal = useElem.getAsString().trim().toLowerCase();
                    return useVal.equals("no") || useVal.equals("false") || useVal.equals("0");
                }
            }
        }
        return false;
    }

    private static int getJsonInt(JsonObject obj, String key1, String key2, int defaultValue) {
        if (obj.has(key1)) return obj.get(key1).getAsInt();
        if (obj.has(key2)) return obj.get(key2).getAsInt();
        return defaultValue;
    }

    private static boolean getJsonBool(JsonObject obj, String key1, String key2, boolean defaultValue) {
        if (obj.has(key1) && obj.get(key1).isJsonPrimitive()) {
            try {
                return obj.get(key1).getAsBoolean();
            } catch (Exception ignored) {}
        }
        if (obj.has(key2) && obj.get(key2).isJsonPrimitive()) {
            try {
                return obj.get(key2).getAsBoolean();
            } catch (Exception ignored) {}
        }
        return defaultValue;
    }

    private static boolean shouldDrawButtonText(JsonObject cfg, List<ResourceLocation> normalFrames, List<ResourceLocation> hoverFrames) {
        boolean hasTexture = cfg.has("texture")
            || (normalFrames != null && !normalFrames.isEmpty())
            || (hoverFrames != null && !hoverFrames.isEmpty());
        return getJsonBool(cfg, "showText", "show_text", !hasTexture);
    }

    private static List<ResourceLocation> loadButtonFrames(JsonObject cfg, String primaryKey, String secondaryKey, String uniqueKey) {
        String key = null;
        if (primaryKey != null && cfg.has(primaryKey) && cfg.get(primaryKey).isJsonArray()) {
            key = primaryKey;
        } else if (secondaryKey != null && cfg.has(secondaryKey) && cfg.get(secondaryKey).isJsonArray()) {
            key = secondaryKey;
        }
        if (key == null) return null;

        List<ResourceLocation> frames = new ArrayList<>();
        int index = 0;
        for (JsonElement element : cfg.getAsJsonArray(key)) {
            if (element == null || !element.isJsonPrimitive()) continue;
            String path = element.getAsString();
            if (path == null || path.isEmpty()) continue;

            ResourceLocation loc = registerOrGetTexture(activeWorldDir, path, uniqueKey + "_frame" + index);
            if (loc == null) {
                loc = new ResourceLocation(path.contains(":") ? path : "radlink:" + path);
            }
            frames.add(loc);
            index++;
        }
        return frames.isEmpty() ? null : frames;
    }

    private static ResourceLocation pickFrame(List<ResourceLocation> frames, List<ResourceLocation> hoverFrames, boolean hovered, int fps) {
        List<ResourceLocation> list = null;
        if (hovered && hoverFrames != null && !hoverFrames.isEmpty()) { list = hoverFrames;
        } else if (frames != null && !frames.isEmpty()) {               list = frames;
        } else if (hoverFrames != null && !hoverFrames.isEmpty()) {     list = hoverFrames;}

        if (list == null || list.isEmpty()) return null;
        if (list.size() == 1) return list.get(0);

        long frameDelayNanos = Math.max(1L, 1_000_000_000L / Math.max(1, fps));
        int index = (int) ((System.nanoTime() / frameDelayNanos) % list.size());
        return list.get(index);
    }

    private static int getButtonFps(JsonObject cfg) {
        if (cfg.has("fps")) {
            try {
                return Math.max(1, cfg.get("fps").getAsInt());
            } catch (Exception ignored) {}
        }
        return backgroundFps;
    }

    private static int textureDefaultWidth(ResourceLocation texture) {
        int[] size = getTextureSize(texture);
        return size != null ? size[0] : 480;
    }

    private static int textureDefaultHeight(ResourceLocation texture) {
        int[] size = getTextureSize(texture);
        return size != null ? size[1] : 50;
    }

    private static int[] getTextureSize(ResourceLocation texture) {
        if (texture == null) return null;
        int[] size = textureSizes.get(texture);
        if (size != null) return size;

        try {
            var resource = Minecraft.getInstance().getResourceManager().getResource(texture);
            if (resource.isPresent()) {
                try (InputStream inputStream = resource.get().open()) {
                    NativeImage image = NativeImage.read(inputStream);
                    size = new int[]{image.getWidth(), image.getHeight()};
                    image.close();
                    textureSizes.put(texture, size);
                    return size;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static double getMenuUiScaleFactor(TitleScreen screen) {
        double referenceWidth = 1920.0 / referenceGuiScale;
        double referenceHeight = 1080.0 / referenceGuiScale;
        double widthScale = screen.width / referenceWidth;
        double heightScale = screen.height / referenceHeight;
        double scale = Math.min(widthScale, heightScale);
        return scale > 0.0 && Double.isFinite(scale) ? scale : 1.0;
    }

    private static int scaleMenuValue(int value, double scale) {
        return (int) Math.round(value * scale);
    }

    private static void parseButtonsConfig(JsonObject rootJson) {
        if (rootJson.has("buttons") && rootJson.get("buttons").isJsonObject()) {
            buttonsConfig = rootJson.getAsJsonObject("buttons");
        }

        if (rootJson.has("custom_buttons") && rootJson.get("custom_buttons").isJsonArray()) {
            customButtonsJson = rootJson.getAsJsonArray("custom_buttons");
        } else { customButtonsJson = null;}
    }

    private static String getButtonIdentifier(AbstractWidget widget) {
        Component message = widget.getMessage();

        if (message != null && message.getContents() instanceof TranslatableContents trans) {
            String key = trans.getKey();
            switch (key) {
                case "menu.singleplayer": return "singleplayer";
                case "menu.multiplayer": return "multiplayer";
                case "fml.menu.mods":
                case "modmenu.title": return "mods";
                case "menu.options": return "options";
                case "menu.quit": return "quit";
                case "menu.online":
                case "mcl.realms": return "realms";
                case "options.accessibility":
                case "title.accessibility": return "accessibility";
                case "options.language":
                case "narration.language": return "language";
            }
        }

        if (message != null) {
            String rawText = message.getString().toLowerCase();
            if (rawText.contains("singleplayer") || rawText.contains("одиночная")) return "singleplayer";
            if (rawText.contains("multiplayer") || rawText.contains("сетевая")) return "multiplayer";
            if (rawText.contains("mods") || rawText.contains("моды")) return "mods";
            if (rawText.contains("options") || rawText.contains("настройки")) return "options";
            if (rawText.contains("quit") || rawText.contains("выйти")) return "quit";
            if (rawText.contains("language") || rawText.contains("язык")) return "language";
            if (rawText.contains("accessibility") || rawText.contains("доступность")) return "accessibility";
        }

        if (widget instanceof ImageButton imageButton) {
            String widgetName = imageButton.toString().toLowerCase();
            if (widgetName.contains("language") || widgetName.contains("lang")) {
                return "language";
            }
        }

        return null;
    }

    private static void loadBackgroundFromWorldConfig() {
        releaseDynamicTextures();
        animationFrames.clear();
        referenceGuiScale = 3.0;
        buttonsConfig = null;
        customButtonsJson = null;
        activeWorldDir = null;
        backgroundFps = 10;
        frameDelayNanos = 100_000_000L;

        Path gameDir = Minecraft.getInstance().gameDirectory.toPath();

        String configTarget = StartupContentPack.getConfiguredServerAddress();

        if (!configTarget.isEmpty()) {
            String safeTargetName = configTarget.replaceAll("[^a-zA-Z0-9_\\-]", "_");

            Path worldPath = StartupContentPack.getLocalWorldContentDirectory(gameDir, configTarget);
            if (worldPath != null && Files.isDirectory(worldPath)) {
                activeWorldDir = worldPath;
            }

            if (activeWorldDir == null) {
                Path sanitizedLocalWorld = StartupContentPack.getLocalWorldContentDirectory(gameDir, safeTargetName);
                if (sanitizedLocalWorld != null && Files.isDirectory(sanitizedLocalWorld)) {
                    activeWorldDir = sanitizedLocalWorld;
                }
            }

            if (activeWorldDir == null) {
                System.err.println("[RadLink] Папка для '" + configTarget + "' не найдена.");
            }
        }

        if (activeWorldDir == null) {
            activeWorldDir = Radlink.resolveWorldDataDir();

            if (activeWorldDir == null) {
                Path savesDir = gameDir.resolve("saves");
                if (Files.exists(savesDir)) {
                    try (var stream = Files.list(savesDir)) {
                        activeWorldDir = stream.filter(Files::isDirectory)
                            .max((p1, p2) -> Long.compare(p1.toFile().lastModified(), p2.toFile().lastModified()))
                            .map(p -> p.resolve("radlink"))
                            .orElse(null);
                    } catch (Exception e) {
                        System.err.println("[RadLink] Ошибка поиска сохранения: " + e.getMessage());
                    }
                }
            }
        }

        if (activeWorldDir == null || !Files.exists(activeWorldDir)) {
            System.err.println("[RadLink] Папка конфигурации фона не найдена!");
            return;
        }

        Path menuJsonFile = activeWorldDir.resolve("menu_background.json");
        if (Files.exists(menuJsonFile)) {
            try (Reader reader = Files.newBufferedReader(menuJsonFile, StandardCharsets.UTF_8)) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();

                parseButtonsConfig(json);

                if (json.has("referenceGuiScale")) {
                    double configuredScale = json.get("referenceGuiScale").getAsDouble();
                    if (Double.isFinite(configuredScale) && configuredScale > 0.0) {
                        referenceGuiScale = configuredScale;
                    }
                }

                if (json.has("fps")) {
                    backgroundFps = Math.max(1, json.get("fps").getAsInt());
                    frameDelayNanos = Math.max(1L, 1_000_000_000L / backgroundFps);
                }

                if (json.has("frames") && json.get("frames").isJsonArray()) {
                    JsonArray framesArray = json.getAsJsonArray("frames");
                    int index = 0;
                    for (JsonElement element : framesArray) {
                        ResourceLocation loc = registerOrGetTexture(activeWorldDir, element.getAsString(), "anim_" + index++);
                        if (loc != null) animationFrames.add(loc);
                    }
                } else if (json.has("texture")) {
                    ResourceLocation loc = registerOrGetTexture(activeWorldDir, json.get("texture").getAsString(), "single_bg");
                    if (loc != null) animationFrames.add(loc);
                }
            } catch (Exception e) {
                System.err.println("[RadLink] Ошибка разбора JSON: " + e.getMessage());
            }
        } else {
            System.err.println("[RadLink] Файл menu_background.json не найден по пути: " + menuJsonFile.toAbsolutePath());
        }
    }

    public static void reloadCustomGuis() {
        releaseDynamicTextures();
        animationFrames.clear();
        buttonsConfig = null;
        customButtonsJson = null;
        activeWorldDir = null;
        currentFrameIndex = 0;
        lastFrameTime = 0;
        referenceGuiScale = 3.0;
        backgroundFps = 10;
        frameDelayNanos = 100_000_000L;
    }

    private static List<JsonObject> expandCustomButtonGroups(JsonArray buttons) {
        List<JsonObject> expanded = new ArrayList<>();
        int groupIndex = 0;
        for (JsonElement element : buttons) {
            if (!element.isJsonObject()) continue;
            JsonObject button = element.getAsJsonObject();
            if (!button.has("unite") || !button.get("unite").isJsonArray()) {
                expanded.add(button);
                continue;
            }

            JsonArray parts = button.getAsJsonArray("unite");
            String hoverGroupId = "group_" + groupIndex++;
            JsonElement groupUrl = button.get("url");
            if (groupUrl == null) {
                for (JsonElement part : parts) {
                    if (part.isJsonObject() && part.getAsJsonObject().has("url")) {
                        groupUrl = part.getAsJsonObject().get("url");
                        break;
                    }
                }
            }

            for (JsonElement part : parts) {
                if (!part.isJsonObject()) continue;
                JsonObject partObject = part.getAsJsonObject();
                if (!partObject.has("text")) continue;

                JsonObject expandedButton = new JsonObject();
                for (Map.Entry<String, JsonElement> entry : button.entrySet()) {
                    if (!"unite".equals(entry.getKey()) && !"url".equals(entry.getKey())) {
                        expandedButton.add(entry.getKey(), entry.getValue().deepCopy());
                    }
                }
                for (Map.Entry<String, JsonElement> entry : partObject.entrySet()) {
                    if (!"url".equals(entry.getKey())) {
                        expandedButton.add(entry.getKey(), entry.getValue().deepCopy());
                    }
                }
                JsonElement partUrl = partObject.has("url") ? partObject.get("url") : groupUrl;
                if (partUrl != null) expandedButton.add("url", partUrl.deepCopy());
                expandedButton.addProperty(CUSTOM_BUTTON_HOVER_GROUP, hoverGroupId);
                expanded.add(expandedButton);
            }
        }
        return expanded;
    }

    private static Map<String, List<ButtonBounds>> collectCustomButtonHoverBounds(
        List<JsonObject> buttons,
        double uiScale
    ) {
        Map<String, List<ButtonBounds>> boundsByGroup = new HashMap<>();
        for (JsonObject button : buttons) {
            if (!button.has(CUSTOM_BUTTON_HOVER_GROUP) || shouldHideButton(button)) continue;

            String groupId = button.get(CUSTOM_BUTTON_HOVER_GROUP).getAsString();
            ButtonBounds bounds = getCustomButtonBounds(button, getCustomButtonText(button), uiScale);
            boundsByGroup.computeIfAbsent(groupId, ignored -> new ArrayList<>())
                .add(bounds);
        }
        return boundsByGroup;
    }

    private static String getCustomButtonText(JsonObject button) {
        return button.has("text")
            ? TextJoiner.join(button.get("text"), part -> ClientTextResolver.resolve(part, Minecraft.getInstance().player))
            : "Custom Button";
    }

    private static ButtonBounds getCustomButtonBounds(JsonObject button, String text, double uiScale) {
        int configuredX = button.has("x") ? button.get("x").getAsInt() : 0;
        int x = scaleMenuValue(configuredX, uiScale);
        int y = button.has("y") ? scaleMenuValue(button.get("y").getAsInt(), uiScale) : 0;
        int width = button.has("width")
            ? scaleMenuValue(button.get("width").getAsInt(), uiScale)
            : scaleMenuValue(150, uiScale);
        int height = button.has("height")
            ? scaleMenuValue(button.get("height").getAsInt(), uiScale)
            : scaleMenuValue(20, uiScale);

        if (isTextOnlyGroupLabel(button)) {
            width = Math.max(Minecraft.getInstance().font.width(text), 1);
        }

        return new ButtonBounds(x, y, width, height);
    }

    private static boolean isTextOnlyGroupLabel(JsonObject button) {
        return button.has(CUSTOM_BUTTON_HOVER_GROUP)
            && !button.has("width")
            && !button.has("texture")
            && !button.has("frames")
            && !button.has("hover_frames")
            && !button.has("hoverFrames");
    }

    private static boolean isCustomButtonHovered(
        boolean hovered,
        String groupId,
        int mouseX,
        int mouseY,
        Map<String, List<ButtonBounds>> boundsByGroup
    ) {
        if (hovered || groupId == null) return hovered;
        List<ButtonBounds> groupBounds = boundsByGroup.get(groupId);
        if (groupBounds == null) return false;
        return groupBounds.stream().anyMatch(bounds -> bounds.contains(mouseX, mouseY));
    }

    private record ButtonBounds(int x, int y, int width, int height) {
        private boolean contains(int mouseX, int mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    private static void releaseDynamicTextures() {
        Minecraft minecraft = Minecraft.getInstance();
        for (ResourceLocation texture : dynamicTextures) {
            minecraft.getTextureManager().release(texture);
        }
        dynamicTextures.clear();
        textureSizes.clear();
    }

    private static ResourceLocation registerOrGetTexture(Path worldDir, String textureStr, String uniqueKey) {
        if (textureStr == null || textureStr.isEmpty()) return null;

        if (textureStr.contains(":") && !textureStr.startsWith("assets/")) {
            return new ResourceLocation(textureStr);
        }

        if (worldDir != null) {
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
                    System.out.println("[RadLink] Загружена динамическая текстура: " + imagePath.toAbsolutePath());
                    ResourceLocation registered = Minecraft.getInstance().getTextureManager().register("radlink_dynamic_" + uniqueKey, dynamicTexture);
                    dynamicTextures.add(registered);
                    textureSizes.put(registered, new int[]{imageWidth, imageHeight});
                    return registered;
                } catch (Exception e) {
                    System.err.println("[RadLink] Ошибка чтения PNG: " + e.getMessage());
                }
            } else {
                System.err.println("[RadLink] Файл текстуры не найден: " + imagePath.toAbsolutePath());
            }
        }
        return null;
    }
}
