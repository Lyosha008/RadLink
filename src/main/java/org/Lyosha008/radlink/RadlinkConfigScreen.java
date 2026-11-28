package org.Lyosha008.radlink;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class RadlinkConfigScreen extends Screen {
    private final Screen parent;
    private EditBox serverOrWorldName;
    private boolean menuChange;
    private boolean creativeTab;

    public RadlinkConfigScreen(Minecraft minecraft, Screen parent) {
        super(Component.literal("Настройки RadLink"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int buttonWidth = Math.min(300, this.width - 40);
        int left = centerX - buttonWidth / 2;

        serverOrWorldName = new EditBox(this.font, left, 92, buttonWidth, 20,
            Component.literal("Мир или адрес сервера"));
        serverOrWorldName.setMaxLength(1024);
        serverOrWorldName.setValue(RadlinkConfig.SERVER_OR_WORLD_NAME.get());
        addRenderableWidget(serverOrWorldName);

        menuChange = RadlinkConfig.IS_MENU_CHANGE.get();
        creativeTab = RadlinkConfig.IS_CREATIVE_TAB.get();
        addRenderableWidget(Button.builder(toggleLabel("Изменение главного меню", menuChange), button -> {
            menuChange = !menuChange;
            button.setMessage(toggleLabel("Изменение главного меню", menuChange));
        }).bounds(left, 142, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(toggleLabel("Вкладка RadLink в творческом меню", creativeTab), button -> {
            creativeTab = !creativeTab;
            button.setMessage(toggleLabel("Вкладка RadLink в творческом меню", creativeTab));
        }).bounds(left, 172, buttonWidth, 20).build());

        int actionWidth = (buttonWidth - 8) / 2;
        addRenderableWidget(Button.builder(Component.literal("Сохранить"), button -> saveAndClose())
            .bounds(centerX - actionWidth - 4, this.height - 40, actionWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Отмена"), button -> onClose())
            .bounds(centerX + 4, this.height - 40, actionWidth, 20).build());
    }

    private static Component toggleLabel(String name, boolean enabled) {
        return Component.literal(name + ": " + (enabled ? "Вкл." : "Выкл."));
    }

    private void saveAndClose() {
        boolean creativeTabChanged = RadlinkConfig.IS_CREATIVE_TAB.get() != creativeTab;
        RadlinkConfig.SERVER_OR_WORLD_NAME.set(serverOrWorldName.getValue().trim());
        RadlinkConfig.IS_MENU_CHANGE.set(menuChange);
        RadlinkConfig.IS_CREATIVE_TAB.set(creativeTab);
        RadlinkConfig.SPEC.save();
        if (creativeTabChanged) {
            RadlinkClient.refreshCreativeTab();
        }
        minecraft.setScreen(parent);
        RadlinkClient.reloadResources();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 28, 0xFFFFFF);
        graphics.drawString(font, "Адрес сервера или имя локального мира:", width / 2 - Math.min(150, (width - 40) / 2),
            77, 0xA0A0A0);
        graphics.drawCenteredString(font, "Изменения применяются после сохранения.", width / 2, 210, 0xA0A0A0);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
