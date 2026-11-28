package org.Lyosha008.radlink;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraftforge.event.network.CustomPayloadEvent;

public final class GuiOpenTriggerHandler {
    private GuiOpenTriggerHandler() {}

    public static void handleMessage(RadlinkNetwork.GuiOpenMessage message, CustomPayloadEvent.Context context) {
        ServerPlayer player = context.getSender();
        if (player == null || player.isRemoved()) return;
        ScriptEngine.processGuiOpenScripts(player, getGuiType(player.containerMenu));
    }

    private static String getGuiType(AbstractContainerMenu menu) {
        if (menu instanceof AnvilMenu) return "anvil";
        if (menu instanceof BeaconMenu) return "beacon";
        if (menu instanceof BrewingStandMenu) return "brewing_stand";
        if (menu instanceof CartographyTableMenu) return "cartography_table";
        if (menu instanceof ChestMenu) return "chest";
        if (menu instanceof CraftingMenu) return "crafting_table";
        if (menu instanceof EnchantmentMenu) return "enchanting_table";
        if (menu instanceof BlastFurnaceMenu) return "blast_furnace";
        if (menu instanceof FurnaceMenu) return "furnace";
        if (menu instanceof GrindstoneMenu) return "grindstone";
        if (menu instanceof HopperMenu) return "hopper";
        if (menu instanceof HorseInventoryMenu) return "horse";
        if (menu instanceof InventoryMenu) return "inventory";
        if (menu instanceof LecternMenu) return "lectern";
        if (menu instanceof LoomMenu) return "loom";
        if (menu instanceof MerchantMenu) return "merchant";
        if (menu instanceof ShulkerBoxMenu) return "shulker_box";
        if (menu instanceof SmithingMenu) return "smithing_table";
        if (menu instanceof SmokerMenu) return "smoker";
        if (menu instanceof StonecutterMenu) return "stonecutter";
        return "other";
    }
}