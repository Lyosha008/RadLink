package org.Lyosha008.radlink.fabric.content.item;

import com.google.gson.JsonArray;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.LoreParser;
import org.Lyosha008.radlink.fabric.FabricDynamicText;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;

public final class FabricCustomToolItem {
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/Fabric");

    private FabricCustomToolItem() {}

    public static Item create(String id, String displayName, String itemType, String tierName,
                              String hoeBlock, String hoeReplacement, Item.Properties properties,
                              CustomDefinitions.EnergyDefinition energy, JsonArray lore) {
        Tier tier = parseTier(tierName, id);
        String type = itemType == null ? "" : itemType.trim().toLowerCase(Locale.ROOT);
        return switch (type) {
            case "hoe", "hoeitem" -> new CustomHoe(tier, properties, displayName, energy, lore,
                resolveBlockId(hoeBlock, "minecraft:dirt"), resolveBlockId(hoeReplacement, "minecraft:farmland"));
            case "shovel", "shovelitem" -> new CustomShovel(tier, properties, displayName, energy, lore);
            case "axe", "axeitem" -> new CustomAxe(tier, properties, displayName, energy, lore);
            case "sword", "sworditem" -> new CustomSword(tier, properties, displayName, energy, lore);
            case "pickaxe", "pickaxeitem" -> new CustomPickaxe(tier, properties, displayName, energy, lore);
            default -> {
                LOGGER.warn("Unknown tool item_type '{}' on {}; creating a pickaxe, matching Forge behavior.", type, id);
                yield new CustomPickaxe(tier, properties, displayName, energy, lore);
            }
        };
    }

    private static Tier parseTier(String tierName, String id) {
        if (tierName == null || tierName.isBlank()) return Tiers.STONE;
        return switch (tierName.trim().toLowerCase(Locale.ROOT)) {
            case "wood", "wooden" -> Tiers.WOOD;
            case "stone" -> Tiers.STONE;
            case "iron" -> Tiers.IRON;
            case "gold", "golden" -> Tiers.GOLD;
            case "diamond" -> Tiers.DIAMOND;
            case "netherite" -> Tiers.NETHERITE;
            default -> {
                LOGGER.warn("Unknown tool tier '{}' on {}; defaulting to stone.", tierName, id);
                yield Tiers.STONE;
            }
        };
    }

    private static ResourceLocation resolveBlockId(String id, String fallback) {
        ResourceLocation location = id == null || id.isBlank() ? null : ResourceLocation.tryParse(id.trim());
        return location == null ? ResourceLocation.tryParse(fallback) : location;
    }


    private static final class CustomPickaxe extends PickaxeItem implements FabricEnergyItem {
        private final String displayName;
        private final CustomDefinitions.EnergyDefinition energy;
        private final JsonArray lore;

        private CustomPickaxe(Tier tier, Properties properties, String displayName,
                              CustomDefinitions.EnergyDefinition energy, JsonArray lore) {
            super(tier, -2, -3.0F, properties);
            this.displayName = displayName;
            this.energy = energy;
            this.lore = lore;
        }

        @Override public CustomDefinitions.EnergyDefinition energyDefinition() { return energy; }
        @Override public Component getName(ItemStack stack) { return Component.literal(FabricDynamicText.resolve(displayName)); }
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            LoreParser.parseLore(lore, tooltip, FabricDynamicText::resolve);
        }
    }

    private static final class CustomShovel extends ShovelItem implements FabricEnergyItem {
        private final String displayName;
        private final CustomDefinitions.EnergyDefinition energy;
        private final JsonArray lore;

        private CustomShovel(Tier tier, Properties properties, String displayName,
                             CustomDefinitions.EnergyDefinition energy, JsonArray lore) {
            super(tier, -1, -3.0F, properties);
            this.displayName = displayName;
            this.energy = energy;
            this.lore = lore;
        }

        @Override public CustomDefinitions.EnergyDefinition energyDefinition() { return energy; }
        @Override public Component getName(ItemStack stack) { return Component.literal(FabricDynamicText.resolve(displayName)); }
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            LoreParser.parseLore(lore, tooltip, FabricDynamicText::resolve);
        }
    }

    private static final class CustomAxe extends AxeItem implements FabricEnergyItem {
        private final String displayName;
        private final CustomDefinitions.EnergyDefinition energy;
        private final JsonArray lore;

        private CustomAxe(Tier tier, Properties properties, String displayName,
                          CustomDefinitions.EnergyDefinition energy, JsonArray lore) {
            super(tier, 0, -3.0F, properties);
            this.displayName = displayName;
            this.energy = energy;
            this.lore = lore;
        }

        @Override public CustomDefinitions.EnergyDefinition energyDefinition() { return energy; }
        @Override public Component getName(ItemStack stack) { return Component.literal(FabricDynamicText.resolve(displayName)); }
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            LoreParser.parseLore(lore, tooltip, FabricDynamicText::resolve);
        }
    }

    private static final class CustomSword extends SwordItem implements FabricEnergyItem {
        private final String displayName;
        private final CustomDefinitions.EnergyDefinition energy;
        private final JsonArray lore;

        private CustomSword(Tier tier, Properties properties, String displayName,
                            CustomDefinitions.EnergyDefinition energy, JsonArray lore) {
            super(tier, 0, -2.4F, properties);
            this.displayName = displayName;
            this.energy = energy;
            this.lore = lore;
        }

        @Override public CustomDefinitions.EnergyDefinition energyDefinition() { return energy; }
        @Override public Component getName(ItemStack stack) { return Component.literal(FabricDynamicText.resolve(displayName)); }
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            LoreParser.parseLore(lore, tooltip, FabricDynamicText::resolve);
        }
    }

    private static final class CustomHoe extends HoeItem implements FabricEnergyItem {
        private final String displayName;
        private final CustomDefinitions.EnergyDefinition energy;
        private final JsonArray lore;
        private final ResourceLocation targetBlockId;
        private final ResourceLocation replacementBlockId;

        private CustomHoe(Tier tier, Properties properties, String displayName,
                          CustomDefinitions.EnergyDefinition energy, JsonArray lore, ResourceLocation targetBlockId,
                          ResourceLocation replacementBlockId) {
            super(tier, -1, -3.0F, properties);
            this.displayName = displayName;
            this.energy = energy;
            this.lore = lore;
            this.targetBlockId = targetBlockId;
            this.replacementBlockId = replacementBlockId;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            Level level = context.getLevel();
            Player player = context.getPlayer();
            BlockPos pos = context.getClickedPos();
            ItemStack stack = context.getItemInHand();
            Block targetBlock = resolveRegisteredBlock(targetBlockId, Blocks.DIRT);
            if (player == null || !level.getBlockState(pos).is(targetBlock)) return InteractionResult.PASS;
            if (!level.isClientSide) {
                Block replacementBlock = resolveRegisteredBlock(replacementBlockId, Blocks.FARMLAND);
                level.setBlock(pos, replacementBlock.defaultBlockState(), 11);
                level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1.0F, 1.0F);
            }
            if (!player.getAbilities().instabuild) stack.hurtAndBreak(1, player, entity -> {});
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        @Override public CustomDefinitions.EnergyDefinition energyDefinition() { return energy; }
        @Override public Component getName(ItemStack stack) { return Component.literal(FabricDynamicText.resolve(displayName)); }
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            LoreParser.parseLore(lore, tooltip, FabricDynamicText::resolve);
        }
    }

    private static Block resolveRegisteredBlock(ResourceLocation id, Block fallback) {
        Block block = BuiltInRegistries.BLOCK.get(id);
        return block == Blocks.AIR ? fallback : block;
    }
}