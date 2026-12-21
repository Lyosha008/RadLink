package org.Lyosha008.radlink.fabric.content.item;

import com.google.gson.JsonArray;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.fabric.FabricDynamicText;

import java.util.List;

public final class FabricProjectileItem extends Item implements FabricEnergyItem {
    private final String displayName;
    private final CustomDefinitions.EnergyDefinition energy;
    private final JsonArray lore;

    public FabricProjectileItem(Properties properties, String displayName,
                                CustomDefinitions.EnergyDefinition energy, JsonArray lore) {
        super(properties);
        this.displayName = displayName;
        this.energy = energy;
        this.lore = lore;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel serverLevel) {
            Snowball projectile = new Snowball(serverLevel, player);
            ItemStack projectileStack = stack.copy();
            projectileStack.setCount(1);
            projectile.setItem(projectileStack);
            projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.5F, 1.0F);
            serverLevel.addFreshEntity(projectile);
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL, 0.5F,
                0.4F / player.getRandom().nextFloat() + 0.8F);
            if (!player.getAbilities().instabuild) stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(FabricDynamicText.resolve(displayName));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        FabricCustomArmorItem.appendLore(lore, tooltip);
    }

    @Override
    public CustomDefinitions.EnergyDefinition energyDefinition() {
        return energy;
    }
}