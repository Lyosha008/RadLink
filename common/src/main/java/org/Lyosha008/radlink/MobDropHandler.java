package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.util.Random;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class MobDropHandler {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final Random RANDOM = new Random();

    @SubscribeEvent
    public static void onMobDeath(LivingDeathEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof CustomMob)) return;

        String mobId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()).getPath();
        CustomDefinitions.CustomMobDefinition definition = CustomMobRegistry.getDefinitions().get(mobId);
        if (definition == null || definition.dropTable == null || definition.dropTable.isEmpty()) return;

        Entity killer = event.getSource().getEntity();
        if (killer == null) {
            killer = event.getSource().getDirectEntity();
        }
        int lootingLevel = ForgeHooks.getLootingLevel((LivingEntity) entity, event.getSource(), 0);

        JsonArray dropTable = definition.dropTable;
        for (JsonElement entry : dropTable) {
            if (!entry.isJsonObject()) continue;
            JsonObject drop = entry.getAsJsonObject();

            double chance = 1.0;
            if (drop.has("chance")) {
                chance = drop.get("chance").getAsDouble();
            }
            double lootingBonus = lootingLevel * 0.01;
            chance = Math.min(1.0, chance + lootingBonus);
            if (RANDOM.nextDouble() > chance) continue;

            if (drop.has("type")) {
                String type = drop.get("type").getAsString();
                if ("xp".equalsIgnoreCase(type) || "experience".equalsIgnoreCase(type)) {
                    int minCount = 0;
                    int maxCount = 0;
                    if (drop.has("count")) {
                        JsonElement countElem = drop.get("count");
                        if (countElem.isJsonArray()) {
                            JsonArray countArray = countElem.getAsJsonArray();
                            if (countArray.size() >= 2) {
                                minCount = countArray.get(0).getAsInt();
                                maxCount = countArray.get(1).getAsInt();
                                if (minCount > maxCount) {
                                    int temp = minCount;
                                    minCount = maxCount;
                                    maxCount = temp;
                                }
                            } else if (countArray.size() == 1) {
                                minCount = countArray.get(0).getAsInt();
                                maxCount = minCount;
                            }
                        } else {
                            minCount = countElem.getAsInt();
                            maxCount = minCount;
                        }
                    }
                    if (minCount < 0) minCount = 0;
                    if (maxCount < minCount) maxCount = minCount;

                    int count = minCount + RANDOM.nextInt(maxCount - minCount + 1);
                    if (count <= 0) continue;

                    String unit = "points";
                    if (drop.has("unit")) {
                        unit = drop.get("unit").getAsString().toLowerCase();
                    }

                    int totalXp = count;
                    if ("levels".equalsIgnoreCase(unit)) {
                        totalXp = xpForLevel(count) - xpForLevel(count - 1);
                    }

                    spawnXpOrbs(entity, totalXp);
                    continue;
                }
            }

            String itemId = "";
            if (drop.has("item")) {
                itemId = drop.get("item").getAsString();
            } else if (drop.has("id")) {
                itemId = drop.get("id").getAsString();
            }
            if (itemId.isEmpty()) continue;

            Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(itemId));
            if (item == net.minecraft.world.item.Items.AIR) {
                LOGGER.warn("[RadLink] Unknown drop item '{}' for mob '{}'.", itemId, mobId);
                continue;
            }

            int minCount = 1;
            int maxCount = 1;
            if (drop.has("count")) {
                JsonElement countElem = drop.get("count");
                if (countElem.isJsonArray()) {
                    JsonArray countArray = countElem.getAsJsonArray();
                    if (countArray.size() >= 2) {
                        minCount = countArray.get(0).getAsInt();
                        maxCount = countArray.get(1).getAsInt();
                        if (minCount > maxCount) {
                            int temp = minCount;
                            minCount = maxCount;
                            maxCount = temp;
                        }
                    } else if (countArray.size() == 1) {
                        minCount = countArray.get(0).getAsInt();
                        maxCount = minCount;
                    }
                } else {
                    minCount = countElem.getAsInt();
                    maxCount = minCount;
                }
            }
            if (minCount < 1) minCount = 1;
            if (maxCount < minCount) maxCount = minCount;

            int count = minCount + RANDOM.nextInt(maxCount - minCount + 1);
            ItemStack stack = item.getDefaultInstance();
            stack.setCount(count);

            ItemEntity itemEntity = new ItemEntity(
                entity.level(),
                entity.getX(),
                entity.getY() + 0.5,
                entity.getZ(),
                stack
            );
            itemEntity.setPickUpDelay(10);
            itemEntity.setDeltaMovement(
                (RANDOM.nextDouble() - 0.5) * 0.1,
                RANDOM.nextDouble() * 0.2,
                (RANDOM.nextDouble() - 0.5) * 0.1
            );
            entity.level().addFreshEntity(itemEntity);
        }
    }

    private static void spawnXpOrbs(Entity entity, int totalXp) {
        if (totalXp <= 0) return;
        while (totalXp > 0) {
            int orbValue = splitXpOrb(totalXp);
            ExperienceOrb orb = new ExperienceOrb(
                entity.level(),
                entity.getX(),
                entity.getY() + 0.5,
                entity.getZ(),
                orbValue
            );
            orb.setDeltaMovement(
                (RANDOM.nextDouble() - 0.5) * 0.1,
                RANDOM.nextDouble() * 0.2,
                (RANDOM.nextDouble() - 0.5) * 0.1
            );
            entity.level().addFreshEntity(orb);
            totalXp -= orbValue;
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
        if (level <= 16) {
            return level * level + 6 * level;
        } else if (level <= 31) {
            return (int) (2.5 * level * level - 40.5 * level + 360);
        } else {
            return (int) (4.5 * level * level - 162.5 * level + 2220);
        }
    }
}