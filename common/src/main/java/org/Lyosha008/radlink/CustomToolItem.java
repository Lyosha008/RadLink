package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;

public class CustomToolItem {
    private static final Logger LOGGER = LogManager.getLogger();

    private static Tier parseToolTier(String tierName) {
        if (tierName == null || tierName.isBlank()) {
            return Tiers.STONE;
        }
        switch (tierName.trim().toLowerCase()) {
            case "wood":
            case "wooden":
                return Tiers.WOOD;
            case "stone":
                return Tiers.STONE;
            case "iron":
                return Tiers.IRON;
            case "gold":
            case "golden":
                return Tiers.GOLD;
            case "diamond":
                return Tiers.DIAMOND;
            case "netherite":
                return Tiers.NETHERITE;
            default:
                LOGGER.warn("[RadLink] Unknown tool tier '{}', defaulting to STONE.", tierName);
                return Tiers.STONE;
        }
    }

    public static net.minecraft.world.item.Item createTool(
        String itemId,
        String displayName,
        String itemType,
        String toolTier,
        Float toolSpeed,
        Float toolAttackDamage,
        String hoeBlock,
        String hoeReplacement,
        net.minecraft.world.item.Item.Properties properties,
        String trigger,
        JsonObject ifCondition,
        JsonArray lore
    ) {
        Tier tier = parseToolTier(toolTier);
        String type = itemType != null ? itemType.trim().toLowerCase() : "";

        switch (type) {
            case "hoe":
            case "hoeitem":
                return createHoe(tier, hoeBlock, hoeReplacement, properties, itemId, displayName,
                    trigger, ifCondition, lore);
            case "pickaxe":
            case "pickaxeitem":
                return new CustomPickaxeItem(tier, properties, itemId, displayName, trigger, ifCondition, lore);
            case "shovel":
            case "shovelitem":
                return new CustomShovelItem(tier, properties, itemId, displayName, trigger, ifCondition, lore);
            case "axe":
            case "axeitem":
                return new CustomAxeItem(tier, properties, itemId, displayName, trigger, ifCondition, lore);
            case "sword":
            case "sworditem":
                return new CustomSwordItem(tier, properties, itemId, displayName, trigger, ifCondition, lore);
            default:
                LOGGER.warn("[RadLink] Unknown tool type '{}' for item '{}', creating as pickaxe.", type, itemId);
                return new CustomPickaxeItem(tier, properties, itemId, displayName, trigger, ifCondition, lore);
        }
    }

    private static net.minecraft.world.item.Item createHoe(
        Tier tier, String hoeBlock, String hoeReplacement,
        net.minecraft.world.item.Item.Properties properties,
        String itemId, String displayName, String trigger, JsonObject ifCondition, JsonArray lore
    ) {
        Block targetBlock = Blocks.DIRT;
        Block replacementBlock = Blocks.FARMLAND;

        if (hoeBlock != null && !hoeBlock.isBlank()) {
            Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(hoeBlock.trim()));
            if (b != Blocks.AIR) {
                targetBlock = b;
            }
        }
        if (hoeReplacement != null && !hoeReplacement.isBlank()) {
            Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(hoeReplacement.trim()));
            if (b != Blocks.AIR) {
                replacementBlock = b;
            }
        }

        return new CustomHoeItem(tier, properties, itemId, displayName, targetBlock, replacementBlock,
            trigger, ifCondition, lore);
    }

    @SuppressWarnings("deprecation")
    public static class CustomPickaxeItem extends PickaxeItem {
        private final String id;
        private final String displayName;
        private final String trigger;
        private final JsonObject ifCondition;
        private final JsonArray lore;

        public CustomPickaxeItem(Tier tier, net.minecraft.world.item.Item.Properties properties,
                                 String id, String displayName, String trigger,
                                 JsonObject ifCondition, JsonArray lore) {
            super(tier, -2, -3.0F, properties);
            this.id = id;
            this.displayName = displayName;
            this.trigger = trigger;
            this.ifCondition = ifCondition;
            this.lore = lore;
        }

        @Override
        public Component getName(net.minecraft.world.item.ItemStack stack) {
            return DynamicText.itemName(displayName, Radlink.itemTranslationKey(id));
        }

        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, Level level,
                                     List<Component> tooltip, TooltipFlag flag) {
            LoreParser.parseLore(this.lore, tooltip, DynamicText::resolveForClient);
        }
    }

    @SuppressWarnings("deprecation")
    public static class CustomShovelItem extends ShovelItem {
        private final String id;
        private final String displayName;
        private final String trigger;
        private final JsonObject ifCondition;
        private final JsonArray lore;

        public CustomShovelItem(Tier tier, net.minecraft.world.item.Item.Properties properties,
                                String id, String displayName, String trigger,
                                JsonObject ifCondition, JsonArray lore) {
            super(tier, -1, -3.0F, properties);
            this.id = id;
            this.displayName = displayName;
            this.trigger = trigger;
            this.ifCondition = ifCondition;
            this.lore = lore;
        }

        @Override
        public Component getName(net.minecraft.world.item.ItemStack stack) {
            return DynamicText.itemName(displayName, Radlink.itemTranslationKey(id));
        }

        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, Level level,
                                     List<Component> tooltip, TooltipFlag flag) {
            LoreParser.parseLore(this.lore, tooltip, DynamicText::resolveForClient);
        }
    }

    @SuppressWarnings("deprecation")
    public static class CustomHoeItem extends HoeItem {
        private final String id;
        private final String displayName;
        private final Block targetBlock;
        private final Block replacementBlock;
        private final String trigger;
        private final JsonObject ifCondition;
        private final JsonArray lore;

        public CustomHoeItem(Tier tier, net.minecraft.world.item.Item.Properties properties,
                             String id, String displayName, Block targetBlock, Block replacementBlock,
                             String trigger, JsonObject ifCondition, JsonArray lore) {
            super(tier, -1, -3.0F, properties);
            this.id = id;
            this.displayName = displayName;
            this.targetBlock = targetBlock;
            this.replacementBlock = replacementBlock;
            this.trigger = trigger;
            this.ifCondition = ifCondition;
            this.lore = lore;
        }

        @Override
        public Component getName(net.minecraft.world.item.ItemStack stack) {
            return DynamicText.itemName(displayName, Radlink.itemTranslationKey(id));
        }

        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, Level level,
                                     List<Component> tooltip, TooltipFlag flag) {
            LoreParser.parseLore(this.lore, tooltip, DynamicText::resolveForClient);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            Level level = context.getLevel();
            Player player = context.getPlayer();
            BlockPos pos = context.getClickedPos();
            ItemStack stack = context.getItemInHand();

            if (level.getBlockState(pos).is(targetBlock) && player != null) {
                if (!level.isClientSide) {
                    level.setBlock(pos, replacementBlock.defaultBlockState(), 11);
                    level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                if (!player.getAbilities().instabuild) {
                    stack.hurtAndBreak(1, player, e -> {});
                }
                return InteractionResult.sidedSuccess(level.isClientSide());
            }
            return InteractionResult.PASS;
        }
    }

    @SuppressWarnings("deprecation")
    public static class CustomAxeItem extends AxeItem {
        private final String id;
        private final String displayName;
        private final String trigger;
        private final JsonObject ifCondition;
        private final JsonArray lore;

        public CustomAxeItem(Tier tier, net.minecraft.world.item.Item.Properties properties,
                             String id, String displayName, String trigger,
                             JsonObject ifCondition, JsonArray lore) {
            super(tier, 0, -3.0F, properties);
            this.id = id;
            this.displayName = displayName;
            this.trigger = trigger;
            this.ifCondition = ifCondition;
            this.lore = lore;
        }

        @Override
        public Component getName(net.minecraft.world.item.ItemStack stack) {
            return DynamicText.itemName(displayName, Radlink.itemTranslationKey(id));
        }

        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, Level level,
                                     List<Component> tooltip, TooltipFlag flag) {
            LoreParser.parseLore(this.lore, tooltip, DynamicText::resolveForClient);
        }
    }

    @SuppressWarnings("deprecation")
    public static class CustomSwordItem extends SwordItem {
        private final String id;
        private final String displayName;
        private final String trigger;
        private final JsonObject ifCondition;
        private final JsonArray lore;

        public CustomSwordItem(Tier tier, net.minecraft.world.item.Item.Properties properties,
                               String id, String displayName, String trigger,
                               JsonObject ifCondition, JsonArray lore) {
            super(tier, 0, -2.4F, properties);
            this.id = id;
            this.displayName = displayName;
            this.trigger = trigger;
            this.ifCondition = ifCondition;
            this.lore = lore;
        }

        @Override
        public Component getName(net.minecraft.world.item.ItemStack stack) {
            return DynamicText.itemName(displayName, Radlink.itemTranslationKey(id));
        }

        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, Level level,
                                     List<Component> tooltip, TooltipFlag flag) {
            LoreParser.parseLore(this.lore, tooltip, DynamicText::resolveForClient);
        }
    }
}
