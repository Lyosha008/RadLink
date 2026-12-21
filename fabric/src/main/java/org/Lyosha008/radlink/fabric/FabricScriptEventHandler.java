package org.Lyosha008.radlink.fabric;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.MobPathController;
import org.Lyosha008.radlink.RadlinkCommon;
import org.Lyosha008.radlink.RadlinkConfigValidator;
import org.Lyosha008.radlink.ScriptEngine;
import org.Lyosha008.radlink.ScriptRuntimeServices;
import org.Lyosha008.radlink.TeleportScheduler;
import org.Lyosha008.radlink.fabric.config.FabricContentConfig;
import org.Lyosha008.radlink.fabric.content.item.FabricProjectileItem;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.UUID;

public final class FabricScriptEventHandler {
    private record RecentUse(long tick, String itemId) {}
    private record ItemEnergyState(int amount, int capacity) {}

    private static final Map<UUID, RecentUse> RECENT_RIGHT_CLICKS = new HashMap<>();
    private static final Map<ItemStack, ItemEnergyState> ITEM_ENERGY_STATES = new IdentityHashMap<>();
    private static int normalTicks;
    private static int ultraTicks;
    private static int ultimateTicks;

    private FabricScriptEventHandler() {}

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            FabricScriptRuntime.applyStoredPrivileges(handler.getPlayer());
            reportConfigErrors(handler.getPlayer());
            ScriptEngine.processJoinScripts(handler.getPlayer());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ScriptEngine.processLeaveScripts(handler.getPlayer());
            org.Lyosha008.radlink.KeyPressTracker.onPlayerDisconnect(handler.getPlayer());
            RECENT_RIGHT_CLICKS.remove(handler.getPlayer().getUUID());
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
            ScriptEngine.processDimensionChangeScripts(player, origin.dimension().location().toString(),
                destination.dimension().location().toString()));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) ScriptEngine.processDeathEvents(player, source);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer player && amount > 0) {
                dispatchItem(player, player.getMainHandItem(), player.blockPosition(), "onTakeDamage", null);
            }
            return true;
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayer serverPlayer) {
                ScriptEngine.processBlockBreakScripts(serverPlayer, state.getBlock(), pos);
            }
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world instanceof ServerLevel level && !isDuplicateRightClick(player, level, player.getItemInHand(hand))) {
                dispatchItem(player, player.getItemInHand(hand), hit.getBlockPos(), "right_click_block",
                    level.getBlockState(hit.getBlockPos()));
            }
            return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (world instanceof ServerLevel level && !(stack.getItem() instanceof FabricProjectileItem)
                && !isDuplicateRightClick(player, level, stack)) {
                dispatchItem(player, stack, player.blockPosition(), "right_click", null);
            }
            return net.minecraft.world.InteractionResultHolder.pass(stack);
        });
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (world instanceof ServerLevel level) {
                dispatchItem(player, player.getItemInHand(hand), pos, "left_click_block", level.getBlockState(pos));
            }
            return InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (world instanceof ServerLevel) {
                ItemStack stack = player.getItemInHand(hand);
                dispatchItem(player, stack, target.blockPosition(), "attack_entity", null);
                dispatchItem(player, stack, target.blockPosition(), "onAttack", null);
            }
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (world instanceof ServerLevel) {
                dispatchItem(player, player.getItemInHand(hand), target.blockPosition(), "interact_entity", null);
            }
            return InteractionResult.PASS;
        });
        ServerTickEvents.END_SERVER_TICK.register(FabricScriptEventHandler::tick);
    }

    private static void reportConfigErrors(ServerPlayer player) {
        var contentDirectory = FabricContentConfig.getConfiguredContentDirectory();
        if (contentDirectory == null) return;
        var errors = RadlinkConfigValidator.validate(contentDirectory);
        int shown = Math.min(errors.size(), 5);
        for (int index = 0; index < shown; index++) {
            player.sendSystemMessage(Component.literal("[RadLink] " + errors.get(index).format()));
        }
        if (errors.size() > shown) {
            player.sendSystemMessage(Component.literal("[RadLink] " + (errors.size() - shown)
                + " additional configuration error(s); use /radlink validate."));
        }
    }

    public static void onItemPickup(ServerPlayer player, ItemStack stack) {
        if (player != null && stack != null && !stack.isEmpty()) {
            ScriptEngine.processItemPickupScripts(player, stack.copy());
        }
    }

    public static void onItemCraft(ServerPlayer player, ItemStack stack) {
        if (player != null && stack != null && !stack.isEmpty()) {
            ScriptEngine.processCraftScripts(player, stack.copy());
        }
    }

    public static void onBlockPlace(ServerPlayer player, BlockState placedState, BlockPos pos) {
        if (player != null && placedState != null && pos != null) {
            ScriptEngine.processBlockPlaceScripts(player, placedState, pos);
        }
    }

    private static boolean isDuplicateRightClick(Player player, ServerLevel level, ItemStack stack) {
        if (!(player instanceof ServerPlayer serverPlayer) || stack.isEmpty()) return false;
        String itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        long tick = level.getGameTime();
        RecentUse previous = RECENT_RIGHT_CLICKS.put(serverPlayer.getUUID(), new RecentUse(tick, itemId));
        return previous != null && previous.tick() == tick && previous.itemId().equals(itemId);
    }

    private static void dispatchItem(Player player, ItemStack stack, BlockPos pos, String trigger,
                                     BlockState blockState) {
        if (!(player instanceof ServerPlayer serverPlayer) || stack == null || stack.isEmpty()) return;
        ScriptEngine.processItemTrigger(serverPlayer, stack, pos, trigger, blockState);
    }

    public static void onItemDrop(ServerPlayer player, ItemStack stack) {
        dispatchItem(player, stack, player.blockPosition(), "throw", null);
    }

    public static void onItemEaten(ServerPlayer player, ItemStack stack) {
        dispatchItem(player, stack, player.blockPosition(), "eated", null);
    }

    public static void onProjectileHit(ServerLevel level, ItemStack stack, BlockPos pos, Entity entity) {
        if (level == null || stack == null || stack.isEmpty()
            || !(stack.getItem() instanceof org.Lyosha008.radlink.fabric.content.item.FabricProjectileItem)) return;
        var root = ScriptRuntimeServices.worldDataDirectory();
        if (root == null) return;
        String itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        CustomDefinitions.CustomItemDefinition definition = CustomDefinitions.loadItems(root).stream()
            .filter(candidate -> itemId.equals(normalizeItemId(candidate.id())))
            .findFirst().orElse(null);
        if (definition == null || definition.trigger() == null
            || !"right_click".equalsIgnoreCase(definition.trigger().trim())) return;
        if (!ScriptEngine.checkProjectileHitCondition(definition.ifCondition(), level, pos, entity)) return;
        ScriptEngine.executeActions(definition.thenActions(), level, pos, entity);
    }

    private static String normalizeItemId(String rawId) {
        if (rawId == null || rawId.isBlank()) return "";
        String normalized = rawId.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        return normalized.contains(":") ? normalized : RadlinkCommon.MOD_ID + ":" + normalized;
    }

    private static void tick(MinecraftServer server) {
        FabricScriptRuntime.setServer(server);
        TeleportScheduler.onServerTick(server);
        MobPathController.tick();
        pollItemEnergyChanges(server);
        for (ServerLevel level : server.getAllLevels()) {
            ScriptEngine.processPendingActionQueues(level);
        }
        ScriptEngine.processWhileLoops(server);

        normalTicks++;
        ultraTicks++;
        ultimateTicks++;
        boolean normal = normalTicks >= 20;
        boolean ultra = ultraTicks >= 2;
        boolean ultimate = ultimateTicks >= 3;
        if (normal) normalTicks = 0;
        if (ultra) ultraTicks = 0;
        if (ultimate) ultimateTicks = 0;
        if (!normal && !ultra && !ultimate) return;

        var root = ScriptRuntimeServices.worldDataDirectory();
        if (root == null) return;
        var scripts = CustomDefinitions.loadScripts(root);
        var customScripts = CustomDefinitions.loadCustomScripts(root);
        for (ServerLevel level : server.getAllLevels()) {
            for (CustomDefinitions.CustomScriptDefinition script : scripts) {
                if (shouldRun(script.getSuperLevel(), normal, ultra, ultimate)) {
                    ScriptEngine.processWorldTick(level, script, false);
                }
            }
            for (CustomDefinitions.CustomScriptDefinition script : customScripts) {
                if (shouldRun(script.getSuperLevel(), normal, ultra, ultimate)) {
                    ScriptEngine.processWorldTick(level, script, true);
                }
            }
        }
    }

    private static void pollItemEnergyChanges(MinecraftServer server) {
        Set<ItemStack> seenStacks = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ServerLevel level : server.getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                    trackItemEnergy(player.getInventory().getItem(slot), seenStacks);
                }
            }
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof ItemEntity itemEntity) {
                    trackItemEnergy(itemEntity.getItem(), seenStacks);
                }
            }
        }
        ITEM_ENERGY_STATES.keySet().removeIf(stack -> !seenStacks.contains(stack));
    }

    private static void trackItemEnergy(ItemStack stack, Set<ItemStack> seenStacks) {
        if (stack == null || stack.isEmpty()) return;
        ScriptRuntimeServices.EnergySnapshot energy = ScriptRuntimeServices.itemEnergy(stack);
        if (energy == null) return;
        seenStacks.add(stack);
        ItemEnergyState current = new ItemEnergyState(energy.stored(), energy.capacity());
        ItemEnergyState previous = ITEM_ENERGY_STATES.put(stack, current);
        if (previous != null && previous.amount() != current.amount()) {
            ScriptEngine.processItemEnergyChange(stack, previous.amount(), current.amount(), current.capacity());
        }
    }

    private static boolean shouldRun(int level, boolean normal, boolean ultra, boolean ultimate) {
        return switch (level) {
            case 0 -> normal;
            case 1 -> true;
            case 2 -> ultra;
            case 3 -> ultimate;
            default -> false;
        };
    }
}