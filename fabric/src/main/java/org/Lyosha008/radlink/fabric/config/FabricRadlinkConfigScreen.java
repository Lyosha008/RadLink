package org.Lyosha008.radlink.fabric.config;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.Lyosha008.radlink.ClientMenuHandler;
import org.Lyosha008.radlink.fabric.FabricClientContentPacks;
import org.Lyosha008.radlink.fabric.FabricHudOverlay;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class FabricRadlinkConfigScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/FabricConfig");
    private final Screen parent;
    private EditBox contentDirectory;
    private EditBox serverAddress;
    private boolean menuBackgroundEnabled;
    private boolean creativeTabEnabled;
    private String errorMessage = "";

    private FabricRadlinkConfigScreen(Screen parent) {
        super(Component.literal("RadLink Settings"));
        this.parent = parent;
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof OptionsScreen) {
                Screens.getButtons(screen).add(Button.builder(Component.literal("RadLink"), button ->
                    client.setScreen(new FabricRadlinkConfigScreen(screen)))
                    .bounds(width - 108, 6, 100, 20).build());
            }
        });
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(320, this.width - 40);
        int left = (this.width - buttonWidth) / 2;

        contentDirectory = new EditBox(font, left, 74, buttonWidth, 20,
            Component.literal("Local content folder"));
        contentDirectory.setMaxLength(1024);
        contentDirectory.setValue(FabricContentConfig.getConfiguredContentDirectoryValue());
        addRenderableWidget(contentDirectory);

        serverAddress = new EditBox(font, left, 132, buttonWidth, 20,
            Component.literal("Server address"));
        serverAddress.setMaxLength(1024);
        serverAddress.setValue(FabricContentConfig.getServerAddress());
        addRenderableWidget(serverAddress);

        menuBackgroundEnabled = FabricContentConfig.isMenuBackgroundEnabled();
        addRenderableWidget(Button.builder(menuBackgroundLabel(), button -> {
            menuBackgroundEnabled = !menuBackgroundEnabled;
            button.setMessage(menuBackgroundLabel());
        }).bounds((this.width - 240) / 2, this.height - 74, 240, 20).build());

        creativeTabEnabled = FabricContentConfig.isCreativeTabEnabled();
        addRenderableWidget(Button.builder(creativeTabLabel(), button -> {
            creativeTabEnabled = !creativeTabEnabled;
            button.setMessage(creativeTabLabel());
        }).bounds((this.width - 280) / 2, this.height - 102, 280, 20).build());

        int actionWidth = (buttonWidth - 8) / 2;
        int centerX = this.width / 2;
        addRenderableWidget(Button.builder(Component.literal("Save"), button -> saveAndClose())
            .bounds(centerX - actionWidth - 4, this.height - 42, actionWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
            .bounds(centerX + 4, this.height - 42, actionWidth, 20).build());
    }

    private void saveAndClose() {
        String contentPath = contentDirectory.getValue().trim();
        try {
            if (!contentPath.isEmpty() && !Files.isDirectory(Path.of(contentPath))) {
                errorMessage = "The local content folder does not exist.";
                return;
            }
            FabricContentConfig.saveSettings(contentPath, serverAddress.getValue().trim(), menuBackgroundEnabled,
                creativeTabEnabled);
            FabricHudOverlay.reload();
            ClientMenuHandler.reloadCustomGuis();

            Minecraft client = Minecraft.getInstance();
            Path activeContent = FabricContentConfig.getContentDirectory();
            boolean resourcesChanged = activeContent == null
                ? FabricClientContentPacks.deactivateManagedResources(client)
                : FabricClientContentPacks.activateResources(client, activeContent,
                    FabricContentConfig.getServerAddress());
            client.setScreen(parent);
            if (resourcesChanged) {
                client.reloadResourcePacks().whenComplete((unused, failure) -> {
                    if (failure != null) LOGGER.error("Could not reload RadLink client resources.", failure);
                });
            }
        } catch (IOException | RuntimeException exception) {
            errorMessage = "Could not save/apply settings: " + exception.getMessage();
            LOGGER.error("Could not save or apply Fabric RadLink settings.", exception);
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        int left = (this.width - Math.min(320, this.width - 40)) / 2;
        graphics.drawCenteredString(font, title, this.width / 2, 24, 0xFFFFFF);
        graphics.drawString(font, "Local content folder (absolute path):", left, 61, 0xA0A0A0);
        graphics.drawString(font, "Server address for its synchronized cache:", left, 119, 0xA0A0A0);
        graphics.drawString(font, "Leave server address blank to use local content.", left, 163, 0xA0A0A0);
        if (!errorMessage.isEmpty()) {
            graphics.drawCenteredString(font, errorMessage, this.width / 2, this.height - 54, 0xFF5555);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private Component menuBackgroundLabel() {
        return Component.literal("Main menu customization: " + (menuBackgroundEnabled ? "ON" : "OFF"));
    }

    private Component creativeTabLabel() {
        return Component.literal("RadLink creative tab (restart required): "
            + (creativeTabEnabled ? "ON" : "OFF"));
    }
}