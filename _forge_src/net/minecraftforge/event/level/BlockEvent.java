/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.event.level;

import java.util.EnumSet;
import java.util.List;

import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import com.google.common.collect.ImmutableList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraftforge.eventbus.api.Event.HasResult;

public class BlockEvent extends Event
{
    private static final boolean DEBUG = Boolean.parseBoolean(System.getProperty("forge.debugBlockEvent", "false"));

    private final LevelAccessor level;
    private final BlockPos pos;
    private final BlockState state;
    public BlockEvent(LevelAccessor level, BlockPos pos, BlockState state)
    {
        this.pos = pos;
        this.level = level;
        this.state = state;
    }

    public LevelAccessor getLevel() {return level;}
    public BlockPos getPos() {return pos;}
    public BlockState getState() {return state;}

    @Cancelable public static class BreakEvent extends BlockEvent
    {
        private final Player player;
        private int exp;

        public BreakEvent(Level level, BlockPos pos, BlockState state, Player player)
        {
            super(level, pos, state);
            this.player = player;

            if (state == null || !ForgeHooks.isCorrectToolForDrops(state, player))
            {
                this.exp = 0;
            }
            else
            {
                int fortuneLevel = player.m_21205_().getEnchantmentLevel(Enchantments.f_44987_);
                int silkTouchLevel = player.m_21205_().getEnchantmentLevel(Enchantments.f_44985_);
                this.exp = state.getExpDrop(level, level.f_46441_, pos, fortuneLevel, silkTouchLevel);
            }
        }

        public Player getPlayer() {return player;}
        public int getExpToDrop() {return this.isCanceled() ? 0 : exp;}
        public void setExpToDrop(int exp) {this.exp = exp;}
    }

    @Cancelable public static class EntityPlaceEvent extends BlockEvent {
        private final Entity entity;
        private final BlockSnapshot blockSnapshot;
        private final BlockState placedBlock;
        private final BlockState placedAgainst;

        public EntityPlaceEvent(@NotNull BlockSnapshot blockSnapshot, @NotNull BlockState placedAgainst, @Nullable Entity entity) {
            super(blockSnapshot.getLevel(), blockSnapshot.getPos(), !(entity instanceof Player) ?
                                                    blockSnapshot.getReplacedBlock() : blockSnapshot.getCurrentBlock());
            this.entity = entity;
            this.blockSnapshot = blockSnapshot;
            this.placedBlock = !(entity instanceof Player) ? blockSnapshot.getReplacedBlock() : blockSnapshot.getCurrentBlock();
            this.placedAgainst = placedAgainst;

            if (DEBUG) {
                System.out.printf("Created EntityPlaceEvent - [PlacedBlock: %s ][PlacedAgainst: %s ][Entity: %s ]\n", getPlacedBlock(), placedAgainst, entity);
            }
        }

        @Nullable public Entity getEntity() { return entity; }
        public BlockSnapshot getBlockSnapshot() { return blockSnapshot; }
        public BlockState getPlacedBlock() { return placedBlock; }
        public BlockState getPlacedAgainst() { return placedAgainst; }
    }

    @Cancelable
    public static class EntityMultiPlaceEvent extends EntityPlaceEvent
    {
        private final List<BlockSnapshot> blockSnapshots;

        public EntityMultiPlaceEvent(@NotNull List<BlockSnapshot> blockSnapshots, @NotNull BlockState placedAgainst, @Nullable Entity entity) {
            super(blockSnapshots.get(0), placedAgainst, entity);
            this.blockSnapshots = ImmutableList.copyOf(blockSnapshots);
            if (DEBUG)
            {
                System.out.printf("Created EntityMultiPlaceEvent - [PlacedAgainst: %s ][Entity: %s ]\n", placedAgainst, entity);
            }
        }

        public List<BlockSnapshot> getReplacedBlockSnapshots() {return blockSnapshots;}
    }

    @Cancelable public static class NeighborNotifyEvent extends BlockEvent {
        private final EnumSet<Direction> notifiedSides;
        private final boolean forceRedstoneUpdate;

        public NeighborNotifyEvent(Level level, BlockPos pos, BlockState state, EnumSet<Direction> notifiedSides, boolean forceRedstoneUpdate)
        {
            super(level, pos, state);
            this.notifiedSides = notifiedSides;
            this.forceRedstoneUpdate = forceRedstoneUpdate;
        }

        public EnumSet<Direction> getNotifiedSides() {return notifiedSides;}
        public boolean getForceRedstoneUpdate() {return forceRedstoneUpdate;}
    }

    @HasResult public static class CreateFluidSourceEvent extends Event {
        private final Level level;
        private final BlockPos pos;
        private final BlockState state;

        public CreateFluidSourceEvent(Level level, BlockPos pos, BlockState state) {
            this.level = level;
            this.pos = pos;
            this.state = state;
        }

        public Level getLevel() {return level;}
        public BlockPos getPos() {return pos;}
        public BlockState getState() {return state;}
    }
    @Cancelable public static class FluidPlaceBlockEvent extends BlockEvent {
        private final BlockPos liquidPos;
        private BlockState newState;
        private BlockState origState;

        public FluidPlaceBlockEvent(LevelAccessor level, BlockPos pos, BlockPos liquidPos, BlockState state) {
            super(level, pos, state);
            this.liquidPos = liquidPos;
            this.newState = state;
            this.origState = level.m_8055_(pos);
        }

        public BlockPos getLiquidPos() {return liquidPos;}
        public BlockState getNewState() {return newState;}
        public void setNewState(BlockState state) {this.newState = state;}
        public BlockState getOriginalState() {return origState;}
    }

    public static class CropGrowEvent extends BlockEvent {
        public CropGrowEvent(Level level, BlockPos pos, BlockState state) {super(level, pos, state);}

        @HasResult public static class Pre extends CropGrowEvent {
            public Pre(Level level, BlockPos pos, BlockState state) {super(level, pos, state);}}

        public static class Post extends CropGrowEvent {
            private final BlockState originalState;
            public Post(Level level, BlockPos pos, BlockState original, BlockState state)
            {
                super(level, pos, state);
                originalState = original;
            }

            public BlockState getOriginalState() {return originalState;}
        }
    }

    @Cancelable public static class FarmlandTrampleEvent extends BlockEvent {

        private final Entity entity;
        private final float fallDistance;

        public FarmlandTrampleEvent(Level level, BlockPos pos, BlockState state, float fallDistance, Entity entity)
        {
            super(level, pos, state);
            this.entity = entity;
            this.fallDistance = fallDistance;
        }

        public Entity getEntity() {return entity;}
        public float getFallDistance() {return fallDistance;}

    }
    @Cancelable public static class PortalSpawnEvent extends BlockEvent {
        private final PortalShape size;

        public PortalSpawnEvent(LevelAccessor level, BlockPos pos, BlockState state, PortalShape size) {
            super(level, pos, state);
            this.size = size;
        }

        public PortalShape getPortalSize() {return size;}
    }
    @Cancelable public static class BlockToolModificationEvent extends BlockEvent {
        private final UseOnContext context;
        private final ToolAction toolAction;
        private final boolean simulate;
        private BlockState state;

        public BlockToolModificationEvent(BlockState originalState, @NotNull UseOnContext context, ToolAction toolAction, boolean simulate)
        {
            super(context.m_43725_(), context.m_8083_(), originalState);
            this.context = context;
            this.state = originalState;
            this.toolAction = toolAction;
            this.simulate = simulate;
        }
        @Nullable public Player getPlayer() {return this.context.m_43723_();}
        public ItemStack getHeldItemStack() {return this.context.m_43722_();}
        public ToolAction getToolAction() {return this.toolAction;}
        public boolean isSimulated() {return this.simulate;}
        @NotNull public UseOnContext getContext() {return context;}
        public void setFinalState(@Nullable BlockState finalState) {this.state = finalState;}
        public BlockState getFinalState() {return state;}
    }
}
