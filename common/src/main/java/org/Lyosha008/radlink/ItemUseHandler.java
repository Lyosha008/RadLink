package org.Lyosha008.radlink;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ItemUseHandler {
    private record BlockRightClick(long tick, InteractionHand hand, ResourceLocation itemId) {
    }

    private static final Map<ServerPlayer, BlockRightClick> BLOCK_RIGHT_CLICKS = new WeakHashMap<>();

    @SubscribeEvent public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.isCanceled()) {
            if (event.getEntity() instanceof ServerPlayer player
                && isDuplicateItemRightClick(player, event.getItemStack(), event.getHand())) {
                return;
            }
            dispatch(event.getEntity(), event.getItemStack(), event.getEntity().blockPosition(), "right_click");
        }
    }
    @SubscribeEvent public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.isCanceled()) {
            if (event.getEntity() instanceof ServerPlayer player) {
                ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(event.getItemStack().getItem());
                if (itemId != null) {
                    BLOCK_RIGHT_CLICKS.put(player,
                        new BlockRightClick(player.serverLevel().getGameTime(), event.getHand(), itemId));
                }
            }
            dispatch(event.getEntity(), event.getItemStack(), event.getPos(), "right_click_block");
        }
    }
    @SubscribeEvent public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!event.isCanceled() && event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
            dispatch(event.getEntity(), event.getItemStack(), event.getPos(), "left_click_block");
        }
    }
    @SubscribeEvent public static void onAttackEntity(AttackEntityEvent event) {
        if (!event.isCanceled()) {
            dispatch(event.getEntity(), event.getEntity().getMainHandItem(),
                event.getTarget().blockPosition(), "attack_entity");
        }
    }
    @SubscribeEvent public static void onInteractEntity(PlayerInteractEvent.EntityInteractSpecific event) {
        if (!event.isCanceled()) {
            dispatch(event.getEntity(), event.getItemStack(), event.getTarget().blockPosition(), "interact_entity");
        }
    }
    @SubscribeEvent public static void onItemDropped(ItemTossEvent event) {
        if (!event.isCanceled()) {
            Player player = event.getPlayer();
            if (player instanceof ServerPlayer serverPlayer) {
                dispatch(serverPlayer, event.getEntity().getItem(), serverPlayer.blockPosition(), "throw");
            }
        }
    }
    @SubscribeEvent public static void onItemEaten(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            dispatch(player, event.getItem(), player.blockPosition(), "eated");
        }
    }
    @SubscribeEvent public static void onTakeDamage(LivingHurtEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player) {
            dispatch(player, player.getMainHandItem(), player.blockPosition(), "onTakeDamage");
        }
    }
    @SubscribeEvent public static void onAttack(AttackEntityEvent event) {
        if (!event.isCanceled()) {
            dispatch(event.getEntity(), event.getEntity().getMainHandItem(),
                event.getTarget().blockPosition(), "onAttack");
        }
    }
    private static void dispatch(Player player, ItemStack stack, BlockPos position, String trigger) {
        if (!(player instanceof ServerPlayer serverPlayer) || stack.isEmpty()) {return;}

        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {return;}

        BlockState blockState = trigger.endsWith("_block")
            ? serverPlayer.serverLevel().getBlockState(position)
            : null;

        CustomDefinitions.CustomScriptDefinition globalScript = Radlink.getGlobalScriptForElement(itemId.toString());
        String droppedItemId = "throw".equalsIgnoreCase(trigger) ? itemId.toString() : null;
        executeIfTriggered(globalScript, trigger, blockState, position, serverPlayer,
            itemId.toString(), droppedItemId);

        CustomDefinitions.CustomScriptDefinition itemScript = Radlink.getItemScriptForElement(itemId.toString());
        if (itemScript == null || !matchesTrigger(itemScript, trigger)) {return;}

        if (stack.getItem() instanceof CustomItem customItem) {
            if (customItem.isProjectile()) {return;}
            if (!customItem.matchesTriggerCondition(serverPlayer)) {return;}
        }
        executeIfTriggered(itemScript, trigger, blockState, position, serverPlayer,
            itemId.toString(), droppedItemId);
    }

    private static boolean isDuplicateItemRightClick(ServerPlayer player, ItemStack stack, InteractionHand hand) {
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {
            return false;
        }

        BlockRightClick blockClick = BLOCK_RIGHT_CLICKS.get(player);
        if (blockClick == null) {
            return false;
        }

        long currentTick = player.serverLevel().getGameTime();
        if (blockClick.tick() != currentTick) {
            BLOCK_RIGHT_CLICKS.remove(player);
            return false;
        }

        if (blockClick.hand() == hand && blockClick.itemId().equals(itemId)) {
            BLOCK_RIGHT_CLICKS.remove(player);
            return true;
        }
        return false;
    }

    private static void executeIfTriggered(
        CustomDefinitions.CustomScriptDefinition script,
        String trigger,
        BlockState blockState,
        BlockPos position,
        ServerPlayer player,
        String triggerItemId,
        String droppedItemId
    ) {
        if (script == null || !matchesTrigger(script, trigger)) {
            return;
        }

        if (script.ifCondition() == null
            || ScriptEngine.checkConditions(script.ifCondition(), blockState, player.serverLevel(), position, player)) {
            ScriptEngine.tryExecuteActions(script, script.thenActions(), player.serverLevel(), position, player, false,
                triggerItemId, droppedItemId);
        }
    }
    private static boolean matchesTrigger(CustomDefinitions.CustomScriptDefinition script, String trigger) {
        if (script.trigger() == null) {
            return false;
        }

        String configuredTrigger = script.trigger().trim();
        if (trigger.equalsIgnoreCase(configuredTrigger)) {
            return true;
        }

        if ("right_click".equalsIgnoreCase(configuredTrigger)) {
            return "right_click_block".equalsIgnoreCase(trigger)
                || "interact_entity".equalsIgnoreCase(trigger);
        }
        if ("left_click".equalsIgnoreCase(configuredTrigger)) {
            return "left_click_block".equalsIgnoreCase(trigger)
                || "attack_entity".equalsIgnoreCase(trigger);
        }
        return false;
    }

}