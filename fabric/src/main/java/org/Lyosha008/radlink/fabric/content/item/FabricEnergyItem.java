package org.Lyosha008.radlink.fabric.content.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.Lyosha008.radlink.CustomDefinitions;
import team.reborn.energy.api.base.SimpleEnergyItem;

public interface FabricEnergyItem extends SimpleEnergyItem {
    CustomDefinitions.EnergyDefinition energyDefinition();

    @Override
    default long getEnergyCapacity(ItemStack stack) {
        initializeEnergy(stack);
        CustomDefinitions.EnergyDefinition energy = energyDefinition();
        return energy == null ? 0 : energy.capacityInRf();
    }

    @Override
    default long getEnergyMaxInput(ItemStack stack) {
        initializeEnergy(stack);
        CustomDefinitions.EnergyDefinition energy = energyDefinition();
        return energy == null ? 0 : energy.maxReceiveInRf();
    }

    @Override
    default long getEnergyMaxOutput(ItemStack stack) {
        initializeEnergy(stack);
        CustomDefinitions.EnergyDefinition energy = energyDefinition();
        return energy == null ? 0 : energy.maxExtractInRf();
    }

    @Override
    default long getStoredEnergy(ItemStack stack) {
        initializeEnergy(stack);
        return SimpleEnergyItem.super.getStoredEnergy(stack);
    }

    private void initializeEnergy(ItemStack stack) {
        CustomDefinitions.EnergyDefinition energy = energyDefinition();
        if (energy == null || energy.initialEnergyValue() <= 0 || stack.isEmpty()) return;
        CompoundTag tag = stack.getOrCreateTag();
        if (tag.getBoolean("RadLinkEnergyInitialized")) return;
        if (!tag.contains(SimpleEnergyItem.ENERGY_KEY)) {
            SimpleEnergyItem.setStoredEnergyUnchecked(stack, energy.initialEnergyInRf());
        }
        tag.putBoolean("RadLinkEnergyInitialized", true);
    }
}