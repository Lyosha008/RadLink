package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import java.util.List;

public class CustomItem extends Item {
    private final String id;
    private final String displayName;
    private final boolean food;
    private final boolean projectile;
    private final Integer eatDuration;
    private final String trigger;
    private final JsonObject ifCondition;
    private final JsonArray lore;

    public CustomItem(
        String id,
        String displayName,
        Item.Properties properties,
        boolean food,
        boolean projectile,
        Integer eatDuration,
        String trigger,
        JsonObject ifCondition,
        JsonArray lore
    ) {
        super(properties);
        this.id = id;
        this.displayName = displayName;
        this.food = food;
        this.projectile = projectile;
        this.eatDuration = eatDuration;
        this.trigger = trigger;
        this.ifCondition = ifCondition;
        this.lore = lore;
    }

    @Override
    public Component getName(ItemStack stack) {
        return DynamicText.itemName(displayName, Radlink.itemTranslationKey(id));
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return !food || eatDuration == null ? super.getUseDuration(stack) : eatDuration;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        LoreParser.parseLore(this.lore, tooltip, DynamicText::resolveForClient);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack itemStack = player.getItemInHand(hand);
        if (food) {
            return super.use(level, player, hand);
        }

        if (projectile) {
            if (level instanceof ServerLevel serverLevel) {
                CustomProjectile snowball = new CustomProjectile(serverLevel, player);
                ItemStack projectileStack = itemStack.copy();
                projectileStack.setCount(1);
                snowball.setItem(projectileStack);
                snowball.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.5F, 1.0F);
                serverLevel.addFreshEntity(snowball);
                serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL, 0.5F,
                    0.4F / player.getRandom().nextFloat() + 0.8F);

                if (!player.getAbilities().instabuild) {
                    itemStack.shrink(1);
                }
            }
            return InteractionResultHolder.sidedSuccess(itemStack, level.isClientSide());
        }

        if (trigger == null || !"right_click".equalsIgnoreCase(trigger.trim())) {
            return super.use(level, player, hand);
        }

        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)
            || !matchesTriggerCondition(player)) {
            return InteractionResultHolder.pass(itemStack);
        }

        if (ifCondition != null
            && !ScriptEngine.checkConditions(ifCondition, null, serverLevel, player.blockPosition(), player)) {
            return InteractionResultHolder.pass(itemStack);
        }

        return InteractionResultHolder.sidedSuccess(itemStack, level.isClientSide());
    }

    public boolean matchesTriggerCondition(Player player) {
        return ifCondition == null || !ifCondition.has("player") || matchesCondition(player, ifCondition);
    }

    public boolean isProjectile() {return projectile;}

    private static boolean matchesCondition(Player player, JsonObject condition) {
        if (condition == null || condition.isJsonNull()) {
            return true;
        }

        JsonElement playerConditionElement = condition.get("player");
        if (playerConditionElement == null || !playerConditionElement.isJsonObject()) {
            return false;
        }
        JsonObject playerCondition = playerConditionElement.getAsJsonObject();

        JsonElement helmetSlot = playerCondition.get("helmet_slot");
        if (helmetSlot == null || !helmetSlot.isJsonObject()) {
            return false;
        }

        JsonElement chestSlot = playerCondition.get("chest_slot");
        if (chestSlot == null || !chestSlot.isJsonObject()) {
            return false;
        }

        return matchesEquipmentRule(player.getItemBySlot(EquipmentSlot.HEAD), helmetSlot)
                && matchesEquipmentRule(player.getItemBySlot(EquipmentSlot.CHEST), chestSlot);
    }

    @SuppressWarnings("deprecation")
    private static boolean matchesEquipmentRule(ItemStack stack, JsonElement ruleElement) {
        JsonElement equals = ruleElement.getAsJsonObject().get("==");
        if (equals == null || equals.isJsonNull()) {
            return false;
        }

        String actualId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return equals.getAsString().equalsIgnoreCase(actualId);
    }
}
