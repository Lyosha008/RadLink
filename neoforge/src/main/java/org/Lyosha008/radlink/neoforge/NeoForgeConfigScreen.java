package org.Lyosha008.radlink.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class NeoForgeConfigScreen extends Screen {
    private final Screen parent;
    private EditBox serverAddress;
    private EditBox contentDirectory;
    private boolean menuCustomizationEnabled;
    private boolean creativeTabEnabled;
    private String errorMessage = "";

    NeoForgeConfigScreen(Minecraft minecraft, Screen parent) {
        super(Component.literal("RadLink Settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(320, width - 40);
        int left = (width - buttonWidth) / 2;
        serverAddress = new EditBox(font, left, 60, buttonWidth, 20, Component.literal("Server address or world name"));
        serverAddress.setMaxLength(1024);
        serverAddress.setValue(NeoForgeCustomContentRegistry.getConfiguredServerAddress());
        addRenderableWidget(serverAddress);

        contentDirectory = new EditBox(font, left, 102, buttonWidth, 20,
            Component.literal("Local RadLink content folder"));
        contentDirectory.setMaxLength(1024);
        contentDirectory.setValue(NeoForgeCustomContentRegistry.getConfiguredContentDirectory());
        addRenderableWidget(contentDirectory);

        menuCustomizationEnabled = NeoForgeCustomContentRegistry.isMenuCustomizationEnabled();
        Button menuCustomizationButton = Button.builder(menuCustomizationMessage(), button -> {
            menuCustomizationEnabled = !menuCustomizationEnabled;
            button.setMessage(menuCustomizationMessage());
        }).bounds(left, 130, buttonWidth, 20).build();
        addRenderableWidget(menuCustomizationButton);

        creativeTabEnabled = NeoForgeCustomContentRegistry.isCreativeTabEnabled();
        Button creativeTabButton = Button.builder(creativeTabMessage(), button -> {
            creativeTabEnabled = !creativeTabEnabled;
            button.setMessage(creativeTabMessage());
        }).bounds(left, 158, buttonWidth, 20).build();
        addRenderableWidget(creativeTabButton);

        int actionWidth = (buttonWidth - 8) / 2;
        addRenderableWidget(Button.builder(Component.literal("Save"), button -> saveAndClose())
            .bounds(width / 2 - actionWidth - 4, height - 28, actionWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
            .bounds(width / 2 + 4, height - 28, actionWidth, 20).build());
    }

    private void saveAndClose() {
        String directory = contentDirectory.getValue().trim();
        try {
            if (!directory.isEmpty()) {
                Path selectedDirectory = Path.of(directory);
                if (!selectedDirectory.isAbsolute()) {
                    errorMessage = "Enter an absolute path for the content folder.";
                    return;
                }
                if (!Files.isDirectory(selectedDirectory)) {
                    errorMessage = "The selected content folder does not exist.";
                    return;
                }
                directory = selectedDirectory.normalize().toString();
            }
            NeoForgeCustomContentRegistry.saveConfiguredServerAddress(serverAddress.getValue().trim());
            NeoForgeCustomContentRegistry.saveConfiguredContentDirectory(directory);
            NeoForgeCustomContentRegistry.saveMenuCustomizationEnabled(menuCustomizationEnabled);
            NeoForgeCustomContentRegistry.saveCreativeTabEnabled(creativeTabEnabled);
            minecraft.setScreen(parent);
        } catch (IOException | RuntimeException exception) {
            errorMessage = "Could not save settings: " + exception.getMessage();
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    private Component menuCustomizationMessage() {
        return Component.literal("Main menu customization: " + (menuCustomizationEnabled ? "Enabled" : "Disabled"));
    }

    private Component creativeTabMessage() {
        return Component.literal("Custom creative tab contents: " + (creativeTabEnabled ? "Enabled" : "Disabled"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        int left = (width - Math.min(320, width - 40)) / 2;
        graphics.drawCenteredString(font, title, width / 2, 24, 0xFFFFFF);
        graphics.drawString(font, "Server address (required for multiplayer content sync):", left, 44, 0xA0A0A0);
        graphics.drawString(font, "Local content folder (absolute path; blank uses the selected world):", left,
            86, 0xA0A0A0);
        graphics.drawCenteredString(font, "Custom backgrounds and title-screen buttons.", width / 2, 184, 0xA0A0A0);
        graphics.drawCenteredString(font, "Restart Minecraft after changing these settings.", width / 2, 198, 0xA0A0A0);
        if (!errorMessage.isEmpty()) {
            graphics.drawCenteredString(font, errorMessage, width / 2, height - 58, 0xFF5555);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
