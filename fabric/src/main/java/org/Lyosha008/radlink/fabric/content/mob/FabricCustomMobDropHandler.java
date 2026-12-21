package org.Lyosha008.radlink.fabric.content.mob;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FabricCustomMobDropHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/Fabric");

    private FabricCustomMobDropHandler() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof FabricCustomMob customMob && entity.level() instanceof ServerLevel level) {
                dropConfiguredItems(customMob, level, source);
            }
        });
    }

    private static void dropConfiguredItems(FabricCustomMob mob, ServerLevel level, DamageSource source) {
        JsonArray drops = mob.getDefinition().dropTable;
        if (drops == null || drops.isEmpty()) return;

        Entity killer = source.getEntity() == null ? source.getDirectEntity() : source.getEntity();
        int looting = killer instanceof LivingEntity living ? EnchantmentHelper.getMobLooting(living) : 0;
        RandomSource random = mob.getRandom();
        for (JsonElement element : drops) {
            if (!element.isJsonObject()) continue;
            JsonObject drop = element.getAsJsonObject();
            double chance = drop.has("chance") ? drop.get("chance").getAsDouble() : 1.0D;
            chance = Math.min(1.0D, chance + looting * 0.01D);
            if (random.nextDouble() > chance) continue;

            String type = drop.has("type") ? drop.get("type").getAsString() : "";
            if ("xp".equalsIgnoreCase(type) || "experience".equalsIgnoreCase(type)) {
                int[] range = countRange(drop.get("count"), 0);
                int count = random.nextInt(range[0], range[1] + 1);
                String unit = drop.has("unit") ? drop.get("unit").getAsString() : "points";
                int xp = "levels".equalsIgnoreCase(unit) ? xpForLevel(count) - xpForLevel(count - 1) : count;
                spawnXpOrbs(mob, level, xp, random);
                continue;
            }

            String rawItemId = drop.has("item") ? drop.get("item").getAsString()
                : drop.has("id") ? drop.get("id").getAsString() : "";
            if (rawItemId.isBlank()) continue;
            ResourceLocation itemId = ResourceLocation.tryParse(
                rawItemId.contains(":") ? rawItemId : "minecraft:" + rawItemId);
            Item item = itemId == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(itemId).orElse(Items.AIR);
            if (item == Items.AIR) {
                LOGGER.warn("Unknown drop item '{}' for Fabric custom mob '{}'.", rawItemId, mob.getType());
                continue;
            }

            int[] range = countRange(drop.get("count"), 1);
            int count = random.nextInt(Math.max(1, range[0]), Math.max(1, range[1]) + 1);
            ItemStack stack = new ItemStack(item, count);
            ItemEntity itemEntity = new ItemEntity(level, mob.getX(), mob.getY() + 0.5D, mob.getZ(), stack);
            itemEntity.setPickUpDelay(10);
            itemEntity.setDeltaMovement((random.nextDouble() - 0.5D) * 0.1D,
                random.nextDouble() * 0.2D, (random.nextDouble() - 0.5D) * 0.1D);
            level.addFreshEntity(itemEntity);
        }
    }

    static int[] countRange(JsonElement count, int defaultCount) {
        if (count == null || count.isJsonNull()) return new int[]{defaultCount, defaultCount};
        if (!count.isJsonArray()) {
            int value = Math.max(0, count.getAsInt());
            return new int[]{value, value};
        }
        JsonArray values = count.getAsJsonArray();
        if (values.isEmpty()) return new int[]{defaultCount, defaultCount};
        int min = Math.max(0, values.get(0).getAsInt());
        int max = values.size() > 1 ? Math.max(0, values.get(1).getAsInt()) : min;
        return min <= max ? new int[]{min, max} : new int[]{max, min};
    }

    private static void spawnXpOrbs(Entity entity, ServerLevel level, int totalXp, RandomSource random) {
        while (totalXp > 0) {
            int value = splitXpOrb(totalXp);
            ExperienceOrb orb = new ExperienceOrb(level, entity.getX(), entity.getY() + 0.5D, entity.getZ(), value);
            orb.setDeltaMovement((random.nextDouble() - 0.5D) * 0.1D,
                random.nextDouble() * 0.2D, (random.nextDouble() - 0.5D) * 0.1D);
            level.addFreshEntity(orb);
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