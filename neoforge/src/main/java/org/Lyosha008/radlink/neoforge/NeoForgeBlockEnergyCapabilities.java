package org.Lyosha008.radlink.neoforge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.capabilities.Capability;
import net.neoforged.neoforge.common.capabilities.CapabilityManager;
import net.neoforged.neoforge.common.capabilities.CapabilityToken;
import net.neoforged.neoforge.common.capabilities.Capabilities;
import net.neoforged.neoforge.common.capabilities.ICapabilityProvider;
import net.neoforged.neoforge.common.util.LazyOptional;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.AttachCapabilitiesEvent;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.EnergyType;
import org.Lyosha008.radlink.RadlinkCommon;
import org.Lyosha008.radlink.RadlinkEnergyStorage;
import org.Lyosha008.radlink.ScriptEngine;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

final class NeoForgeBlockEnergyCapabilities {
    private static final net.minecraft.resources.ResourceLocation CAPABILITY_ID =
        new net.minecraft.resources.ResourceLocation(RadlinkCommon.MOD_ID, "block_energy");
    private static final Capability<RadlinkEnergyStorage> RADLINK_ENERGY =
        CapabilityManager.get(new CapabilityToken<>() { });

    private NeoForgeBlockEnergyCapabilities() {
    }

    @SuppressWarnings("removal")
    static void register() {
        NeoForge.EVENT_BUS.addGenericListener(BlockEntity.class, NeoForgeBlockEnergyCapabilities::attach);
    }

    private static void attach(AttachCapabilitiesEvent<BlockEntity> event) {
        if (!(event.getObject() instanceof EnergyBlockEntity blockEntity)) return;
        EnergyProvider provider = new EnergyProvider(blockEntity);
        event.addCapability(CAPABILITY_ID, provider);
        event.addListener(provider::invalidate);
    }

    static final class EnergyBlockEntity extends BlockEntity {
        private final CustomDefinitions.EnergyDefinition definition;
        private final NeoForgeConfigurableEnergyStorage storage;

        EnergyBlockEntity(BlockPos pos, BlockState state) {
            super(NeoForgeCustomContentRegistry.energyBlockEntityType(), pos, state);
            definition = ((NeoForgeCustomContentRegistry.EnergyBlock) state.getBlock()).energyDefinition();
            storage = new NeoForgeConfigurableEnergyStorage(definition, this::onEnergyChanged);
        }

        @Override
        protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            tag.putInt("Energy", storage.energyStoredRf());
        }

        @Override
        public void load(CompoundTag tag) {
            super.load(tag);
            if (tag.contains("Energy")) storage.setEnergyStoredRf(tag.getInt("Energy"));
        }

        int energyForDrop() {
            return storage.energyStoredRf();
        }

        void restoreEnergyFromItem(ItemStack stack) {
            CompoundTag tag = stack.getTagElement("BlockEntityTag");
            if (tag != null && tag.contains("Energy")) {
                storage.setEnergyStoredRf(tag.getInt("Energy"));
                setChanged();
            }
        }

        private void onEnergyChanged(int previousEnergy, int currentEnergy) {
            setChanged();
            if (level instanceof ServerLevel serverLevel) {
                ScriptEngine.processBlockEnergyChange(serverLevel, worldPosition, getBlockState(), previousEnergy,
                    currentEnergy, definition.capacity());
            }
        }

        private Direction getBlockFacing() {
            BlockState state = getBlockState();
            return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : null;
        }
    }

    private static final class EnergyProvider implements ICapabilityProvider {
        private final EnergyBlockEntity blockEntity;
        private final NeoForgeConfigurableEnergyStorage storage;
        private final LazyOptional<RadlinkEnergyStorage> radlinkEnergy;
        private final LazyOptional<IEnergyStorage> forgeEnergy;
        private final Map<Direction, SideCapabilities> sidedCapabilities = new EnumMap<>(Direction.class);
        private SideCapabilities unsidedCapabilities;

        private EnergyProvider(EnergyBlockEntity blockEntity) {
            this.blockEntity = blockEntity;
            storage = blockEntity.storage;
            radlinkEnergy = LazyOptional.of(() -> storage);
            forgeEnergy = storage.energyType().supportsForgeEnergy()
                ? LazyOptional.of(() -> storage) : LazyOptional.empty();
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
            if (blockEntity.definition.hasSideRestrictions()) {
                SideCapabilities capabilities = capabilitiesForSide(side);
                if (capability == RADLINK_ENERGY) return capabilities.radlink.cast();
                if (capability == Capabilities.ENERGY && storage.energyType().supportsForgeEnergy()) {
                    return capabilities.forge.cast();
                }
            }
            if (capability == Capabilities.ENERGY && storage.energyType().supportsForgeEnergy()) {
                return forgeEnergy.cast();
            }
            return RADLINK_ENERGY.orEmpty(capability, radlinkEnergy);
        }

        private SideCapabilities capabilitiesForSide(Direction side) {
            if (side == null) {
                if (unsidedCapabilities == null) unsidedCapabilities = createSideCapabilities(null);
                return unsidedCapabilities;
            }
            return sidedCapabilities.computeIfAbsent(side, this::createSideCapabilities);
        }

        private SideCapabilities createSideCapabilities(Direction side) {
            NeoForgeSidedEnergyStorage sidedStorage = new NeoForgeSidedEnergyStorage(storage,
                () -> blockEntity.definition.allowsReceptionFrom(side, blockEntity.getBlockFacing()),
                () -> blockEntity.definition.allowsExtractionFrom(side, blockEntity.getBlockFacing()));
            LazyOptional<RadlinkEnergyStorage> radlink = LazyOptional.of(() -> sidedStorage);
            LazyOptional<IEnergyStorage> forge = storage.energyType().supportsForgeEnergy()
                ? LazyOptional.of(() -> sidedStorage) : LazyOptional.empty();
            return new SideCapabilities(forge, radlink);
        }

        private void invalidate() {
            radlinkEnergy.invalidate();
            forgeEnergy.invalidate();
            sidedCapabilities.values().forEach(SideCapabilities::invalidate);
            sidedCapabilities.clear();
            if (unsidedCapabilities != null) {
                unsidedCapabilities.invalidate();
                unsidedCapabilities = null;
            }
        }
    }

    private record SideCapabilities(LazyOptional<IEnergyStorage> forge, LazyOptional<RadlinkEnergyStorage> radlink) {
        private void invalidate() {
            forge.invalidate();
            radlink.invalidate();
        }
    }

    private static final class NeoForgeConfigurableEnergyStorage extends EnergyStorage implements RadlinkEnergyStorage {
        private final CustomDefinitions.EnergyDefinition definition;
        private final EnergyType energyType;
        private final java.util.function.BiConsumer<Integer, Integer> changed;

        private NeoForgeConfigurableEnergyStorage(CustomDefinitions.EnergyDefinition definition,
                                                   java.util.function.BiConsumer<Integer, Integer> changed) {
            super(definition.capacityInRf(), definition.maxReceiveInRf(), definition.maxExtractInRf(),
                definition.initialEnergyInRf());
            this.definition = definition;
            this.energyType = definition.energyType();
            this.changed = changed;
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            int previous = energyStored();
            int received = super.receiveEnergy(maxReceive, simulate);
            if (!simulate && received > 0) changed.accept(previous, energyStored());
            return received;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            int previous = energyStored();
            int extracted = super.extractEnergy(maxExtract, simulate);
            if (!simulate && extracted > 0) changed.accept(previous, energyStored());
            return extracted;
        }

        @Override public EnergyType energyType() { return energyType; }
        @Override public int energyStored() { return energyType.fromRfUnits(energy); }
        @Override public int maxEnergyStored() { return definition.capacity(); }
        @Override public int maxReceive() { return definition.maxReceiveValue(); }
        @Override public int maxExtract() { return definition.maxExtractValue(); }

        @Override
        public int receive(int amount, boolean simulate) {
            if (amount <= 0 || !canReceive()) return 0;
            int bounded = Math.min(amount, maxReceive());
            int previous = energyStored();
            int received = super.receiveEnergy(energyType.toRfUnits(bounded), simulate);
            if (!simulate && received > 0) changed.accept(previous, energyStored());
            return energyType.fromRfUnits(received);
        }

        @Override
        public int extract(int amount, boolean simulate) {
            if (amount <= 0 || !canExtract()) return 0;
            int bounded = Math.min(amount, maxExtract());
            int previous = energyStored();
            int extracted = super.extractEnergy(energyType.toRfUnits(bounded), simulate);
            if (!simulate && extracted > 0) changed.accept(previous, energyStored());
            return energyType.fromRfUnits(extracted);
        }

        @Override public boolean canReceive() { return super.canReceive(); }
        @Override public boolean canExtract() { return super.canExtract(); }

        private int energyStoredRf() { return energy; }
        private void setEnergyStoredRf(int stored) { energy = Math.max(0, Math.min(capacity, stored)); }
    }

    private static final class NeoForgeSidedEnergyStorage implements IEnergyStorage, RadlinkEnergyStorage {
        private final NeoForgeConfigurableEnergyStorage storage;
        private final BooleanSupplier receiveAllowed;
        private final BooleanSupplier extractAllowed;

        private NeoForgeSidedEnergyStorage(NeoForgeConfigurableEnergyStorage storage,
                                           BooleanSupplier receiveAllowed, BooleanSupplier extractAllowed) {
            this.storage = storage;
            this.receiveAllowed = receiveAllowed;
            this.extractAllowed = extractAllowed;
        }

        @Override public int receiveEnergy(int amount, boolean simulate) { return canReceive() ? storage.receiveEnergy(amount, simulate) : 0; }
        @Override public int extractEnergy(int amount, boolean simulate) { return canExtract() ? storage.extractEnergy(amount, simulate) : 0; }
        @Override public int getEnergyStored() { return storage.getEnergyStored(); }
        @Override public int getMaxEnergyStored() { return storage.getMaxEnergyStored(); }
        @Override public boolean canReceive() { return storage.canReceive() && receiveAllowed.getAsBoolean(); }
        @Override public boolean canExtract() { return storage.canExtract() && extractAllowed.getAsBoolean(); }
        @Override public EnergyType energyType() { return storage.energyType(); }
        @Override public int energyStored() { return storage.energyStored(); }
        @Override public int maxEnergyStored() { return storage.maxEnergyStored(); }
        @Override public int maxReceive() { return canReceive() ? storage.maxReceive() : 0; }
        @Override public int maxExtract() { return canExtract() ? storage.maxExtract() : 0; }
        @Override public int receive(int amount, boolean simulate) { return canReceive() ? storage.receive(amount, simulate) : 0; }
        @Override public int extract(int amount, boolean simulate) { return canExtract() ? storage.extract(amount, simulate) : 0; }
    }
}
