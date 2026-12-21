package org.Lyosha008.radlink.neoforge;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.capabilities.Capabilities;
import net.neoforged.neoforge.common.capabilities.Capability;
import net.neoforged.neoforge.common.capabilities.CapabilityManager;
import net.neoforged.neoforge.common.capabilities.CapabilityToken;
import net.neoforged.neoforge.common.capabilities.ICapabilitySerializable;
import net.neoforged.neoforge.common.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.util.LazyOptional;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.AttachCapabilitiesEvent;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.EnergyType;
import org.Lyosha008.radlink.RadlinkCommon;
import org.Lyosha008.radlink.RadlinkEnergyStorage;
import org.Lyosha008.radlink.ScriptEngine;

import java.util.LinkedHashMap;
import java.util.Map;

final class NeoForgeItemEnergyCapabilities {
    private static final ResourceLocation CAPABILITY_ID = new ResourceLocation(RadlinkCommon.MOD_ID, "item_energy");
    private static final Capability<RadlinkEnergyStorage> RADLINK_ENERGY =
        CapabilityManager.get(new CapabilityToken<>() { });
    private static final Map<ResourceLocation, CustomDefinitions.EnergyDefinition> DEFINITIONS = new LinkedHashMap<>();

    private NeoForgeItemEnergyCapabilities() {
    }

    @SuppressWarnings("removal")
    static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterCapabilitiesEvent event) -> event.register(RadlinkEnergyStorage.class));
        NeoForge.EVENT_BUS.addGenericListener(ItemStack.class, NeoForgeItemEnergyCapabilities::attach);
    }

    static void registerDefinition(ResourceLocation itemId, CustomDefinitions.EnergyDefinition definition) {
        DEFINITIONS.put(itemId, definition);
    }

    static RadlinkEnergyStorage getEnergy(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : stack.getCapability(RADLINK_ENERGY).orElse(null);
    }

    private static void attach(AttachCapabilitiesEvent<ItemStack> event) {
        ItemStack stack = event.getObject();
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        CustomDefinitions.EnergyDefinition definition = DEFINITIONS.get(itemId);
        if (definition == null) return;

        EnergyProvider provider = new EnergyProvider(stack, definition);
        event.addCapability(CAPABILITY_ID, provider);
        event.addListener(provider::invalidate);
    }

    private static final class EnergyProvider implements ICapabilitySerializable<CompoundTag> {
        private final NeoForgeConfigurableEnergyStorage storage;
        private final LazyOptional<RadlinkEnergyStorage> radlinkEnergy;
        private final LazyOptional<IEnergyStorage> forgeEnergy;

        private EnergyProvider(ItemStack stack, CustomDefinitions.EnergyDefinition definition) {
            storage = new NeoForgeConfigurableEnergyStorage(stack, definition);
            radlinkEnergy = LazyOptional.of(() -> storage);
            forgeEnergy = definition.energyType().supportsForgeEnergy()
                ? LazyOptional.of(() -> storage) : LazyOptional.empty();

            CompoundTag legacyData = stack.getTagElement("BlockEntityTag");
            if (legacyData != null && legacyData.contains("Energy")) {
                storage.setEnergyStoredRf(legacyData.getInt("Energy"));
            }
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> capability, net.minecraft.core.Direction side) {
            if (capability == Capabilities.ENERGY) return forgeEnergy.cast();
            return RADLINK_ENERGY.orEmpty(capability, radlinkEnergy);
        }

        @Override
        public CompoundTag serializeNBT() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("Energy", storage.getEnergyStoredRf());
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag tag) {
            if (tag.contains("Energy")) storage.setEnergyStoredRf(tag.getInt("Energy"));
        }

        private void invalidate() {
            radlinkEnergy.invalidate();
            forgeEnergy.invalidate();
        }
    }

    private static final class NeoForgeConfigurableEnergyStorage extends EnergyStorage implements RadlinkEnergyStorage {
        private final ItemStack stack;
        private final CustomDefinitions.EnergyDefinition definition;
        private final EnergyType energyType;

        private NeoForgeConfigurableEnergyStorage(ItemStack stack, CustomDefinitions.EnergyDefinition definition) {
            super(definition.capacityInRf(), definition.maxReceiveInRf(), definition.maxExtractInRf(),
                definition.initialEnergyInRf());
            this.stack = stack;
            this.definition = definition;
            this.energyType = definition.energyType();
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            return receive(maxReceive, simulate);
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            return extract(maxExtract, simulate);
        }

        @Override
        public EnergyType energyType() {
            return energyType;
        }

        @Override
        public int energyStored() {
            return energyType.fromRfUnits(energy);
        }

        @Override
        public int maxEnergyStored() {
            return definition.capacity();
        }

        @Override
        public int maxReceive() {
            return definition.maxReceiveValue();
        }

        @Override
        public int maxExtract() {
            return definition.maxExtractValue();
        }

        @Override
        public int receive(int amount, boolean simulate) {
            if (amount <= 0 || !canReceive()) return 0;
            int previous = energyStored();
            int received = super.receiveEnergy(energyType.toRfUnits(amount), simulate);
            if (!simulate && received > 0) notifyEnergyChanged(previous);
            return energyType.fromRfUnits(received);
        }

        @Override
        public int extract(int amount, boolean simulate) {
            if (amount <= 0 || !canExtract()) return 0;
            int previous = energyStored();
            int extracted = super.extractEnergy(energyType.toRfUnits(amount), simulate);
            if (!simulate && extracted > 0) notifyEnergyChanged(previous);
            return energyType.fromRfUnits(extracted);
        }

        @Override
        public boolean canReceive() {
            return super.canReceive();
        }

        @Override
        public boolean canExtract() {
            return super.canExtract();
        }

        private int getEnergyStoredRf() {
            return energy;
        }

        private void setEnergyStoredRf(int stored) {
            energy = Math.max(0, Math.min(capacity, stored));
        }

        private void notifyEnergyChanged(int previous) {
            ScriptEngine.processItemEnergyChange(stack, previous, energyStored(), definition.capacity());
        }
    }
}
