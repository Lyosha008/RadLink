package org.Lyosha008.radlink.neoforge;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.TickEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.Lyosha008.radlink.ScriptRuntimeServices;

import java.util.Map;

final class NeoForgeArmInteractionHandler {
    private NeoForgeArmInteractionHandler() {
    }

    static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.END || player.level().isClientSide()) return;

        if (isLeftArmDisabled(player)) {
            InteractionHand leftHand = player.getMainArm() == HumanoidArm.RIGHT
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            dropHeldItem(player, leftHand);
        }
        if (isRightArmDisabled(player)) {
            InteractionHand rightHand = player.getMainArm() == HumanoidArm.RIGHT
                ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            dropHeldItem(player, rightHand);
        }
    }

    static void onAttackEntity(AttackEntityEvent event) {
        if (shouldBlockAction(event.getEntity())) event.setCanceled(true);
    }

    static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (shouldBlockAction(event.getEntity())) event.setCanceled(true);
    }

    static void onBlockInteract(PlayerInteractEvent.RightClickBlock event) {
        if (shouldBlockAction(event.getEntity())) event.setCanceled(true);
    }

    static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (shouldBlockAction(event.getEntity())) event.setCanceled(true);
    }

    static void onItemUse(PlayerInteractEvent.RightClickItem event) {
        if (shouldBlockAction(event.getEntity())) event.setCanceled(true);
    }

    static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (shouldBlockAction(event.getEntity())) event.setCanceled(true);
    }

    static boolean shouldBlockAction(Player player) {
        if (player == null) return false;
        boolean mainArmIsRight = player.getMainArm() == HumanoidArm.RIGHT;
        return mainArmIsRight ? isRightArmDisabled(player) : isLeftArmDisabled(player);
    }

    private static boolean isLeftArmDisabled(Player player) {
        double state = getArmState(player);
        return state == 2.0 || state == 4.0;
    }

    private static boolean isRightArmDisabled(Player player) {
        double state = getArmState(player);
        return state == 3.0 || state == 4.0;
    }

    private static double getArmState(Player player) {
        Map<String, Object> variables = ScriptRuntimeServices.loadWorldVariables();
        Object value = variables.get("has_arm_" + player.getUUID());
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof Boolean bool) return bool ? 1.0 : 3.0;
        return 1.0;
    }

    private static void dropHeldItem(Player player, InteractionHand hand) {
        ItemStack item = player.getItemInHand(hand);
        if (!item.isEmpty()) {
            player.drop(item.copy(), true, false);
            player.setItemInHand(hand, ItemStack.EMPTY);
        }
    }
}
