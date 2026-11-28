package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraftforge.registries.ForgeRegistries;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SuppressWarnings("deprecation")
public class ScriptEngine {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final Set<String> invalidTimeCyclesLogged = new HashSet<>();
    private static boolean isNewDayThisTick = false;
    private static long lastProcessedTick = -1;

    private static final Map<UUID, Long> playerDeathTracker = new HashMap<>();
    private static final long DEATH_EVENT_DEBOUNCE_TICKS = 5;

    private static final Map<String, Integer> limitedResponseCount = new HashMap<>();

    private static final Map<String, Boolean> areaStateTracker = new HashMap<>();
    private static final Map<String, String> equipStateTracker = new HashMap<>();
    private static final Map<UUID, Double> lastDamageTracker = new HashMap<>();

    private static final java.util.Map<UUID, PendingActionQueue> pendingActionQueues = new java.util.HashMap<>();

    private static class PendingActionQueue {
        final JsonArray actions;
        final ServerLevel level;
        final BlockPos pos;
        final Entity entity;
        final CustomDefinitions.CustomScriptDefinition script;
        final boolean isCustomScript;
        int currentIndex;
        int ticksRemaining;

        PendingActionQueue(JsonArray actions, ServerLevel level, BlockPos pos, Entity entity,
                                                                      CustomDefinitions.CustomScriptDefinition script,
                                                                      boolean isCustomScript) {
            this.actions = actions;
            this.level = level;
            this.pos = pos;
            this.entity = entity;
            this.script = script;
            this.isCustomScript = isCustomScript;
            this.currentIndex = 0;
            this.ticksRemaining = 0;
        }
    }

    public static void resetCaches() {
        invalidTimeCyclesLogged.clear();
        isNewDayThisTick = false;
        lastProcessedTick = -1;
        playerDeathTracker.clear();
        limitedResponseCount.clear();
        areaStateTracker.clear();
        equipStateTracker.clear();
        lastDamageTracker.clear();
    }

    public static void processDeathEvents(ServerPlayer player, DamageSource source) {
        if (player == null || player.level().isClientSide()) return;

        UUID playerUUID = player.getUUID();
        long currentTick = player.level().getGameTime();

        if (playerDeathTracker.containsKey(playerUUID)) {
            long lastDeathTick = playerDeathTracker.get(playerUUID);
            if (currentTick - lastDeathTick < DEATH_EVENT_DEBOUNCE_TICKS) return;
        }

        playerDeathTracker.put(playerUUID, currentTick);

        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();

        Path worldDataDir = Radlink.resolveWorldDataDir();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition();
            if (ifObj == null) continue;

            JsonObject nestedIf = null;
            if (ifObj.has("If") && ifObj.get("If").isJsonObject()) nestedIf = ifObj.getAsJsonObject("If");

            if (nestedIf != null && checkNestedCondition(nestedIf, level, pos, player, source)) {
                executeActions(script.thenActions(), level, pos, player);
            }
        }
    }

    @SuppressWarnings("unchecked")
    public static boolean evaluateCondition(Map<String, Object> conditionMap, Player player) {
        if (conditionMap.containsKey("or")) {
            Object orObj = conditionMap.get("or");
            if (orObj instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> subCond) {
                        if (evaluateCondition((Map<String, Object>) subCond, player)) return true;
                    }
                }
                return false;
            }
        }

        if (conditionMap.containsKey("var")) {
            String varName = conditionMap.get("var").toString();
            if (varName.startsWith("${entity_") && varName.endsWith("}")) {
                String cleanName = varName.substring(9, varName.length() - 1);
                Object val = Radlink.loadWorldVariables().get(cleanName + "_" + player.getUUID());

                double numVal = (val instanceof Number n) ? n.doubleValue() : (val == null ? 0.0 : 1.0);

                if (conditionMap.containsKey("==")) {
                    double target = ((Number) conditionMap.get("==")).doubleValue();
                    return numVal == target;
                }
            }
        }

        return false;
    }

    private static boolean checkNestedCondition(JsonObject varCheck, ServerLevel level,
                                                                 BlockPos pos,Entity entity,DamageSource damageSource) {
        if (damageSource != null && varCheck.has("entity")) {
            JsonElement entElem = varCheck.get("entity");
            if (entElem.isJsonArray()) {
                for (JsonElement elem : entElem.getAsJsonArray()) {
                    if (elem.isJsonObject() && checkDeathCondition(elem.getAsJsonObject(), entity, damageSource)) {
                        return checkNestedCondition(varCheck, level, pos, entity);
                    }
                }
                return false;
            }
        }
        return checkNestedCondition(varCheck, level, pos, entity);
    }

    private static boolean checkDeathCondition(JsonObject entityCondition,
                                                                              Entity entity,DamageSource damageSource) {

        if (entityCondition.has("==") && entityCondition.get("==").getAsString().equalsIgnoreCase("player")) {
            if (!(entity instanceof ServerPlayer)) return false;

            if (entityCondition.has("died_of")) {
                String expectedType = entityCondition.get("died_of").getAsString().toLowerCase();
                return matchesDamageType(expectedType, damageSource);
            }
            return true;
        }
        return false;
    }

    private static boolean matchesDamageType(String expectedType, DamageSource source) {
        return switch (expectedType) {
            case "explosion" -> source.is(DamageTypeTags.IS_EXPLOSION);
            case "fall" -> source.is(DamageTypeTags.IS_FALL);
            case "fire" -> source.is(DamageTypeTags.IS_FIRE);
            case "projectile" -> source.is(DamageTypeTags.IS_PROJECTILE);
            case "drowning" -> source.is(DamageTypes.DROWN);
            default -> source.getMsgId().equalsIgnoreCase(expectedType);
        };
    }

    public static boolean isSuperScript(JsonObject json) {
        if (json == null) return false;
        if (json.has("super")) {
            JsonElement superElem = json.get("super");
            if (superElem.isJsonPrimitive()) {
                com.google.gson.JsonPrimitive prim = superElem.getAsJsonPrimitive();
                if (prim.isBoolean() && prim.getAsBoolean()) return true;
                if (prim.isNumber()) {
                    try {
                        int level = prim.getAsInt();
                        if (level >= 1 && level <= 3) return true;
                    } catch (NumberFormatException e) {
                        // ignore
                    }
                }
            }
        }
        if (json.has("if") && json.get("if").isJsonObject()) {
            JsonObject ifObj = json.getAsJsonObject("if");
            if (ifObj.has("super")) {
                JsonElement superElem = ifObj.get("super");
                if (superElem.isJsonPrimitive()) {
                    com.google.gson.JsonPrimitive prim = superElem.getAsJsonPrimitive();
                    if (prim.isBoolean() && prim.getAsBoolean()) return true;
                    if (prim.isNumber()) {
                        try {
                            int level = prim.getAsInt();
                            if (level >= 1 && level <= 3) return true;
                        } catch (NumberFormatException e) {
                            // ignore
                        }
                    }
                }
            }
        }
        return false;
    }

    public static String formatTextWithVariables(String text,ServerLevel level,BlockPos pos,Entity entity) {
        if (text == null || !text.contains("$")) return text;

        Pattern pattern = Pattern.compile("\\$[{\\(]([^}\\)]+)[}\\)]");
        Matcher matcher = pattern.matcher(text);

        Map<String, Object> vars = Radlink.loadWorldVariables();
        StringBuilder sb = new StringBuilder();

        while (matcher.find()) {
            String rawVarName = matcher.group(1);

            if ("player".equalsIgnoreCase(rawVarName) && entity != null) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(entity.getName().getString()));
                continue;
            }

            String resolvedKey = resolveVarName(rawVarName, level, pos, entity);

            Object val = vars.get(resolvedKey);

            if (val == null) {
                if (vars.containsKey("global_" + rawVarName)) {
                    val = vars.get("global_" + rawVarName);
                } else if (vars.containsKey(rawVarName)) {
                    val = vars.get(rawVarName);
                } else {
                    val = 0.0;
                }
            }

            matcher.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf(val)));
        }
        matcher.appendTail(sb);

        return sb.toString();
    }

    public static String formatTextWithVariables(String text, ServerLevel level, BlockPos pos) {
        return formatTextWithVariables(text, level, pos, null);
    }

    public static void clearBlockVariables(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) return;

        Map<String, Object> vars = Radlink.loadWorldVariables();
        String posSuffix = "_" + level.dimension().location().getPath()+"_"+pos.getX()+"_"+pos.getY() +"_"+pos.getZ();

        boolean changed = vars.keySet().removeIf(key -> key.endsWith(posSuffix));

        if (changed) {
            Radlink.saveWorldVariables(vars);
        }
    }

    private static boolean hasDeathCondition(JsonObject ifObj) {
        if (ifObj == null) return false;

        JsonObject nestedIf = null;
        if (ifObj.has("If") && ifObj.get("If").isJsonObject()) nestedIf = ifObj.getAsJsonObject("If");

        if (nestedIf != null) {
            if (nestedIf.has("entity")) {
                JsonElement entElem = nestedIf.get("entity");
                if (entElem.isJsonArray()) {
                    for (JsonElement elem : entElem.getAsJsonArray()) {
                        if (elem.isJsonObject()) {
                            JsonObject entityObj = elem.getAsJsonObject();
                            if (entityObj.has("died_of")) {
                                return true;
                            }
                        }
                    }
                } else if (entElem.isJsonObject()) {
                    JsonObject entityObj = entElem.getAsJsonObject();
                    if (entityObj.has("died_of")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static void processPendingActionQueues(ServerLevel level) {
        pendingActionQueues.entrySet().removeIf(entry -> {
            PendingActionQueue queue = entry.getValue();
            if (queue.ticksRemaining > 0) {
                queue.ticksRemaining--;
                return false;
            }
            if (queue.currentIndex >= queue.actions.size()) {
                return true;
            }
            JsonElement elem = queue.actions.get(queue.currentIndex);
            if (elem.isJsonObject()) {
                JsonObject action = elem.getAsJsonObject();
                if ((action.has("wait") || action.has("delay")) && queue.currentIndex + 1 < queue.actions.size()) {
                    JsonElement waitElem = action.has("wait") ? action.get("wait") : action.get("delay");
                    int waitTicks = parseTimeWithUnit(waitElem);
                    if (waitTicks > 0) {
                        queue.ticksRemaining = waitTicks;
                        queue.currentIndex++;
                        return false;
                    }
                }
                executSingleAction(action, queue.level, queue.pos, queue.entity, queue.isCustomScript);
                queue.currentIndex++;
                if (queue.currentIndex >= queue.actions.size()) {
                    return true;
                }
            } else {
                queue.currentIndex++;
            }
            return false;
        });
    }

    public static void processWorldTick(ServerLevel level, CustomDefinitions.CustomScriptDefinition script, boolean isCustomScript){
        JsonObject ifObj = script.ifCondition();
        if (ifObj == null) return;

        String who = ifObj.has("who") ? ifObj.get("who").getAsString() : "block";

        if ("time".equalsIgnoreCase(who)) {
            if (!Level.OVERWORLD.equals(level.dimension())) return;
            if (!ifObj.has("timeCycles") || !ifObj.get("timeCycles").isJsonObject()) return;

            JsonObject timeCycles = ifObj.getAsJsonObject("timeCycles");
            if (timeCycles.has("every")) {
                long intervalDays = parseEveryDays(timeCycles.get("every"), ifObj);
                if (intervalDays <= 0) return;

                long currentDay = level.getDayTime() / 24000L;
                if (currentDay == 0 || currentDay % intervalDays != 0) return;

                String variableKey = getTimeCycleVariableKey(script, ifObj);
                Map<String, Object> variables = Radlink.loadWorldVariables();
                if (parseLong(variables.get(variableKey), -1L) == currentDay) return;
                if (!checkConditions(ifObj, null, level, null, null)) return;

                variables.put(variableKey, (double) currentDay);
                Radlink.saveWorldVariables(variables);
                tryExecuteActions(script, script.thenActions(), level, null, null, isCustomScript);
            } else if (timeCycles.has("now") && checkConditions(ifObj, null, level, null, null)) {
                tryExecuteActions(script, script.thenActions(), level, null, null, isCustomScript);
            }
            return;
        }

        if ("entity".equalsIgnoreCase(who)) {
            if (hasDeathCondition(ifObj)) return;
            for (Entity entity : level.getAllEntities()) {
                if (checkConditions(ifObj, null, level, entity.blockPosition(), entity)) {
                    tryExecuteActions(script, script.thenActions(), level, entity.blockPosition(), entity, isCustomScript);
                }
            }
            return;
        }

        if ("area".equalsIgnoreCase(who)) {
            processAreaScripts(level, script, ifObj, isCustomScript);
            return;
        }

        if ("equip".equalsIgnoreCase(who)) {
            processEquipScripts(level, script, ifObj, isCustomScript);
            return;
        }

        if ("damage".equalsIgnoreCase(who)) {
            processDamageScripts(level, script, ifObj, isCustomScript);
            return;
        }

        if ("join".equalsIgnoreCase(who) || "leave".equalsIgnoreCase(who) || "block_break".equalsIgnoreCase(who)
                                                                                || "item_craft".equalsIgnoreCase(who)) {
            return;
        }

        String targetBlockId = null;
        if (ifObj.has("block") && ifObj.get("block").isJsonObject()) {
            JsonObject blockCheck = ifObj.getAsJsonObject("block");
            if (blockCheck.has("==")) {
                targetBlockId = blockCheck.get("==").getAsString();
            }
        }

        if (targetBlockId == null) return;

        for (ServerPlayer player : level.players()) {
            ChunkPos playerChunk = player.chunkPosition();
            int radius = 2;

            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(playerChunk.x + x, playerChunk.z + z);
                    if (chunk == null) continue;

                    for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                        BlockPos pos = entry.getKey();
                        BlockState state = chunk.getBlockState(pos);
                        ResourceLocation loc = BuiltInRegistries.BLOCK.getKey(state.getBlock());

                        if (loc.toString().equalsIgnoreCase(targetBlockId) ||
                                                                        loc.getPath().equalsIgnoreCase(targetBlockId)) {
                            if (checkConditions(ifObj,state,level,pos,null)) tryExecuteActions(script,
                                                                                   script.thenActions(),level,pos,null, isCustomScript);
                        }
                    }
                }
            }
        }
    }

    private static void processAreaScripts(ServerLevel level, CustomDefinitions.CustomScriptDefinition script,
                                                                      JsonObject ifObj, boolean isCustomScript) {
        JsonObject areaDef = ifObj.has("area") && ifObj.get("area").isJsonObject()
                ? ifObj.getAsJsonObject("area") : ifObj;

        double minX = parseDouble(areaDef.get("min_x"));
        double minY = parseDouble(areaDef.get("min_y"));
        double minZ = parseDouble(areaDef.get("min_z"));
        double maxX = parseDouble(areaDef.get("max_x"));
        double maxY = parseDouble(areaDef.get("max_y"));
        double maxZ = parseDouble(areaDef.get("max_z"));

        if (minX > maxX) { double t = minX; minX = maxX; maxX = t; }
        if (minY > maxY) { double t = minY; minY = maxY; maxY = t; }
        if (minZ > maxZ) { double t = minZ; minZ = maxZ; maxZ = t; }

        String scriptSig = getAreaScriptSignature(script, ifObj);

        String entityFilter = ifObj.has("entity") ? ifObj.get("entity").getAsString() : "player";

        List<Entity> entitiesToCheck = new java.util.ArrayList<>();
        if ("player".equalsIgnoreCase(entityFilter)) {
            entitiesToCheck.addAll(level.players());
        } else if ("any".equalsIgnoreCase(entityFilter) || "all".equalsIgnoreCase(entityFilter)) {
            level.getAllEntities().forEach(entitiesToCheck::add);
        } else {
            for (Entity e : level.getAllEntities()) {
                ResourceLocation eid = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
                if (eid != null && (eid.toString().equalsIgnoreCase(entityFilter) || eid.getPath()
                                                                                     .equalsIgnoreCase(entityFilter))) {
                    entitiesToCheck.add(e);
                }
            }
        }

        JsonObject thenObj = script.thenActions() != null && script.thenActions().isJsonObject()
                ? script.thenActions().getAsJsonObject() : null;
        boolean hasOnEnter = thenObj != null && thenObj.has("on_enter");
        boolean hasOnLeave = thenObj != null && thenObj.has("on_leave");
        boolean hasThen = thenObj != null && thenObj.has("then");

        for (Entity entity : entitiesToCheck) {
            if (!entity.isAlive()) continue;

            String key = entity.getUUID() + ":" + scriptSig;
            boolean wasInside = areaStateTracker.getOrDefault(key, false);

            double ex = entity.getX();
            double ey = entity.getY();
            double ez = entity.getZ();

            boolean isInside = ex >= minX && ex <= maxX && ey >= minY && ey <= maxY && ez >= minZ && ez <= maxZ;

            if (isInside && !checkConditions(ifObj, null, level, entity.blockPosition(), entity)) {
                isInside = false;
            }

            areaStateTracker.put(key, isInside);

            if (isInside && !wasInside) {
                if (hasOnEnter) {
                    tryExecuteActions(script, thenObj.get("on_enter"), level, entity.blockPosition(), entity,
                                                                                          isCustomScript);
                } else if (hasThen) {
                    tryExecuteActions(script, thenObj.get("then"), level, entity.blockPosition(), entity,
                                                                                          isCustomScript);
                }
            } else if (!isInside && wasInside) {
                if (hasOnLeave) {
                    tryExecuteActions(script, thenObj.get("on_leave"), level, entity.blockPosition(), entity,
                                                                                          isCustomScript);
                }
            }
        }
    }

    private static String getAreaScriptSignature(CustomDefinitions.CustomScriptDefinition script,JsonObject ifObj){
        StringBuilder sb = new StringBuilder();
        if (ifObj.has("area") && ifObj.get("area").isJsonObject()) {
            sb.append(ifObj.getAsJsonObject("area").toString());
        } else {
            sb.append(ifObj.toString());
        }
        return sb.toString();
    }

    private static double parseDouble(JsonElement elem) {
        if (elem == null || elem.isJsonNull()) return 0.0;
        return parseDouble(elem.getAsDouble());
    }

    private static void processEquipScripts(ServerLevel level, CustomDefinitions.CustomScriptDefinition script,
                                                                      JsonObject ifObj, boolean isCustomScript) {
        String entityFilter = ifObj.has("entity") ? ifObj.get("entity").getAsString() : "player";
        String itemFilter = ifObj.has("item") ? ifObj.get("item").getAsString() : null;

        List<LivingEntity> entitiesToCheck = new java.util.ArrayList<>();
        if ("player".equalsIgnoreCase(entityFilter)) {
            entitiesToCheck.addAll(level.players());
        } else if ("any".equalsIgnoreCase(entityFilter) || "all".equalsIgnoreCase(entityFilter)) {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof LivingEntity living) {
                    entitiesToCheck.add(living);
                }
            }
        } else {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof LivingEntity living) {
                    ResourceLocation eid = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
                    if (eid != null && (eid.toString().equalsIgnoreCase(entityFilter) || eid.getPath()
                                                                                     .equalsIgnoreCase(entityFilter))) {
                        entitiesToCheck.add(living);
                    }
                }
            }
        }

        JsonObject thenObj = script.thenActions() != null && script.thenActions().isJsonObject()
                ? script.thenActions().getAsJsonObject() : null;
        boolean hasEquip = thenObj != null && thenObj.has("equip");
        boolean hasUnequip = thenObj != null && thenObj.has("unequip");

        for (LivingEntity entity : entitiesToCheck) {
            if (!entity.isAlive()) continue;

            String currentArmor = getArmorSignature(entity, itemFilter);
            String key = entity.getUUID() + ":" + script.id() + ":" + itemFilter;
            String previousArmor = equipStateTracker.getOrDefault(key, "");

            boolean wasEquipped = !previousArmor.isEmpty();
            boolean isEquipped = !currentArmor.isEmpty();

            equipStateTracker.put(key, currentArmor);

            if (isEquipped && !wasEquipped) {
                if (hasEquip) {
                    tryExecuteActions(script, thenObj.get("equip"), level, entity.blockPosition(), entity,
                                                                                          isCustomScript);
                }
            } else if (!isEquipped && wasEquipped) {
                if (hasUnequip) {
                    tryExecuteActions(script, thenObj.get("unequip"), level, entity.blockPosition(), entity,
                                                                                          isCustomScript);
                }
            }
        }
    }

    private static String getArmorSignature(LivingEntity entity, String itemFilter) {
        Iterable<ItemStack> armorSlots = entity.getArmorSlots();
        for (ItemStack stack : armorSlots) {
            if (stack.isEmpty()) continue;
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (itemId == null) continue;
            String idStr = itemId.toString();
            if (itemFilter != null && !itemFilter.isEmpty()) {
                if (idStr.equalsIgnoreCase(itemFilter) || itemId.getPath().equalsIgnoreCase(itemFilter)) {
                    return idStr;
                }
            } else {
                return idStr;
            }
        }
        return "";
    }

    private static void processDamageScripts(ServerLevel level, CustomDefinitions.CustomScriptDefinition script,
                                                                      JsonObject ifObj, boolean isCustomScript) {
        String entityFilter = ifObj.has("entity") ? ifObj.get("entity").getAsString() : "player";

        List<LivingEntity> entitiesToCheck = new java.util.ArrayList<>();
        if ("player".equalsIgnoreCase(entityFilter)) {
            entitiesToCheck.addAll(level.players());
        } else if ("any".equalsIgnoreCase(entityFilter) || "all".equalsIgnoreCase(entityFilter)) {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof LivingEntity living) {
                    entitiesToCheck.add(living);
                }
            }
        } else {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof LivingEntity living) {
                    ResourceLocation eid = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
                    if (eid != null && (eid.toString().equalsIgnoreCase(entityFilter) || eid.getPath()
                                                                                     .equalsIgnoreCase(entityFilter))) {
                        entitiesToCheck.add(living);
                    }
                }
            }
        }

        JsonObject thenObj = script.thenActions() != null && script.thenActions().isJsonObject()
                ? script.thenActions().getAsJsonObject() : null;
        boolean hasOnTakeDamage = thenObj != null && thenObj.has("onTakeDamage");
        boolean hasOnAttack = thenObj != null && thenObj.has("onAttack");

        for (LivingEntity entity : entitiesToCheck) {
            if (!entity.isAlive()) continue;

            UUID entityUUID = entity.getUUID();
            double currentHealth = entity.getHealth();
            double lastHealth = lastDamageTracker.getOrDefault(entityUUID, (double)entity.getMaxHealth());

            if (currentHealth < lastHealth) {
                double damageTaken = lastHealth - currentHealth;
                if (hasOnTakeDamage) {
                    tryExecuteActions(script, thenObj.get("onTakeDamage"), level, entity.blockPosition(), entity,
                                                                                          isCustomScript);
                }
            }

            LivingEntity lastTarget = entity.getLastHurtByMob();
            if (lastTarget != null && entity.getLastHurtByMobTimestamp() > 0) {
                long ticksSinceAttack = entity.level().getGameTime() - entity.getLastHurtByMobTimestamp();
                if (ticksSinceAttack < 20) {
                    if (hasOnAttack) {
                        tryExecuteActions(script, thenObj.get("onAttack"), level, entity.blockPosition(), entity,
                                                                                          isCustomScript);
                    }
                }
            }

            lastDamageTracker.put(entityUUID, currentHealth);
        }
    }

    public static void processJoinScripts(ServerPlayer player) {
        if (player == null || player.level().isClientSide()) return;

        Path worldDataDir = Radlink.resolveWorldDataDir();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition();
            if (ifObj == null) continue;

            String who = ifObj.has("who") ? ifObj.get("who").getAsString() : "";
            if (!"join".equalsIgnoreCase(who)) continue;

            if (checkConditions(ifObj, null, player.serverLevel(), player.blockPosition(), player)) {
                tryExecuteActions(script, script.thenActions(), player.serverLevel(), player.blockPosition(), player,
                                                                                          false);
            }
        }
    }

    public static void processLeaveScripts(ServerPlayer player) {
        if (player == null) return;

        Path worldDataDir = Radlink.resolveWorldDataDir();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        ServerLevel level = player.serverLevel();
        if (level == null) return;

        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition();
            if (ifObj == null) continue;

            String who = ifObj.has("who") ? ifObj.get("who").getAsString() : "";
            if (!"leave".equalsIgnoreCase(who)) continue;

            if (checkConditions(ifObj, null, level, player.blockPosition(), player)) {
                tryExecuteActions(script, script.thenActions(), level, player.blockPosition(), player, false);
            }
        }
    }

    public static void processBlockBreakScripts(ServerPlayer player,Block block,BlockPos pos) {
        if (player == null || player.level().isClientSide()) return;

        Path worldDataDir = Radlink.resolveWorldDataDir();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        ServerLevel level = player.serverLevel();
        if (level == null) return;

        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition();
            if (ifObj == null) continue;

            String who = ifObj.has("who") ? ifObj.get("who").getAsString() : "";
            if (!"block_break".equalsIgnoreCase(who)) continue;

            if (checkConditions(ifObj, null, level, pos, player)) {
                tryExecuteActions(script, script.thenActions(), level, pos, player, false);
            }
        }
    }

    public static void processCraftScripts(ServerPlayer player, ItemStack craftedStack) {
        if (player == null || player.level().isClientSide()) return;

        Path worldDataDir = Radlink.resolveWorldDataDir();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        ServerLevel level = player.serverLevel();
        if (level == null) return;

        BlockPos pos = player.blockPosition();
        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition();
            if (ifObj == null) continue;

            String who = ifObj.has("who") ? ifObj.get("who").getAsString() : "";
            if (!"item_craft".equalsIgnoreCase(who)) continue;

            if (checkConditions(ifObj, null, level, pos, player)) {
                tryExecuteActions(script, script.thenActions(), level, pos, player, false);
            }
        }
    }

    public static void processGuiOpenScripts(ServerPlayer player, String guiType) {
        if (player == null || player.level().isClientSide()) return;

        Path worldDataDir = Radlink.resolveWorldDataDir();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        String specificTrigger = "open_gui_" + guiType;

        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition();
            if (ifObj == null || !ifObj.has("who")) continue;

            String who = ifObj.get("who").getAsString();
            boolean matchingTrigger = "open_gui".equalsIgnoreCase(who)
                || specificTrigger.equalsIgnoreCase(who)
                || ("anvil".equalsIgnoreCase(guiType) && "open_gui_anvail".equalsIgnoreCase(who));
            if (!matchingTrigger) continue;

            if (checkConditions(ifObj, null, level, pos, player)) {
                tryExecuteActions(script, script.thenActions(), level, pos, player, false);
            }
        }
    }

    private static int getLimitedResponseLimit(CustomDefinitions.CustomScriptDefinition script) {
        if (script.ifCondition() == null) return -1;
        JsonObject ifObj = script.ifCondition();
        if (ifObj.has("limited_response")) {
            JsonElement elem = ifObj.get("limited_response");
            if (elem.isJsonPrimitive()) {
                return elem.getAsInt();
            }
            if (elem.isJsonObject()) {
                JsonObject lrObj = elem.getAsJsonObject();
                if (lrObj.has("times")) {
                    return lrObj.get("times").getAsInt();
                }
                if (lrObj.has("count")) {
                    return lrObj.get("count").getAsInt();
                }
                return 1;
            }
            return 1;
        }
        return -1;
    }

    private static boolean isLimitedResponseExhausted(CustomDefinitions.CustomScriptDefinition script) {
        int limit = getLimitedResponseLimit(script);
        if (limit < 0) return false;
        String id = script.id();
        int count = limitedResponseCount.getOrDefault(id, 0);
        if (count >= limit) return true;
        limitedResponseCount.put(id, count + 1);
        return false;
    }

    public static void tryExecuteActions(
        CustomDefinitions.CustomScriptDefinition script,
        JsonElement thenActions,
        ServerLevel level,
        BlockPos pos,
        Entity entity,
        boolean isCustomScript
    ) {
        if (isLimitedResponseExhausted(script)) return;
        if (containsWaitOrDelay(thenActions)) {
            JsonArray array = thenActions.isJsonArray() ? thenActions.getAsJsonArray() : null;
            if (array != null && !array.isEmpty()) {
                UUID queueId = UUID.randomUUID();
                pendingActionQueues.put(queueId, new PendingActionQueue(array, level, pos, entity, script, isCustomScript));
            }
        } else {
            executeActions(thenActions, level, pos, entity, isCustomScript);
        }
    }

    private static boolean containsWaitOrDelay(JsonElement elem) {
        if (elem == null || elem.isJsonNull()) return false;
        if (elem.isJsonArray()) {
            for (JsonElement e : elem.getAsJsonArray()) {
                if (e.isJsonObject()) {
                    JsonObject obj = e.getAsJsonObject();
                    if (obj.has("wait") || obj.has("delay")) return true;
                }
            }
        }
        return false;
    }

    public static boolean checkConditions(JsonObject ifObj, BlockState state,ServerLevel level,
                                                                                     BlockPos pos,Entity entity) {
        if (ifObj.has("timeCycles") && ifObj.get("timeCycles").isJsonObject()) {
            JsonObject tc = ifObj.getAsJsonObject("timeCycles");
            if (tc.has("now") && "isNewDay".equalsIgnoreCase(tc.get("now").getAsString())) {
                if (!isNewDay(level)) return false;
            }
        }

        if (ifObj.has("lit") && state != null) {
            boolean expectedLit = ifObj.get("lit").getAsBoolean();
            boolean actualLit = state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT);
            if (expectedLit != actualLit) return false;
        }

        if (ifObj.has("item") && entity instanceof LivingEntity living) {
            JsonElement itemElem = ifObj.get("item");

            ItemStack handItem;
            if (itemElem.isJsonObject() && itemElem.getAsJsonObject().has("hand")) {
                String hand = itemElem.getAsJsonObject().get("hand").getAsString().toLowerCase();
                handItem = "off".equalsIgnoreCase(hand) || "offhand".equalsIgnoreCase(hand)
                    ? living.getOffhandItem()
                    : living.getMainHandItem();
            } else {
                handItem = living.getMainHandItem();
            }

            String heldItemId = BuiltInRegistries.ITEM.getKey(handItem.getItem()).toString();

            if (itemElem.isJsonObject()) {
                JsonObject itemObj = itemElem.getAsJsonObject();
                if (itemObj.has("==") && !matchesResourceSelector(itemObj.get("=="), heldItemId)) return false;
                if (itemObj.has("!=") && matchesResourceSelector(itemObj.get("!="), heldItemId)) return false;
            } else if (itemElem.isJsonPrimitive()) {
                if (!matchesResourceId(itemElem.getAsString(), heldItemId)) return false;
            }
        }

        if (ifObj.has("calc") && ifObj.get("calc").isJsonObject()) {
            JsonObject calcObj = ifObj.getAsJsonObject("calc");
            if (calcObj.has("expression")) {
                String rawExpr = calcObj.get("expression").getAsString();
                String formattedExpr = formatTextWithVariables(rawExpr, level, pos, entity);

                double calcValue = evaluateMath(formattedExpr);

                if (!evalComparison(calcValue, calcObj, level, pos, entity)) {
                    return false;
                }

            }
        }


        if (ifObj.has("time_check") && ifObj.get("time_check").isJsonObject()) {
            JsonObject timeObj = ifObj.getAsJsonObject("time_check");

            if (timeObj.has("ago") && timeObj.has("time")) {
                String unit = timeObj.get("ago").getAsString();
                long requiredTime = timeObj.get("time").getAsLong();
                long requiredTicks;
                if ("second".equalsIgnoreCase(unit) || "seconds".equalsIgnoreCase(unit)||"sec".equalsIgnoreCase(unit)) {
                    requiredTicks = requiredTime * 20;
                } else if ("tick".equalsIgnoreCase(unit) || "ticks".equalsIgnoreCase(unit)) {
                    requiredTicks = requiredTime;
                } else {
                    requiredTicks = requiredTime;
                }
            }
        }

        if (ifObj.has("keyPress")) {
            JsonElement keyPressElem = ifObj.get("keyPress");
            if (entity == null) return false;

            if (keyPressElem.isJsonArray()) {
                boolean anyPressed = false;
                for (JsonElement elem : keyPressElem.getAsJsonArray()) {
                    String keyName = KeyPressTracker.normalizeKey(elem.getAsString());
                    if (KeyPressTracker.isKeyPressed(entity, keyName)) {
                        anyPressed = true;
                        break;
                    }
                }
                if (!anyPressed) return false;
            } else if (keyPressElem.isJsonObject()) {
                JsonObject kpObj = keyPressElem.getAsJsonObject();
                if (kpObj.has("==")) {
                    String keyName = KeyPressTracker.normalizeKey(kpObj.get("==").getAsString());
                    if (!KeyPressTracker.isKeyPressed(entity, keyName)) return false;
                }
                if (kpObj.has("!=")) {
                    String keyName = KeyPressTracker.normalizeKey(kpObj.get("!=").getAsString());
                    if (KeyPressTracker.isKeyPressed(entity, keyName)) return false;
                }
            } else {
                String keyName = KeyPressTracker.normalizeKey(keyPressElem.getAsString());
                if (!KeyPressTracker.isKeyPressed(entity, keyName)) return false;
            }
        }

        if (state != null) {
            for (Map.Entry<String, JsonElement> entry : ifObj.entrySet()) {
                String key = entry.getKey();
                if (key.equalsIgnoreCase("block") || key.equalsIgnoreCase("who") || key.equalsIgnoreCase("If") ||
                    key.equalsIgnoreCase("timeCycles") || key.equalsIgnoreCase("query") ||
                    key.equalsIgnoreCase("lit") || key.equalsIgnoreCase("keyPress")) continue;

                Property<?> property = state.getBlock().getStateDefinition().getProperty(key);
                if (property != null) {
                    String actualVal = state.getValue(property).toString();
                    if (entry.getValue().isJsonObject()) {
                        JsonObject compObj = entry.getValue().getAsJsonObject();
                       if (compObj.has("==")&&!actualVal.equalsIgnoreCase(compObj.get("==").getAsString()))return false;
                       if (compObj.has("!=")&&actualVal.equalsIgnoreCase(compObj.get("!=").getAsString())) return false;
                    } else {
                        String expectedVal = entry.getValue().getAsString();
                        if (!actualVal.equalsIgnoreCase(expectedVal)) {
                            return false;
                        }
                    }
                }
            }
        }

        JsonObject nestedIf = null;
        if (ifObj.has("If") && ifObj.get("If").isJsonObject()) nestedIf = ifObj.getAsJsonObject("If");

        if (nestedIf != null) if (!checkNestedCondition(nestedIf, level, pos, entity)) return false;

        return true;
    }

    public static boolean checkProjectileHitCondition(
        JsonObject condition,
        ServerLevel level,
        BlockPos pos,
        Entity entity
    ) {
        if (condition == null) return true;

        String who = condition.has("who") ? condition.get("who").getAsString() : "any";
        boolean entityHit = entity != null;
        if (!who.equalsIgnoreCase("any")
            && !who.equalsIgnoreCase("entity") && !who.equalsIgnoreCase("block")) {
            throw new IllegalArgumentException("Projectile hit 'who' must be any, block, or entity: " + who);
        }
        if (who.equalsIgnoreCase("entity") && !entityHit) return false;
        if (who.equalsIgnoreCase("block") && entityHit) return false;

        BlockState blockState = entityHit || pos == null ? null : level.getBlockState(pos);
        String entityId = entityHit ? EntityType.getKey(entity.getType()).toString() : null;
        String blockId = blockState == null ? null : BuiltInRegistries.BLOCK.getKey(blockState.getBlock()).toString();

        JsonElement anySelector = condition.get("any");
        if (anySelector != null && !isWasHitMarker(anySelector)
            && !matchesSelector(anySelector, entityId, blockId)) {
            return false;
        }

        JsonElement entitySelector = condition.get("entity");
        JsonElement blockSelector = condition.get("block");
        if (who.equalsIgnoreCase("entity")) {
            if (entitySelector != null && !matchesSelector(entitySelector, entityId, null)) {
                return false;
            }
        } else if (who.equalsIgnoreCase("block")) {
            if (blockSelector != null && !matchesSelector(blockSelector, null, blockId)) {
                return false;
            }
        } else if (entitySelector != null || blockSelector != null) {
            boolean entityMatches = entityHit && entitySelector != null
                && matchesSelector(entitySelector, entityId, null);
            boolean blockMatches = !entityHit && blockSelector != null
                && matchesSelector(blockSelector, null, blockId);
            if (!entityMatches && !blockMatches) return false;
        }

        return checkConditions(condition, blockState, level, pos, entity);
    }

    private static boolean isWasHitMarker(JsonElement selector) {
        return selector.isJsonObject()
            && selector.getAsJsonObject().has("==")
            && "was_hit".equalsIgnoreCase(selector.getAsJsonObject().get("==").getAsString());
    }

    private static boolean matchesSelector(
        JsonElement selector,
        String entityId,
        String blockId
    ) {
        if (selector.isJsonArray()) {
            for (JsonElement element : selector.getAsJsonArray()) {
                if (matchesSelector(element, entityId, blockId)) return true;
            }
            return false;
        }

        if (selector.isJsonObject()) {
            JsonObject comparison = selector.getAsJsonObject();
            if (comparison.has("==")
                && !matchesSelector(comparison.get("=="), entityId, blockId)) {
                return false;
            }
            return !comparison.has("!=")
                || !matchesSelector(comparison.get("!="), entityId, blockId);
        }

        if (!selector.isJsonPrimitive()) return false;
        String expected = selector.getAsString();
        if ("any".equalsIgnoreCase(expected)) return true;
        return matchesId(expected, entityId) || matchesId(expected, blockId);
    }

    private static boolean matchesId(String expected, String actualId) {
        return actualId != null && matchesResourceId(expected, actualId);
    }

    private static boolean matchesResourceId(String expected, String actualId) {
        String normalized = expected.contains(":") ? expected : "minecraft:" + expected;
        return actualId.equalsIgnoreCase(normalized);
    }

    private static boolean matchesResourceSelector(JsonElement selector, String actualId) {
        if (selector.isJsonArray()) {
            for (JsonElement element : selector.getAsJsonArray()) {
                if (matchesResourceSelector(element, actualId)) return true;
            }
            return false;
        }
        if (selector.isJsonObject()) {
            JsonObject comparison = selector.getAsJsonObject();
            if (comparison.has("==") && !matchesResourceSelector(comparison.get("=="), actualId)) return false;
            return !comparison.has("!=") || !matchesResourceSelector(comparison.get("!="), actualId);
        }
        return selector.isJsonPrimitive() && matchesResourceId(selector.getAsString(), actualId);
    }

    private static long parseEveryDays(JsonElement every, JsonObject ifObj) {
        String signature = ifObj.toString();
        if (!every.isJsonArray()) {
            logInvalidTimeCycle(signature, ifObj);
            return -1;
        }

        JsonArray values = every.getAsJsonArray();
        if (values.size() != 2 || !values.get(0).isJsonPrimitive() || !values.get(1).isJsonPrimitive()) {
            logInvalidTimeCycle(signature, ifObj);
            return -1;
        }

        try {
            long days = Long.parseLong(values.get(0).getAsString());
            String unit = values.get(1).getAsString();
            if (days <= 0 || !("day".equalsIgnoreCase(unit) || "days".equalsIgnoreCase(unit))) {
                logInvalidTimeCycle(signature, ifObj);
                return -1;
            }
            return days;
        } catch (NumberFormatException exception) {
            logInvalidTimeCycle(signature, ifObj);
            return -1;
        }
    }

    private static void logInvalidTimeCycle(String signature, JsonObject ifObj) {
        if (invalidTimeCyclesLogged.add(signature)) {
            LOGGER.warn("Ignoring invalid timeCycles.every in global script: {}", ifObj);
        }
    }

    private static String getTimeCycleVariableKey(CustomDefinitions.CustomScriptDefinition script,
                                                                                                     JsonObject ifObj) {
        String identity = script.id() == null || script.id().isBlank()
            ? ifObj + "|" + script.thenActions()
            : script.id();
        String stableId = UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
        return "global_time_cycle_" + stableId + "_last_day";
    }

    public static void executeActions(JsonElement thenElement, ServerLevel level, BlockPos pos) {
        executeActions(thenElement, level, pos, null, false);
    }

    public static void executeActions(JsonElement thenElement,ServerLevel level,BlockPos pos,Entity entity){
        executeActions(thenElement, level, pos, entity, false);
    }

    public static void executeActions(JsonElement thenElement,ServerLevel level,BlockPos pos,Entity entity, boolean isCustomScript){
        if (thenElement == null) return;

        if (thenElement.isJsonArray()) {
            JsonArray array = thenElement.getAsJsonArray();
            for (JsonElement elem : array) {
                if (elem.isJsonObject()) executSingleAction(elem.getAsJsonObject(), level, pos, entity, isCustomScript);
            }
        } else if (thenElement.isJsonObject()) {
            executSingleAction(thenElement.getAsJsonObject(), level, pos, entity, isCustomScript);
        }
    }

    private static void executSingleAction(JsonObject thenObj,ServerLevel level,BlockPos pos,Entity entity, boolean isCustomScript){
        JsonObject ifPart = null;
        if (thenObj.has("If") && thenObj.get("If").isJsonObject()) ifPart = thenObj.getAsJsonObject("If");

        if (ifPart != null && thenObj.has("Then")) {
            if (checkNestedCondition(ifPart, level, pos, entity)) {
                executeActions(thenObj.get("Then"), level, pos, entity, isCustomScript);
            }
            return;
        }

        if (thenObj.has("case") && thenObj.get("case").isJsonArray()) {
            JsonArray caseArray = thenObj.getAsJsonArray("case");
            for (JsonElement elem : caseArray) {
                if (!elem.isJsonObject()) continue;
                JsonObject caseItem = elem.getAsJsonObject();

                JsonObject caseIf = null;
                if (caseItem.has("If") && caseItem.get("If").isJsonObject()) caseIf = caseItem.getAsJsonObject("If");

                if (caseIf != null && caseItem.has("Then")) {
                    if (checkNestedCondition(caseIf, level, pos, entity)) {
                        executeActions(caseItem.get("Then"), level, pos, entity, isCustomScript);
                        break;
                    }
                }
            }
        }

        // Custom script restrictions — block dangerous actions
        if (isCustomScript) {
            if (thenObj.has("command")) {
                LOGGER.warn("RadLink: Custom scripts cannot execute commands");
                return;
            }
        }

        if (thenObj.has("add") && thenObj.get("add").isJsonObject()) {
            JsonObject addObj = thenObj.getAsJsonObject("add");
            Map<String, Object> vars = Radlink.loadWorldVariables();

            boolean changed = false;
            for (Map.Entry<String, JsonElement> entry : addObj.entrySet()) {
                String varName = resolveVarName(entry.getKey(), level, pos, entity);
                double amount = parseValueOrVar(entry.getValue(), level, pos, entity);

                double currentValue = parseDouble(vars.getOrDefault(varName, 0.0));
                double newValue = currentValue + amount;

                if (newValue <= 0) {
                    vars.remove(varName);
                } else {
                    vars.put(varName, newValue);
                }

                changed = true;
            }
            if (changed) {
                Radlink.saveWorldVariables(vars);
            }
        }

        if (thenObj.has("sound") && thenObj.get("sound").isJsonObject()) {
            JsonObject soundObj = thenObj.getAsJsonObject("sound");
            String soundId = soundObj.get("id").getAsString();
            float volume = soundObj.has("volume") ? soundObj.get("volume").getAsFloat() : 1.0f;
            float pitch = soundObj.has("pitch") ? soundObj.get("pitch").getAsFloat() : 1.0f;

            ResourceLocation soundLoc = ResourceLocation.tryParse(soundId);
            SoundEvent soundEvent = soundLoc != null ? ForgeRegistries.SOUND_EVENTS.getValue(soundLoc) : null;

            if (soundEvent != null && level != null) {
                if (entity != null) {
                    level.playSound(null,entity.getX(),entity.getY(),entity.getZ(),
                                                                           soundEvent,SoundSource.PLAYERS,volume,pitch);
                } else if (pos != null) {
                    level.playSound(null, pos, soundEvent, SoundSource.BLOCKS, volume, pitch);
                }
            }
        }

        if (thenObj.has("set") && thenObj.get("set").isJsonArray()) {
            for (JsonElement setElement : thenObj.getAsJsonArray("set")) {
                if (setElement.isJsonObject()) {
                    executeSetBlockAction(setElement.getAsJsonObject(), level, pos, entity);
                }
            }
        }

        if (thenObj.has("set") && thenObj.get("set").isJsonObject()) {
            JsonObject setObj = thenObj.getAsJsonObject("set");
            Map<String, Object> vars = Radlink.loadWorldVariables();
            for (Map.Entry<String, JsonElement> entry : setObj.entrySet()) {
                String varName = resolveVarName(entry.getKey(), level, pos, entity);
                double value = parseValueOrVar(entry.getValue(), level, pos, entity);
                vars.put(varName, value);
            }
            if (!setObj.entrySet().isEmpty()) {
                Radlink.saveWorldVariables(vars);
            }
        }

        if (thenObj.has("run")) executeActions(thenObj.get("run"), level, pos, entity, isCustomScript);

        if (thenObj.has("command")) {
            String commandText = thenObj.get("command").getAsString();

            if (entity != null) {
                commandText = commandText.replace("${player}", entity.getName().getString())
                    .replace("$player", entity.getName().getString());
            }

            commandText = formatTextWithVariables(commandText, level, pos, entity);

            if (level != null) {
                CommandSourceStack source = level.getServer().createCommandSourceStack()
                    .withPermission(4)
                    .withSuppressedOutput();

                if (entity != null) {
                    source = source.withEntity(entity).withPosition(entity.position());
                } else if (pos != null) {
                    source = source.withPosition(Vec3.atCenterOf(pos));
                }

                level.getServer().getCommands().performPrefixedCommand(source, commandText);
            }
        }

        if (thenObj.has("damage") && entity != null) {
            entity.hurt(level.damageSources().magic(), thenObj.get("damage").getAsFloat());
        }

        if (thenObj.has("tp")) {
            JsonElement tpElem = thenObj.get("tp");

            if (tpElem.isJsonArray()) {
                JsonArray tpArray = tpElem.getAsJsonArray();
                for (JsonElement itemElem : tpArray) {
                    if (itemElem.isJsonObject()) {
                        executeTeleportAction(itemElem.getAsJsonObject(), level, pos, entity);
                    }
                }
            } else if (tpElem.isJsonObject()) {
                executeTeleportAction(tpElem.getAsJsonObject(), level, pos, entity);
            }
        }


        if (thenObj.has("say")) {
            JsonElement sayElement = thenObj.get("say");
            JsonElement textElement = null;
            if (sayElement.isJsonObject()) {
                JsonObject sayObj = sayElement.getAsJsonObject();
                if (sayObj.has("text")) textElement = sayObj.get("text");
            } else if (sayElement.isJsonPrimitive() && sayElement.getAsJsonPrimitive().isString()
                || sayElement.isJsonArray()) {
                textElement = sayElement;
            }

            if (textElement != null) {
                String formattedText = TextJoiner.join(textElement,
                    part -> formatTextWithVariables(part, level, pos, entity));
                for (ServerPlayer player : level.players()) {
                    player.sendSystemMessage(Component.literal(formattedText));
                }
            }
        }

        if (thenObj.has("explosion")) {
            JsonObject expObj = thenObj.getAsJsonObject("explosion");
            float radius = expObj.has("radius") ? expObj.get("radius").getAsFloat() : 3.0f;
            boolean causeFire = expObj.has("fire") && expObj.get("fire").getAsBoolean();

            BlockPos targetPos = (entity != null) ? entity.blockPosition() : pos;
            if (targetPos != null && level != null) {
                level.explode(
                    null,
                    targetPos.getX() + 0.5,
                    targetPos.getY() + 0.5,
                    targetPos.getZ() + 0.5,
                    radius,
                    causeFire,
                    Level.ExplosionInteraction.BLOCK
                );
            }
        }

        if (thenObj.has("summon") && entity instanceof LivingEntity livingEntity) {
            JsonObject summonObj = thenObj.getAsJsonObject("summon");
            String entityTypeId = summonObj.has("type") ? summonObj.get("type").getAsString():
                                                            (summonObj.has("id")?summonObj.get("id").getAsString():"");

            var entityType = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation(entityTypeId));
            if (entityType != null && livingEntity.level() instanceof ServerLevel serverLevel) {
                int count = summonObj.has("count") ? summonObj.get("count").getAsInt() : 1;

                String pathString = null;
                if (summonObj.has("path") && summonObj.get("path").isJsonPrimitive()) {
                    pathString = summonObj.get("path").getAsString();
                }
                float speed = 0.25F;
                if (summonObj.has("speed") && summonObj.get("speed").isJsonPrimitive()) {
                    speed = summonObj.get("speed").getAsFloat();
                }
                PathMoveQueue.AfterPath afterPath = PathMoveQueue.AfterPath.STOP;
                if (summonObj.has("after_path") && summonObj.get("after_path").isJsonPrimitive()) {
                    String afterPathStr = summonObj.get("after_path").getAsString().toLowerCase();
                    if ("wander".equals(afterPathStr)) {
                        afterPath = PathMoveQueue.AfterPath.WANDER;
                    } else if ("loop".equals(afterPathStr)) {
                        afterPath = PathMoveQueue.AfterPath.LOOP;
                    }
                }

                for (int i = 0; i < count; i++) {
                    Entity spawned = entityType.create(serverLevel);
                    if (spawned != null) {
                        spawned.moveTo(livingEntity.getX(), livingEntity.getY(), livingEntity.getZ(),
                                                    livingEntity.getYRot(),livingEntity.getXRot());
                        serverLevel.addFreshEntity(spawned);

                        if (pathString != null && !pathString.isEmpty()) {
                            List<Vec3> path = parsePathToPositions(spawned, pathString);
                            if (!path.isEmpty()) {
                                PathMoveQueue.add(spawned, path, speed, afterPath);
                            }
                        }
                    }
                }
            }
        }

        if (thenObj.has("effect") && entity instanceof LivingEntity livingEntity) {
            JsonObject eff = thenObj.getAsJsonObject("effect");
            String effectId = eff.has("type") ? eff.get("type").getAsString() :
                                                                    (eff.has("id") ? eff.get("id").getAsString() : "");
            var effect = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(effectId));

            if (effect != null) {
                int dur = eff.has("duration") ? eff.get("duration").getAsInt() : 200;
                int amp = eff.has("amplifier") ? eff.get("amplifier").getAsInt() : 0;
                livingEntity.addEffect(new MobEffectInstance(effect, dur, amp));
            }
        }

        if (thenObj.has("particle") && thenObj.get("particle").isJsonObject()) {
            JsonObject particleObj = thenObj.getAsJsonObject("particle");
            String typeStr = particleObj.has("type") ? particleObj.get("type").getAsString() : "minecraft:smoke";
            int count = particleObj.has("count") ? particleObj.get("count").getAsInt() : 1;
            double speed = particleObj.has("speed") ? particleObj.get("speed").getAsDouble() : 0.1;

            double offX=particleObj.has("offset_x")?particleObj.get("offset_x").getAsDouble():
                                                        (particleObj.has("x")?particleObj.get("x").getAsDouble():0.5);
            double offY=particleObj.has("offset_y")?particleObj.get("offset_y").getAsDouble():
                                                        (particleObj.has("y")?particleObj.get("y").getAsDouble():1.0);
            double offZ=particleObj.has("offset_z")?particleObj.get("offset_z").getAsDouble():
                                                        (particleObj.has("z")?particleObj.get("z").getAsDouble():0.5);

            double defaultSpread = particleObj.has("spread") ? particleObj.get("spread").getAsDouble() : 0.1;
            double deltaX = particleObj.has("delta_x") ? particleObj.get("delta_x").getAsDouble() : defaultSpread;
            double deltaY = particleObj.has("delta_y") ? particleObj.get("delta_y").getAsDouble() : defaultSpread;
            double deltaZ = particleObj.has("delta_z") ? particleObj.get("delta_z").getAsDouble() : defaultSpread;

            ResourceLocation loc = ResourceLocation.tryParse(typeStr);
            if (loc != null) {
                ParticleType<?> particleType = BuiltInRegistries.PARTICLE_TYPE.get(loc);
                if (particleType instanceof ParticleOptions options && pos != null) {
                    level.sendParticles(
                        options,
                        pos.getX() + offX,
                        pos.getY() + offY,
                        pos.getZ() + offZ,
                        count,
                        deltaX, deltaY, deltaZ,
                        speed
                    );
                }
            }
        }

        if (thenObj.has("message")) {
            String rawText = thenObj.get("message").getAsString();
            String formattedText = formatTextWithVariables(rawText, level, pos, entity);
            for (ServerPlayer player : level.players()) player.sendSystemMessage(Component.literal(formattedText));
        }

        if (thenObj.has("grant_privilege") && thenObj.get("grant_privilege").isJsonObject()) {
            JsonObject privObj = thenObj.getAsJsonObject("grant_privilege");
            String privilege = privObj.has("privilege") ? privObj.get("privilege").getAsString() : "";
            String target = privObj.has("target") ? privObj.get("target").getAsString() : "";

            if (!privilege.isEmpty() && !target.isEmpty()) {
                ServerPlayer targetPlayer = findPlayer(level, target);
                if (targetPlayer != null) {
                    PlayerPrivilegeHandler.grantPrivilege(targetPlayer.getUUID(), privilege);
                    for (ServerPlayer p : level.players()) {
                        p.sendSystemMessage(Component.literal(
                            "[RadLink] Игроку " + targetPlayer.getName().getString()+" выдана привилегия: "+privilege));
                    }
                }
            }
        }

        if (thenObj.has("revoke_privilege") && thenObj.get("revoke_privilege").isJsonObject()) {
            JsonObject privObj = thenObj.getAsJsonObject("revoke_privilege");
            String privilege = privObj.has("privilege") ? privObj.get("privilege").getAsString() : "";
            String target = privObj.has("target") ? privObj.get("target").getAsString() : "";

            if (!privilege.isEmpty() && !target.isEmpty()) {
                ServerPlayer targetPlayer = findPlayer(level, target);
                if (targetPlayer != null) {
                    PlayerPrivilegeHandler.revokePrivilege(targetPlayer.getUUID(), privilege);
                    for (ServerPlayer p : level.players()) {
                        p.sendSystemMessage(Component.literal(
                            "[RadLink] У игрока "+targetPlayer.getName().getString()+" снята привилегия: " +privilege));
                    }
                }
            }
        }

    }

    private static void executeTeleportAction(JsonObject tpObj,ServerLevel level,
                                                                            BlockPos basePos,Entity entity) {
        if (entity == null || level == null) return;

        ServerLevel entityLevel = entity.level() instanceof ServerLevel serverLevel ? serverLevel : level;
        final double backX = entity.getX();
        final double backY = entity.getY();
        final double backZ = entity.getZ();
        final float backYaw = entity.getYRot();
        final float backPitch = entity.getXRot();
        final ResourceKey<Level> backDimension = entityLevel.dimension();
        final java.util.UUID entityUUID = entity.getUUID();
        double tpX = backX;
        double tpY = backY;
        double tpZ = backZ;
        ServerLevel targetLevel = entityLevel;

        if (tpObj.has("dimension")) {
            JsonElement dimensionElement = tpObj.get("dimension");
            if (!dimensionElement.isJsonPrimitive() || !dimensionElement.getAsJsonPrimitive().isString()) return;

            ResourceKey<Level> targetDimension = resolveDimensionKey(dimensionElement.getAsString());
            if (targetDimension == null) return;

            targetLevel = entityLevel.getServer().getLevel(targetDimension);
            if (targetLevel == null) return;
        }

        String modeType = "teleport";
        int returnDelayTicks = 0;

        if (tpObj.has("mode") && tpObj.get("mode").isJsonArray()) {
            for (JsonElement mElem : tpObj.getAsJsonArray("mode")) {
                if (!mElem.isJsonObject()) continue;
                JsonObject mObj = mElem.getAsJsonObject();

                if (mObj.has("mode_type")) modeType = mObj.get("mode_type").getAsString();
                if (mObj.has("coordinates") && mObj.get("coordinates").isJsonArray()) {
                    JsonArray coordsArr = mObj.getAsJsonArray("coordinates");
                    if (coordsArr.size() >= 3) {
                        tpX = parseStructuredCoordinate(coordsArr.get(0), backX);
                        tpY = parseStructuredCoordinate(coordsArr.get(1), backY);
                        tpZ = parseStructuredCoordinate(coordsArr.get(2), backZ);
                    }
                }
                if (mObj.has("return_delay_ticks")) returnDelayTicks = mObj.get("return_delay_ticks").getAsInt();
            }
        }

        boolean shouldReturn = false;

        if ("revive_teleport".equalsIgnoreCase(modeType)) {
            if (entity instanceof ServerPlayer player) {
                if (player.isSpectator()) player.setGameMode(GameType.SURVIVAL);
                player.setHealth(player.getMaxHealth());
            } else if (entity instanceof LivingEntity living) {
                living.deathTime = 0;
                living.setHealth(living.getMaxHealth());
            } else if (entity instanceof ItemEntity item) item.setPickUpDelay(0);
            entity.clearFire();

            if (returnDelayTicks > 0) shouldReturn = true;
        }

        if (shouldReturn) WorldTickHandler.scheduleReturn(entityUUID,backDimension,
                                                                  backX,backY,backZ,backYaw,backPitch,returnDelayTicks);

       if (entity instanceof ServerPlayer player) {
           player.teleportTo(targetLevel,tpX,tpY,tpZ,entity.getYRot(),entity.getXRot());
       } else {
           Entity teleportedEntity = entity;
           if (entity.level() != targetLevel) teleportedEntity = entity.changeDimension(targetLevel);
           if (teleportedEntity != null) teleportedEntity.teleportTo(tpX, tpY, tpZ);
       }
    }

    private static ResourceKey<Level> resolveDimensionKey(String dimension) {
        String normalized = dimension.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "overworld" -> Level.OVERWORLD;
            case "nether" -> Level.NETHER;
            case "end" -> Level.END;
            default -> {
                ResourceLocation location = ResourceLocation.tryParse(normalized);
                yield location == null ? null : ResourceKey.create(Registries.DIMENSION, location);
            }
        };
    }

    private static double parseStructuredCoordinate(JsonElement elem, double currentVal) {
        if (elem.isJsonObject()) {
            JsonObject obj = elem.getAsJsonObject();
            if (obj.has("~")) {
                try {
                    return currentVal + obj.get("~").getAsDouble();
                } catch (Exception e) {
                    return currentVal;
                }
            }
        }
        if (elem.isJsonPrimitive() && elem.getAsJsonPrimitive().isNumber()) return Math.floor(elem.getAsDouble()) + 0.5;
        try {
            return Math.floor(Double.parseDouble(elem.getAsString())) + 0.5;
        } catch (NumberFormatException e) {
            return currentVal;
        }
    }

    private static void executeSetBlockAction(JsonObject setObj,ServerLevel level,
                                                                            BlockPos basePos,Entity entity) {
        String modeType = "set_block";
        BlockPos originPos = (entity != null) ? entity.blockPosition() : basePos;
        BlockPos pos1 = originPos;
        BlockPos pos2 = originPos;

        if (setObj.has("mode") && setObj.get("mode").isJsonArray()) {
            for (JsonElement mElem : setObj.getAsJsonArray("mode")) {
                if (!mElem.isJsonObject()) continue;
                JsonObject mObj = mElem.getAsJsonObject();

                if (mObj.has("mode_type")) modeType = mObj.get("mode_type").getAsString();
                if (mObj.has("coordinates_1") && mObj.get("coordinates_1").isJsonArray()) {
                    pos1 = parseCustomCoords(mObj.getAsJsonArray("coordinates_1"), originPos);
                    pos2 = pos1;
                }
                if (mObj.has("coordinates_2") && mObj.get("coordinates_2").isJsonArray()) {
                    pos2 = parseCustomCoords(mObj.getAsJsonArray("coordinates_2"), originPos);
                }
            }
        }

        boolean checkAir = false;
        boolean isAirValue = false;
        String actionType = "replace";
        String filterBlockId = null;
        Integer harvestLevel = setObj.has("harvestLevel") ? setObj.get("harvestLevel").getAsInt() : null;
        if (harvestLevel != null && harvestLevel < 0) {
            throw new IllegalArgumentException("harvestLevel must be zero or greater.");
        }

        if (setObj.has("tests") && setObj.get("tests").isJsonArray()) {
            for (JsonElement tElem : setObj.getAsJsonArray("tests")) {
                if (!tElem.isJsonObject()) continue;
                JsonObject testObj = tElem.getAsJsonObject();

                if (testObj.has("isAir")) {
                    checkAir = true;
                    isAirValue = testObj.get("isAir").getAsBoolean();
                }
                if (testObj.has("type")) {
                    actionType = testObj.get("type").getAsString().toLowerCase();
                }
                if (testObj.has("filter")) {
                    filterBlockId = testObj.get("filter").getAsString();
                }
            }
        }

        if (setObj.has("block") && level != null) {
            String blockId = setObj.get("block").getAsString();
            ResourceLocation loc = blockId.contains(":") ? new ResourceLocation(blockId) :
                                                                             new ResourceLocation("minecraft", blockId);
            Block newBlock = BuiltInRegistries.BLOCK.get(loc);

            if (newBlock != null) {
                int minX = Math.min(pos1.getX(), pos2.getX());
                int maxX = Math.max(pos1.getX(), pos2.getX());
                int minY = Math.min(pos1.getY(), pos2.getY());
                int maxY = Math.max(pos1.getY(), pos2.getY());
                int minZ = Math.min(pos1.getZ(), pos2.getZ());
                int maxZ = Math.max(pos1.getZ(), pos2.getZ());

                for (int x = minX; x <= maxX; x++) {
                    for (int y = minY; y <= maxY; y++) {
                        for (int z = minZ; z <= maxZ; z++) {
                            BlockPos currentPos = new BlockPos(x, y, z);
                            BlockState currentState = level.getBlockState(currentPos);

                            if (checkAir && level.isEmptyBlock(currentPos) != isAirValue) continue;

                            if (filterBlockId != null && !filterBlockId.isEmpty()
                                && !"no".equalsIgnoreCase(filterBlockId)
                                && !"none".equalsIgnoreCase(filterBlockId)
                                && !"any".equalsIgnoreCase(filterBlockId)) {
                                ResourceLocation currentLoc = BuiltInRegistries.BLOCK.getKey(currentState.getBlock());
                                String currentFull = currentLoc.toString();

                                if (!matchesResourceId(filterBlockId, currentFull)) continue;
                            }

                            if ("destroy".equals(actionType)) {
                                if (harvestLevel != null && currentState.getDestroySpeed(level, currentPos) < 0.0F) {
                                    continue;
                                }
                                if (harvestLevel == null) {
                                    level.destroyBlock(currentPos, true);
                                } else {
                                    ItemStack tool = new ItemStack(switch (Math.min(harvestLevel, 4)) {
                                        case 0 -> Items.WOODEN_PICKAXE;
                                        case 1 -> Items.STONE_PICKAXE;
                                        case 2 -> Items.IRON_PICKAXE;
                                        case 3 -> Items.DIAMOND_PICKAXE;
                                        default -> Items.NETHERITE_PICKAXE;
                                    });
                                    if (currentState.requiresCorrectToolForDrops()
                                        && !tool.isCorrectToolForDrops(currentState)) {
                                        continue;
                                    }
                                    BlockEntity blockEntity = level.getBlockEntity(currentPos);
                                    Block.dropResources(currentState, level, currentPos, blockEntity, entity, tool);
                                    level.setBlock(currentPos, Blocks.AIR.defaultBlockState(), 3);
                                }
                            } else if ("keep".equals(actionType)) {
                                if (!level.isEmptyBlock(currentPos)) continue;
                            }

                            level.setBlock(currentPos, newBlock.defaultBlockState(), 3);
                        }
                    }
                }
            }
        }
    }

    private static BlockPos parseCustomCoords(JsonArray coordsArray, BlockPos origin) {
        if (coordsArray == null || coordsArray.size() < 3 || origin == null) return origin;

        int x = parseCoordElement(coordsArray.get(0), origin.getX());
        int y = parseCoordElement(coordsArray.get(1), origin.getY());
        int z = parseCoordElement(coordsArray.get(2), origin.getZ());

        return new BlockPos(x, y, z);
    }

    private static int parseCoordElement(JsonElement elem, int baseVal) {
        if (elem.isJsonPrimitive()) {
            String val = elem.getAsString();
            if ("~".equals(val)) return baseVal;
            if (val.startsWith("~")) {
                try {
                    return baseVal + Integer.parseInt(val.substring(1));
                } catch (NumberFormatException e) {
                    return baseVal;
                }
            }
            try {
                return Integer.parseInt(val);
            } catch (NumberFormatException e) {
                return baseVal;
            }
        } else if (elem.isJsonObject()) {
            JsonObject obj = elem.getAsJsonObject();
            if (obj.has("~")) {
                try {
                    return baseVal + Integer.parseInt(obj.get("~").getAsString());
                } catch (NumberFormatException e) {
                    return baseVal;
                }
            }
        }
        return baseVal;
    }

    public static boolean isNewDay(ServerLevel level) {
        if (level == null) return false;

        long currentTick = level.getGameTime();
        if (currentTick == lastProcessedTick) return isNewDayThisTick;

        lastProcessedTick = currentTick;
        long currentDay = level.getDayTime() / 24000L;

        Map<String, Object> vars = Radlink.loadWorldVariables();
        long lastDay = parseLong(vars.get("global_last_day"), -1L);

        if (lastDay == -1L) {
            vars.put("global_last_day", (double) currentDay);
            Radlink.saveWorldVariables(vars);
            isNewDayThisTick = false;
            return false;
        }

        if (currentDay > lastDay) {
            vars.put("global_last_day", (double) currentDay);
            Radlink.saveWorldVariables(vars);
            isNewDayThisTick = true;
            return true;
        }

        isNewDayThisTick = false;
        return false;
    }

    private static long parseLong(Object obj, long defaultValue) {
        if (obj instanceof Number num) return num.longValue();
        if (obj != null) {
            try {
                return Long.parseLong(obj.toString().split("\\.")[0]);
            } catch (Exception ignored) {}
        }
        return defaultValue;
    }

    public static boolean checkNestedCondition(JsonObject varCheck,ServerLevel level,
                                                                                 BlockPos pos,Entity entity) {
        if (varCheck.has("was_hit")) {
            JsonElement hitCondition = varCheck.get("was_hit");
            if (!hitCondition.isJsonObject()
                || !checkProjectileHitCondition(hitCondition.getAsJsonObject(), level, pos, entity)) {
                return false;
            }
        }

        if (varCheck.has("timeCycles") && varCheck.get("timeCycles").isJsonObject()) {
            JsonObject tc = varCheck.getAsJsonObject("timeCycles");
            if (tc.has("now") && "isNewDay".equalsIgnoreCase(tc.get("now").getAsString())) {
                if (!isNewDay(level)) {
                    return false;
                }
            }
        }

        boolean hasProjectileHitCondition = varCheck.has("was_hit");
        if (!hasProjectileHitCondition && varCheck.has("entity")) {
            JsonElement entElem = varCheck.get("entity");
            String actualEntityFull = (entity != null) ? EntityType.getKey(entity.getType()).toString() : "";

            if (entElem.isJsonObject()) {
                JsonObject entObj = entElem.getAsJsonObject();
                if (entObj.has("==")) {
                    if (!matchesResourceSelector(entObj.get("=="), actualEntityFull)) {
                        return false;
                    }
                }
                if (entObj.has("!=")) {
                    if (matchesResourceSelector(entObj.get("!="), actualEntityFull)) {
                        return false;
                    }
                }
            }
        }

        if (!hasProjectileHitCondition && varCheck.has("block")) {
            JsonElement blockElem = varCheck.get("block");

            if (blockElem.isJsonObject()) {
                JsonObject blockCheck = blockElem.getAsJsonObject();
                BlockPos targetPos = (entity != null) ? entity.blockPosition() : pos;

                if (blockCheck.has("coordinates_1") && blockCheck.get("coordinates_1").isJsonArray()) {
                    targetPos = parseCustomCoords(blockCheck.getAsJsonArray("coordinates_1"), targetPos);
                }

                if (targetPos != null && level != null) {
                    JsonElement expected = blockCheck.has("this") ? blockCheck.get("this") : blockCheck.get("==");

                    if (expected != null) {
                        boolean isLightning = (entity != null && "lightning_bolt"
                                                      .equalsIgnoreCase(EntityType.getKey(entity.getType()).getPath()));

                        BlockState state = level.getBlockState(targetPos);
                        ResourceLocation loc = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                        boolean matches = matchesResourceSelector(expected, loc.toString());

                        if (!matches && isLightning) {
                            BlockState stateBelow = level.getBlockState(targetPos.below());
                            ResourceLocation locBelow = BuiltInRegistries.BLOCK.getKey(stateBelow.getBlock());
                            matches = matchesResourceSelector(expected, locBelow.toString());

                            if (!matches) {
                                BlockState stateAbove = level.getBlockState(targetPos.above());
                                ResourceLocation locAbove = BuiltInRegistries.BLOCK.getKey(stateAbove.getBlock());
                                matches = matchesResourceSelector(expected, locAbove.toString());
                            }
                        }

                        if (!matches) {
                            return false;
                        }
                    }
                }
            } else if (blockElem.isJsonPrimitive()) {
                String varName = cleanVarName(resolveVarName(blockElem.getAsString(), level, pos, entity));
                Map<String, Object> vars = Radlink.loadWorldVariables();
                double currentValue = parseDouble(vars.getOrDefault(varName, 0.0));

                if (!evalComparison(currentValue, varCheck, level, pos, entity)) {
                    return false;
                }
            }
        }

        if (varCheck.has("calc") && varCheck.get("calc").isJsonObject()) {
            JsonObject calcObj = varCheck.getAsJsonObject("calc");
            if (calcObj.has("expression")) {
                double calcValue = parseValueOrVar(calcObj.get("expression"), level, pos, entity);
                if (!evalComparison(calcValue, calcObj, level, pos, entity)) {
                    return false;
                }
            }
        }

        if (varCheck.has("query")) {
            JsonElement queryElem = varCheck.get("query");
            if (queryElem.isJsonObject()) {
                JsonObject queryObj = queryElem.getAsJsonObject();
                for (Map.Entry<String, JsonElement> entry : queryObj.entrySet()) {
                    String varName = cleanVarName(resolveVarName(entry.getKey(), level, pos, entity));
                    Map<String, Object> vars = Radlink.loadWorldVariables();
                    double currentValue = parseDouble(vars.getOrDefault(varName, 0.0));

                    if (!evalComparison(currentValue, entry.getValue(), level, pos, entity)) {
                        return false;
                    }
                }
            } else if (queryElem.isJsonArray()) {
                if (!evalArrayQuery(queryElem.getAsJsonArray(), level, pos, entity)) {
                    return false;
                }
            }
        }

        for (Map.Entry<String, JsonElement> entry : varCheck.entrySet()) {
            String key = entry.getKey();
            if (key.equalsIgnoreCase("entity") || key.equalsIgnoreCase("timeCycles") || key.equalsIgnoreCase("query") ||
                key.equalsIgnoreCase("block") || key.equalsIgnoreCase("was_hit") || key.equalsIgnoreCase("who") ||
                key.equalsIgnoreCase("any") || key.equalsIgnoreCase("var")
                || key.equals(">") || key.equals(">=") || key.equals("<") || key.equals("<=")
                || key.equals("==") || key.equals("!=")) continue;

            String varName = cleanVarName(resolveVarName(key, level, pos, entity));
            Map<String, Object> vars = Radlink.loadWorldVariables();
            double currentValue = parseDouble(vars.getOrDefault(varName, 0.0));

            if (!evalComparison(currentValue, entry.getValue(), level, pos, entity)) return false;
        }

        String rawVar = null;
        if (varCheck.has("var")) rawVar = varCheck.get("var").getAsString();

        if (rawVar != null) {
            String varName = cleanVarName(resolveVarName(rawVar, level, pos, entity));
            Map<String, Object> vars = Radlink.loadWorldVariables();
            double currentValue = parseDouble(vars.getOrDefault(varName, 0.0));

            if (varCheck.has(">") &&currentValue <= parseValueOrVar(varCheck.get(">"), level,pos, entity)) return false;
            if (varCheck.has(">=")&&currentValue < parseValueOrVar(varCheck.get(">="), level,pos, entity)) return false;
            if (varCheck.has("<") &&currentValue >= parseValueOrVar(varCheck.get("<"), level,pos, entity)) return false;
            if (varCheck.has("<=")&&currentValue > parseValueOrVar(varCheck.get("<="), level,pos, entity)) return false;
            if (varCheck.has("==")&& !evalComparison(currentValue, varCheck.get("=="), level,pos, entity)) return false;
            if (varCheck.has("!=") && evalComparison(currentValue, varCheck.get("!="), level,pos, entity)) return false;
        }

        return true;
    }

    private static String cleanVarName(String raw) {
        if (raw == null) return "";
        return raw.replace("${", "").replace("}", "").replace("$", "").trim();
    }

    private static boolean evalArrayQuery(JsonArray array, ServerLevel level, BlockPos pos, Entity entity) {
        if (array.size() < 2) return false;

        JsonElement firstElem = array.get(0);
        double evaluatedValue = 0.0;

        if (firstElem.isJsonObject() && firstElem.getAsJsonObject().has("random")) {
            JsonElement randElem = firstElem.getAsJsonObject().get("random");
            double from = 0.0;
            double to = 1.0;
            int decimals = -1;

            if (randElem.isJsonArray()) {
                for (JsonElement item : randElem.getAsJsonArray()) {
                    if (item.isJsonObject()) {
                        JsonObject obj = item.getAsJsonObject();
                        if (obj.has("from")) from = obj.get("from").getAsDouble();
                        if (obj.has("to")) to = obj.get("to").getAsDouble();
                        if (obj.has("numbers_after_comma")) decimals = obj.get("numbers_after_comma").getAsInt();
                    }
                }
            }

            evaluatedValue = from + Math.random() * (to - from);
            if (decimals >= 0) {
                double factor = Math.pow(10, decimals);
                evaluatedValue = Math.round(evaluatedValue * factor) / factor;
            }
        } else {
            evaluatedValue = parseValueOrVar(firstElem, level, pos, entity);
        }

        JsonElement secondElem = array.get(1);
        return evalComparison(evaluatedValue, secondElem, level, pos, entity);
    }

    private static boolean evalComparison(double val,JsonElement rule,ServerLevel level,
                                                                               BlockPos pos,Entity entity) {
        if (rule.isJsonArray()) {
            double from = Double.NEGATIVE_INFINITY;
            double to = Double.POSITIVE_INFINITY;
            for (JsonElement elem : rule.getAsJsonArray()) {
                if (elem.isJsonObject()) {
                    JsonObject obj = elem.getAsJsonObject();
                    if (obj.has("from")) from = parseValueOrVar(obj.get("from"), level, pos, entity);
                    if (obj.has("to")) to = parseValueOrVar(obj.get("to"), level, pos, entity);
                }
            }
            return val >= from && val <= to;
        } else if (rule.isJsonObject()) {
            JsonObject obj = rule.getAsJsonObject();
            if (obj.has(">="))if (val < parseValueOrVar(obj.get(">="), level, pos, entity)) return false;
            if (obj.has(">")) if (val <= parseValueOrVar(obj.get(">"), level, pos, entity)) return false;
            if (obj.has("<="))if (val > parseValueOrVar(obj.get("<="), level, pos, entity)) return false;
            if (obj.has("<")) if (val >= parseValueOrVar(obj.get("<"), level, pos, entity)) return false;
            if (obj.has("==")) {
                JsonElement eqElem = obj.get("==");
                if (eqElem.isJsonArray()) if (!evalComparison(val, eqElem, level, pos, entity)) return false;
                else if (val != parseValueOrVar(eqElem, level, pos, entity)) return false;
            }
            if (obj.has("!=")) if (val == parseValueOrVar(obj.get("!="), level, pos, entity)) return false;
            return true;
        } else return val == parseValueOrVar(rule, level, pos, entity);
    }

    public static String resolveVarName(String rawVar, Level level, BlockPos pos) {
        return resolveVarName(rawVar, level, pos, null);
    }

    public static String resolveVarName(String rawVar, Level level, BlockPos pos, Entity entity) {
        if (rawVar == null) return "";
        String varName = rawVar.replace("${", "").replace("}", "");

        if (varName.startsWith("global_")) return varName;
        if (entity != null) return varName + "_" + entity.getUUID().toString();

        if (level != null && pos != null) {
            return varName+"_"+level.dimension().location().getPath()+"_"+pos.getX()+"_"+pos.getY() + "_" + pos.getZ();
        }

        return varName;
    }

    private static double parseValueOrVar(JsonElement element,ServerLevel level,BlockPos pos,Entity entity){
        if (element == null) return 0.0;
        if (element.isJsonPrimitive()) {
            String str = element.getAsString();

            String formatted = formatTextWithVariables(str, level, pos, entity);

            try {
                return Double.parseDouble(formatted);
            } catch (Exception e) {
                try {
                    return evaluateMath(formatted);
                } catch (Exception mathEx) {
                    return 0.0;
                }
            }
        }
        return 0.0;
    }

    public static double evaluateMath(String expression) {
        return new Object() {
            int pos = -1, ch;
            void nextChar() {ch = (++pos < expression.length()) ? expression.charAt(pos) : -1;}

            boolean eat(int charToEat) {
                while (ch == ' ') nextChar();
                if (ch == charToEat) {
                    nextChar();
                    return true;
                }
                return false;
            }

            double parse() {
                nextChar();
                double x = parseExpression();
                if (pos < expression.length()) throw new RuntimeException("Неизвестный символ: " + (char) ch);
                return x;
            }

            double parseExpression() {
                double x = parseTerm();
                for (; ; ) {
                    if (eat('+')) x += parseTerm();
                    else if (eat('-')) x -= parseTerm();
                    else return x;
                }
            }

            double parseTerm() {
                double x = parseFactor();
                for (; ; ) {
                    if (eat('*')) x *= parseFactor();
                    else if (eat('/')) x /= parseFactor();
                    else if (eat('%')) x %= parseFactor();
                    else return x;
                }
            }

            double parseFactor() {
                if (eat('+')) return +parseFactor();
                if (eat('-')) return -parseFactor();

                double x;
                int startPos = this.pos;
                if (eat('(')) {
                    x = parseExpression();
                    eat(')');
                } else if ((ch >= '0' && ch <= '9') || ch == '.') {
                    while ((ch >= '0' && ch <= '9') || ch == '.') nextChar();
                    x = Double.parseDouble(expression.substring(startPos, this.pos));
                } else {throw new RuntimeException("Неверный синтаксис: " + (char) ch);}
                if (eat('^')) x = Math.pow(x, parseFactor());
                return x;
            }
        }.parse();
    }

    public static int parseTimeWithUnit(JsonElement elem) {
        if (elem == null) return 0;
        if (elem.isJsonNull()) return 0;
        if (elem.isJsonPrimitive()) {
            JsonPrimitive prim = elem.getAsJsonPrimitive();
            if (prim.isNumber()) {
                return prim.getAsInt();
            }
            String str = prim.getAsString().trim();
            if (str.isEmpty()) return 0;
            String lower = str.toLowerCase();
            double value;
            try {
                if (lower.endsWith("s") && !lower.endsWith("ms")) {
                    value = Double.parseDouble(lower.substring(0, lower.length() - 1).trim());
                    return (int) Math.round(value * 20);
                } else if (lower.endsWith("ms")) {
                    value = Double.parseDouble(lower.substring(0, lower.length() - 2).trim());
                    return (int) Math.round(value / 50.0);
                } else if (lower.endsWith("m") && !lower.endsWith("min")) {
                    value = Double.parseDouble(lower.substring(0, lower.length() - 1).trim());
                    return (int) Math.round(value * 1200);
                } else if (lower.endsWith("min")) {
                    value = Double.parseDouble(lower.substring(0, lower.length() - 3).trim());
                    return (int) Math.round(value * 1200);
                } else if (lower.endsWith("t")) {
                    value = Double.parseDouble(lower.substring(0, lower.length() - 1).trim());
                    return (int) Math.round(value);
                } else {
                    value = Double.parseDouble(str);
                    return (int) Math.round(value);
                }
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }

    private static double parseDouble(Object obj) {
        if (obj instanceof Number num) return num.doubleValue();
        if (obj != null) {
            try {return Double.parseDouble(obj.toString());
            } catch (NumberFormatException ignored) {}
        }
        return 0.0;
    }

    private static ServerPlayer findPlayer(ServerLevel level, String name) {
        if (name == null || name.isEmpty()) return null;
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.getName().getString().equalsIgnoreCase(name)
                || player.getUUID().toString().equals(name)) {
                return player;
            }
        }
        return null;
    }

    public static class PathMoveQueue {
        private static final List<PathMoveData> queue = new java.util.ArrayList<>();

        public enum AfterPath {
            STOP,
            WANDER,
            LOOP
        }

        public static class PathMoveData {
            Entity entity;
            List<Vec3> path;
            float speed;
            int currentIndex;
            boolean navigating;
            AfterPath afterPath;

            PathMoveData(Entity entity, List<Vec3> path, float speed, AfterPath afterPath) {
                this.entity = entity;
                this.path = path;
                this.speed = speed;
                this.currentIndex = 0;
                this.navigating = false;
                this.afterPath = afterPath;
            }
        }

        public static void add(Entity entity, List<Vec3> path, float speed, AfterPath afterPath) {
            queue.add(new PathMoveData(entity, path, speed, afterPath));
        }

        public static void tick() {
            for (int i = queue.size() - 1; i >= 0; i--) {
                PathMoveData data = queue.get(i);

                if (data.entity.isAlive() == false) {
                    queue.remove(i);
                    continue;
                }

                if (data.path.isEmpty()) {
                    queue.remove(i);
                    continue;
                }

                if (data.currentIndex >= data.path.size()) {
                    if (data.afterPath == AfterPath.LOOP) {
                        data.currentIndex = 0;
                        data.navigating = false;
                        if (data.entity instanceof Mob mob) {
                            PathNavigation navigation = mob.getNavigation();
                            if (navigation != null) {
                                Vec3 target = data.path.get(0);
                                navigation.moveTo(target.x(), target.y(), target.z(), data.speed);
                                data.navigating = true;
                            }
                        }
                    } else if (data.afterPath == AfterPath.WANDER) {
                        if (data.entity instanceof Mob mob) {
                            mob.setNoAi(false);
                        }
                        queue.remove(i);
                    } else {
                        if (data.entity instanceof Mob mob) {
                            mob.getNavigation().stop();
                            mob.setNoAi(true);
                        }
                        queue.remove(i);
                    }
                    continue;
                }

                if (data.entity instanceof Mob mob) {
                    PathNavigation navigation = mob.getNavigation();
                    if (navigation != null) {
                        if (navigation.isDone()) {
                            data.currentIndex++;
                            data.navigating = false;
                            if (data.currentIndex >= data.path.size()) {
                                if (data.afterPath == AfterPath.LOOP) {
                                    data.currentIndex = 0;
                                    data.navigating = false;
                                    Vec3 target = data.path.get(0);
                                    navigation.moveTo(target.x(), target.y(), target.z(), data.speed);
                                    data.navigating = true;
                                } else if (data.afterPath == AfterPath.WANDER) {
                                    mob.setNoAi(false);
                                    queue.remove(i);
                                } else {
                                    navigation.stop();
                                    mob.setNoAi(true);
                                    queue.remove(i);
                                }
                                continue;
                            }
                        }
                        if (!data.navigating) {
                            Vec3 target = data.path.get(data.currentIndex);
                            navigation.moveTo(target.x(), target.y(), target.z(), data.speed);
                            data.navigating = true;
                        }
                    }
                }
            }
        }
    }

    private static List<Vec3> parsePathToPositions(Entity entity, String pathString) {
        List<Vec3> positions = new java.util.ArrayList<>();

        if (pathString == null || pathString.isEmpty()) {
            return positions;
        }

        String cleaned = pathString.replace("\"", "").replace("'", "").replace(" ", "");

        int currentX = entity.blockPosition().getX();
        int currentY = entity.blockPosition().getY();
        int currentZ = entity.blockPosition().getZ();

        int i = 0;
        while (i < cleaned.length()) {
            int repeatCount = 1;
            int j = i;

            while (j < cleaned.length() && Character.isDigit(cleaned.charAt(j))) {
                j++;
            }

            if (j < cleaned.length() && cleaned.charAt(j) == 'x') {
                String numStr = cleaned.substring(i, j);
                try {
                    repeatCount = Integer.parseInt(numStr);
                } catch (NumberFormatException e) {
                    repeatCount = 1;
                }
                i = j + 1;
            } else {
                i = j;
            }

            if (i < cleaned.length()) {
                char c = cleaned.charAt(i);
                int stepX = 0;
                int stepY = 0;
                int stepZ = 0;

                switch (Character.toLowerCase(c)) {
                    case 'l' -> stepX = -1;
                    case 'r' -> stepX = 1;
                    case 'u' -> stepY = 1;
                    case 'd' -> stepY = -1;
                    case 'f' -> stepZ = -1;
                    case 'b' -> stepZ = 1;
                }

                if (stepX != 0 || stepY != 0 || stepZ != 0) {
                    for (int k = 0; k < repeatCount; k++) {
                        currentX += stepX;
                        currentY += stepY;
                        currentZ += stepZ;
                        positions.add(new Vec3(currentX + 0.5, currentY, currentZ + 0.5));
                    }
                    i++;
                } else {
                    i++;
                }
            }
        }

        return positions;
    }
}