package org.Lyosha008.radlink.neoforge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.CustomMob;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

final class NeoForgeMobDropHandler {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final int MAX_DROP_COUNT = 1_000_000;

    private NeoForgeMobDropHandler() {
    }

    static void onMobDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof CustomMob mob)) return;
        CustomDefinitions.CustomMobDefinition definition = mob.getDefinition();
        if (definition == null || definition.dropTable == null || definition.dropTable.isEmpty()) return;

        Entity killer = event.getSource().getEntity();
        if (killer == null) killer = event.getSource().getDirectEntity();
        int lootingLevel = killer instanceof LivingEntity living ? EnchantmentHelper.getMobLooting(living) : 0;
        RandomSource random = mob.getRandom();

        for (JsonElement element : definition.dropTable) {
            if (!element.isJsonObject()) continue;
            JsonObject drop = element.getAsJsonObject();
            double chance = drop.has("chance") ? drop.get("chance").getAsDouble() : 1.0D;
            chance = Math.min(1.0D, chance + lootingLevel * 0.01D);
            if (random.nextDouble() > chance) continue;

            String type = drop.has("type") ? drop.get("type").getAsString() : "";
            if ("xp".equalsIgnoreCase(type) || "experience".equalsIgnoreCase(type)) {
                int[] range = countRange(drop, 0);
                int count = random.nextInt(range[1] - range[0] + 1) + range[0];
                String unit = drop.has("unit") ? drop.get("unit").getAsString() : "points";
                int totalXp = "levels".equalsIgnoreCase(unit) ? xpForLevel(count) - xpForLevel(count - 1) : count;
                spawnXpOrbs(mob, totalXp, random);
                continue;
            }

            String itemId = drop.has("item") ? drop.get("item").getAsString()
                : drop.has("id") ? drop.get("id").getAsString() : "";
            if (itemId.isBlank()) continue;
            ResourceLocation id = ResourceLocation.tryParse(itemId);
            Item item = id == null ? ItemStack.EMPTY.getItem() : BuiltInRegistries.ITEM.get(id);
            if (item == net.minecraft.world.item.Items.AIR) {
                LOGGER.warn("[RadLink] Unknown drop item '{}' for mob '{}'.", itemId, definition.id);
                continue;
            }

            int[] range = countRange(drop, 1);
            int count = random.nextInt(range[1] - range[0] + 1) + range[0];
            ItemStack stack = new ItemStack(item, count);
            ItemEntity itemEntity = new ItemEntity(mob.level(), mob.getX(), mob.getY() + 0.5D, mob.getZ(), stack);
            itemEntity.setPickUpDelay(10);
            itemEntity.setDeltaMovement((random.nextDouble() - 0.5D) * 0.1D, random.nextDouble() * 0.2D,
                (random.nextDouble() - 0.5D) * 0.1D);
            mob.level().addFreshEntity(itemEntity);
        }
    }

    private static int[] countRange(JsonObject drop, int defaultCount) {
        int minimum = defaultCount;
        int maximum = defaultCount;
        if (drop.has("count")) {
            JsonElement count = drop.get("count");
            if (count.isJsonArray()) {
                JsonArray values = count.getAsJsonArray();
                if (values.size() > 0) minimum = values.get(0).getAsInt();
                if (values.size() > 1) maximum = values.get(1).getAsInt();
                else maximum = minimum;
            } else {
                minimum = count.getAsInt();
                maximum = minimum;
            }
        }
        if (minimum > maximum) {
            int swap = minimum;
            minimum = maximum;
            maximum = swap;
        }
        minimum = Math.max(defaultCount, Math.min(MAX_DROP_COUNT, minimum));
        maximum = Math.max(minimum, Math.min(MAX_DROP_COUNT, maximum));
        return new int[]{minimum, maximum};
    }

    private static void spawnXpOrbs(Entity entity, int totalXp, RandomSource random) {
        while (totalXp > 0) {
            int value = splitXpOrb(totalXp);
            ExperienceOrb orb = new ExperienceOrb(entity.level(), entity.getX(), entity.getY() + 0.5D, entity.getZ(), value);
            orb.setDeltaMovement((random.nextDouble() - 0.5D) * 0.1D, random.nextDouble() * 0.2D,
                (random.nextDouble() - 0.5D) * 0.1D);
            entity.level().addFreshEntity(orb);
            totalXp -= value;
        }
    }

    private static int splitXpOrb(int totalXp) {
        if (totalXp <= 11) return totalXp;
        if (totalXp <= 21) return 11;
        if (totalXp <= 31) return 10;
        if (totalXp <= 41) return 9;
        if (totalXp <= 51) return 8;
        if (totalXp <= 61) return 7;
        if (totalXp <= 71) return 6;
        if (totalXp <= 81) return 5;
        if (totalXp <= 91) return 4;
        if (totalXp <= 101) return 3;
        if (totalXp <= 111) return 2;
        return 1;
    }

    private static int xpForLevel(int level) {
        if (level < 0) return 0;
        if (level <= 16) return level * level + 6 * level;
        if (level <= 31) return (int) (2.5D * level * level - 40.5D * level + 360.0D);
        return (int) (4.5D * level * level - 162.5D * level + 2220.0D);
    }
}
