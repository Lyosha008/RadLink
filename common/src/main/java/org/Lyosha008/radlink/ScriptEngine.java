package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SuppressWarnings("deprecation")
public class ScriptEngine {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final Set<String> invalidTimeCyclesLogged = new HashSet<>();
    private static final Set<String> invalidForLoopsLogged = new HashSet<>();
    private static final Set<String> invalidWhileLoopsLogged = new HashSet<>();
    private static final Set<String> invalidEntityLoopsLogged = new HashSet<>();
    private static final Set<String> invalidBlockLoopsLogged = new HashSet<>();
    private static final Set<String> invalidLoopControlsLogged = new HashSet<>();
    private static final Set<String> invalidFunctionExpansionsLogged = new HashSet<>();
    private static final ThreadLocal<ScriptLoopControl.State> activeLoopControl = new ThreadLocal<>();
    private static final int MAX_FOR_EXPANSION_ITERATIONS = 10_000;
    private static final int MAX_FOR_EXPANDED_ACTIONS = 10_000;
    private static final int MAX_ACTIVE_WHILE_LOOPS = 1_024;
    private static boolean isNewDayThisTick = false;
    private static long lastProcessedTick = -1;

    private static final Map<UUID, Long> playerDeathTracker = new HashMap<>();
    private static final long DEATH_EVENT_DEBOUNCE_TICKS = 5;

    private static final Map<String, Integer> limitedResponseCount = new HashMap<>();

    private static final Map<String, Boolean> areaStateTracker = new HashMap<>();
    private static final Map<String, String> equipStateTracker = new HashMap<>();
    private static final Map<UUID, Double> lastDamageTracker = new HashMap<>();

    private static final Map<UUID, PendingActionQueue> pendingActionQueues = new HashMap<>();
    private static final Map<String, PendingWhileLoop> pendingWhileLoops = new LinkedHashMap<>();

    private static final class PendingWhileLoop {
        final String key;
        final ScriptWhileLoop.Definition definition;
        final ServerLevel level;
        final BlockPos pos;
        final Entity entity;
        final boolean isCustomScript;
        final String triggerItemId;
        final String droppedItemId;
        final long firstRepeatTick;

        PendingWhileLoop(String key, ScriptWhileLoop.Definition definition, ServerLevel level, BlockPos pos,
                         Entity entity, boolean isCustomScript, String triggerItemId, String droppedItemId,
                         long firstRepeatTick) {
            this.key = key;
            this.definition = definition;
            this.level = level;
            this.pos = pos == null ? null : pos.immutable();
            this.entity = entity;
            this.isCustomScript = isCustomScript;
            this.triggerItemId = triggerItemId;
            this.droppedItemId = droppedItemId;
            this.firstRepeatTick = firstRepeatTick;
        }
    }

    private static final class ForExpansionState {
        int iterations;
        int actions;
        boolean hasLoop;
    }

    private record SummonDefinition(EntityType<?> entityType, CompoundTag nbt, Boolean isBaby) {
    }

    private record SummonNbt(CompoundTag tag, Boolean isBaby) {
    }

    private record BlockEnergyValues(int currentEnergy, int capacity) {
    }

    private record EnergyValues(int currentEnergy, int capacity, String type) {
    }

    private static class PendingActionQueue {
        final JsonArray actions;
        final ServerLevel level;
        final BlockPos pos;
        final Entity entity;
        final CustomDefinitions.CustomScriptDefinition script;
        final boolean isCustomScript;
        final String triggerItemId;
        final String droppedItemId;
        final ScriptLoopControl.State loopControl = new ScriptLoopControl.State();
        int currentIndex;
        ScriptWaitState waitState;
        JsonObject stopCondition;
        JsonObject continueCondition;

        PendingActionQueue(JsonArray actions, ServerLevel level, BlockPos pos, Entity entity,
                                                                      CustomDefinitions.CustomScriptDefinition script,
                                                                      boolean isCustomScript, String triggerItemId,
                                                                      String droppedItemId) {
            this.actions = actions;
            this.level = level;
            this.pos = pos;
            this.entity = entity;
            this.script = script;
            this.isCustomScript = isCustomScript;
            this.triggerItemId = triggerItemId;
            this.droppedItemId = droppedItemId;
            this.currentIndex = 0;
        }
    }

    private record WaitActionConfig(int ticks, JsonObject stopCondition, JsonObject continueCondition,
                                    boolean waitForCondition) {
    }

    public static void resetCaches() {
        invalidTimeCyclesLogged.clear();
        invalidForLoopsLogged.clear();
        invalidWhileLoopsLogged.clear();
        invalidEntityLoopsLogged.clear();
        invalidBlockLoopsLogged.clear();
        invalidLoopControlsLogged.clear();
        isNewDayThisTick = false;
        lastProcessedTick = -1;
        playerDeathTracker.clear();
        limitedResponseCount.clear();
        areaStateTracker.clear();
        equipStateTracker.clear();
        lastDamageTracker.clear();
        pendingWhileLoops.clear();
    }

    public static void processBlockEnergyChange(ServerLevel level, BlockPos pos, BlockState state, int previousEnergy,
                                                int currentEnergy, int capacity) {
        if (level == null || pos == null) return;
        processEnergyTransition(level, pos, null, null, state, previousEnergy, currentEnergy, capacity);
    }

    public static void processItemEnergyChange(ItemStack stack, int previousEnergy, int currentEnergy, int capacity) {
        if (stack == null || stack.isEmpty()) return;
        MinecraftServer server = ScriptRuntimeServices.currentServer();
        if (server == null) return;

        for (ServerLevel level : server.getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                    if (player.getInventory().getItem(slot) == stack) {
                        processEnergyTransition(level, player.blockPosition(), player, stack, null, previousEnergy,
                            currentEnergy, capacity);
                        return;
                    }
                }
            }
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof ItemEntity itemEntity && itemEntity.getItem() == stack) {
                    processEnergyTransition(level, itemEntity.blockPosition(), itemEntity, stack, null,
                        previousEnergy, currentEnergy, capacity);
                    return;
                }
            }
        }
    }

    private static void processEnergyTransition(ServerLevel level, BlockPos pos, Entity entity, ItemStack item,
                                                BlockState state, int previousEnergy, int currentEnergy,
                                                int capacity) {
        for (String trigger : EnergyTriggerTransitions.forTransition(previousEnergy, currentEnergy, capacity)) {
            processEnergyTrigger(level, pos, entity, item, state, trigger);
        }
    }

    private static void processEnergyTrigger(ServerLevel level, BlockPos pos, Entity entity, ItemStack item,
                                             BlockState state, String trigger) {
        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
        if (worldDataDir == null) return;

        String itemId = item == null ? null : BuiltInRegistries.ITEM.getKey(item.getItem()).toString();
        for (CustomDefinitions.CustomScriptDefinition script : CustomDefinitions.loadScripts(worldDataDir)) {
            if (!hasScriptTrigger(script, trigger)) continue;
            JsonObject conditions = script.ifCondition() == null ? new JsonObject() : script.ifCondition();
            if (checkConditions(conditions, state, level, pos, entity, item)) {
                tryExecuteActions(script, script.thenActions(), level, pos, entity, false, itemId, null);
            }
        }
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

        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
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
                Object val = ScriptRuntimeServices.loadWorldVariables().get(cleanName + "_" + player.getUUID());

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
                JsonPrimitive prim = superElem.getAsJsonPrimitive();
                if (prim.isBoolean() && prim.getAsBoolean()) return true;
                if (prim.isNumber()) {
                    try {
                        int level = prim.getAsInt();
                        if (level >= 1 && level <= 3) return true;
                    } catch (NumberFormatException e) {}
                }
            }
        }
        if (json.has("if") && json.get("if").isJsonObject()) {
            JsonObject ifObj = json.getAsJsonObject("if");
            if (ifObj.has("super")) {
                JsonElement superElem = ifObj.get("super");
                if (superElem.isJsonPrimitive()) {
                    JsonPrimitive prim = superElem.getAsJsonPrimitive();
                    if (prim.isBoolean() && prim.getAsBoolean()) return true;
                    if (prim.isNumber()) {
                        try {
                            int level = prim.getAsInt();
                            if (level >= 1 && level <= 3) return true;
                        } catch (NumberFormatException e) {}
                    }
                }
            }
        }
        return false;
    }

    public static String formatTextWithVariables(String text,ServerLevel level,BlockPos pos,Entity entity) {
        return formatTextWithVariables(text, level, pos, entity, null, null);
    }

    public static String formatTextWithVariables(String text, ServerLevel level, BlockPos pos, Entity entity,
                                                 String triggerItemId, String droppedItemId) {
        if (text == null || !text.contains("$")) return text;

        Pattern pattern = Pattern.compile("\\$[{\\(]([^}\\)]+)[}\\)]");
        Matcher matcher = pattern.matcher(text);

        Map<String, Object> vars = ScriptRuntimeServices.loadWorldVariables();
        StringBuilder sb = new StringBuilder();

        while (matcher.find()) {
            String rawVarName = matcher.group(1);
            String variableName = VariableKeyResolver.normalize(rawVarName);

            boolean explicitVariable = rawVarName.trim().regionMatches(true, 0, "var:", 0, "var:".length());
            String builtInValue = explicitVariable ? null : resolveTextPlaceholder(
                rawVarName, level, pos, entity, triggerItemId, droppedItemId);
            if (builtInValue != null) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(builtInValue));
                continue;
            }
            if (!explicitVariable && PlayerTextPlaceholders.isPlayerPlaceholder(rawVarName)) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group()));
                continue;
            }

            String resolvedKey = resolveStoredVarName(rawVarName, level, pos, entity, vars);

            Object val = vars.get(resolvedKey);

            if (val == null) {
                if (vars.containsKey("global_" + variableName)) {
                    val = vars.get("global_" + variableName);
                } else if (vars.containsKey(variableName)) {
                    val = vars.get(variableName);
                } else {
                    val = 0.0;
                }
            }

            matcher.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf(val)));
        }
        matcher.appendTail(sb);

        return sb.toString();
    }

    private static String resolveTextPlaceholder(String rawName, ServerLevel level, BlockPos pos, Entity entity,
                                                 String triggerItemId, String droppedItemId) {
        String itemContextValue = PlayerTextPlaceholders.resolveItemContextProperty(
            rawName.toLowerCase(Locale.ROOT), triggerItemId, droppedItemId);
        if (itemContextValue != null) return itemContextValue;

        PlayerTextPlaceholders.Selector selector = PlayerTextPlaceholders.parseSelector(rawName);
        if (selector != null) {
            return PlayerTextPlaceholders.resolve(selector, findOnlinePlayer(level, selector.playerName()));
        }

        String key = rawName.toLowerCase(Locale.ROOT);
        String entityValue = PlayerTextPlaceholders.resolveProperty(entity, key);
        if (entityValue != null) return entityValue;

        BlockPos entityPos = entity == null ? null : entity.blockPosition();
        BlockPos resolvedPos = entityPos != null ? entityPos : pos;
        return switch (key) {
            case "x", "player_x" -> resolvedPos == null ? null : Integer.toString(resolvedPos.getX());
            case "y", "player_y" -> resolvedPos == null ? null : Integer.toString(resolvedPos.getY());
            case "z", "player_z" -> resolvedPos == null ? null : Integer.toString(resolvedPos.getZ());
            case "coordinates", "coords", "position" -> resolvedPos == null ? null
                : resolvedPos.getX() + ", " + resolvedPos.getY() + ", " + resolvedPos.getZ();
            case "dimension", "dimension_id", "world" -> level == null ? null
                : level.dimension().location().toString();
            default -> null;
        };
    }

    private static ServerPlayer findOnlinePlayer(ServerLevel level, String playerName) {
        if (level == null || level.getServer() == null) return null;
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.getGameProfile().getName().equalsIgnoreCase(playerName)) return player;
        }
        return null;
    }

    public static String formatTextWithVariables(String text, ServerLevel level, BlockPos pos) {
        return formatTextWithVariables(text, level, pos, null);
    }

    public static void clearBlockVariables(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) return;

        Map<String, Object> vars = ScriptRuntimeServices.loadWorldVariables();
        String posSuffix = "_" + level.dimension().location().getPath()+"_"+pos.getX()+"_"+pos.getY() +"_"+pos.getZ();

        boolean changed = vars.keySet().removeIf(key -> key.endsWith(posSuffix));

        if (changed) {
            ScriptRuntimeServices.saveWorldVariables(vars);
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

    public static void processWhileLoops(MinecraftServer server) {
        if (server == null || pendingWhileLoops.isEmpty()) return;

        Map<String, Object> variables = ScriptRuntimeServices.loadWorldVariables();
        for (PendingWhileLoop loop : new ArrayList<>(pendingWhileLoops.values())) {
            if (pendingWhileLoops.get(loop.key) != loop) continue;
            if (loop.firstRepeatTick >= 0 && server.getTickCount() < loop.firstRepeatTick) continue;
            if (server.getLevel(loop.level.dimension()) != loop.level
                || (loop.entity != null && (loop.entity.isRemoved() || loop.entity.level() != loop.level))) {
                pendingWhileLoops.remove(loop.key);
                continue;
            }
            if (!ScriptWhileLoop.isEnabled(loop.definition, variables)) {
                pendingWhileLoops.remove(loop.key);
                continue;
            }

            ScriptLoopControl.Command command = executeLoopBody(loop.definition.actions(), loop.level, loop.pos,
                loop.entity, loop.isCustomScript, loop.triggerItemId, loop.droppedItemId,
                ScriptLoopControl.Kind.WHILE);
            if (command == ScriptLoopControl.Command.BREAK) pendingWhileLoops.remove(loop.key);
        }
    }

    private static void scheduleWhileLoop(JsonElement element, ServerLevel level, BlockPos pos, Entity entity,
                                          boolean isCustomScript, String triggerItemId, String droppedItemId) {
        scheduleConditionLoop(element, level, pos, entity, isCustomScript, triggerItemId, droppedItemId, false);
    }

    private static void scheduleDoWhileLoop(JsonElement element, ServerLevel level, BlockPos pos, Entity entity,
                                            boolean isCustomScript, String triggerItemId, String droppedItemId) {
        scheduleConditionLoop(element, level, pos, entity, isCustomScript, triggerItemId, droppedItemId, true);
    }

    private static void scheduleConditionLoop(JsonElement element, ServerLevel level, BlockPos pos, Entity entity,
                                              boolean isCustomScript, String triggerItemId, String droppedItemId,
                                              boolean doWhile) {
        ScriptWhileLoop.Definition definition = ScriptWhileLoop.parse(element);
        if (definition == null || containsActionDeep(element, Set.of("wait", "delay", "pause"))) {
            String signature = String.valueOf(element);
            if (invalidWhileLoopsLogged.add(signature)) {
                LOGGER.warn("Ignoring invalid RadLink {} loop: {}", doWhile ? "doWhile" : "while", signature);
            }
            return;
        }

        if (doWhile && executeLoopBody(definition.actions(), level, pos, entity, isCustomScript, triggerItemId,
            droppedItemId, ScriptLoopControl.Kind.DO_WHILE) == ScriptLoopControl.Command.BREAK) return;

        if (!ScriptWhileLoop.isEnabled(definition, ScriptRuntimeServices.loadWorldVariables())) return;

        String context = entity != null ? entity.getUUID().toString() : pos == null ? "none" : pos.immutable().toString();
        String key = (doWhile ? "doWhile" : "while") + "|" + level.dimension().location() + "|" + context + "|"
            + definition.conditions() + "|" + definition.actions() + "|" + isCustomScript + "|" + triggerItemId
            + "|" + droppedItemId;
        if (pendingWhileLoops.containsKey(key)) return;
        if (pendingWhileLoops.size() >= MAX_ACTIVE_WHILE_LOOPS) {
            if (invalidWhileLoopsLogged.add("limit")) {
                LOGGER.warn("RadLink while loop limit reached ({} active loops)", MAX_ACTIVE_WHILE_LOOPS);
            }
            return;
        }

        long firstRepeatTick = doWhile ? level.getServer().getTickCount() + 1L : -1L;
        pendingWhileLoops.put(key, new PendingWhileLoop(key, definition, level, pos, entity,
            isCustomScript, triggerItemId, droppedItemId, firstRepeatTick));
    }

    private static ScriptLoopControl.Command executeLoopBody(JsonElement actions, ServerLevel level, BlockPos pos,
                                                              Entity entity, boolean isCustomScript,
                                                              String triggerItemId, String droppedItemId,
                                                              ScriptLoopControl.Kind kind) {
        ScriptLoopControl.State state = activeLoopControl.get();
        boolean ownsState = state == null;
        if (ownsState) {
            state = new ScriptLoopControl.State();
            activeLoopControl.set(state);
        }

        ScriptLoopControl.Frame frame = state.push(kind);
        try {
            executeActions(actions, level, pos, entity, isCustomScript, triggerItemId, droppedItemId);
            return state.consume(frame);
        } finally {
            state.pop(frame);
            if (ownsState) activeLoopControl.remove();
        }
    }

    private static boolean containsActionDeep(JsonElement element, Set<String> actionNames) {
        if (element == null || element.isJsonNull()) return false;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (containsActionDeep(child, actionNames)) return true;
            }
        } else if (element.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                if (actionNames.contains(entry.getKey().toLowerCase(Locale.ROOT))
                    || containsActionDeep(entry.getValue(), actionNames)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void processPendingActionQueues(ServerLevel level) {
        pendingActionQueues.entrySet().removeIf(entry -> {
            PendingActionQueue queue = entry.getValue();
            return queue.level == level && processPendingActionQueue(queue);
        });
    }

    private static boolean processPendingActionQueue(PendingActionQueue queue) {
        ScriptLoopControl.State previousState = activeLoopControl.get();
        activeLoopControl.set(queue.loopControl);
        queue.loopControl.enterExecution();
        try {
            if (queue.waitState != null) {
                boolean stopConditionMet = matchesActionCondition(queue.stopCondition, queue);
                boolean continueConditionMet = matchesActionCondition(queue.continueCondition, queue);
                ScriptWaitState.Result result = queue.waitState.tick(stopConditionMet, continueConditionMet);
                if (result == ScriptWaitState.Result.CANCEL) return true;
                if (result == ScriptWaitState.Result.WAITING) return false;
                queue.waitState = null;
                queue.stopCondition = null;
                queue.continueCondition = null;
            }

            while (queue.currentIndex < queue.actions.size()) {
                int nextIndex = handleLoopSignal(queue.actions, queue.currentIndex, queue.loopControl);
                if (nextIndex == -2) return true;
                if (nextIndex >= 0) {
                    queue.currentIndex = nextIndex;
                    continue;
                }

                JsonElement element = queue.actions.get(queue.currentIndex);
                ScriptLoopControl.Marker marker = ScriptLoopControl.readMarker(element);
                if (marker != null) {
                    handleLoopMarker(marker, queue.loopControl);
                    queue.currentIndex++;
                    continue;
                }

                if (element.isJsonObject()) {
                    JsonObject action = element.getAsJsonObject();
                    boolean isPause = action.has("pause");
                    if ((action.has("wait") || action.has("delay") || isPause)
                        && queue.currentIndex + 1 < queue.actions.size()) {
                        JsonElement waitElement = isPause ? action.get("pause")
                            : action.has("wait") ? action.get("wait") : action.get("delay");
                        WaitActionConfig config = parseWaitAction(waitElement, isPause);
                        if (config != null) {
                            if (matchesActionCondition(config.stopCondition(), queue)) return true;
                            if (matchesActionCondition(config.continueCondition(), queue)) {
                                queue.currentIndex++;
                                return false;
                            }
                            queue.waitState = new ScriptWaitState(config.ticks(), config.waitForCondition());
                            queue.stopCondition = config.stopCondition();
                            queue.continueCondition = config.continueCondition();
                            queue.currentIndex++;
                            return false;
                        }
                    }

                    executSingleAction(action, queue.level, queue.pos, queue.entity, queue.isCustomScript,
                        queue.triggerItemId, queue.droppedItemId, null);
                    queue.currentIndex++;
                    int controlIndex = handleLoopSignal(queue.actions, queue.currentIndex - 1,
                        queue.loopControl);
                    if (controlIndex == -2) return true;
                    if (controlIndex >= 0) queue.currentIndex = controlIndex;
                    return queue.currentIndex >= queue.actions.size();
                }
                queue.currentIndex++;
            }
            return true;
        } finally {
            queue.loopControl.exitExecution();
            if (previousState == null) activeLoopControl.remove();
            else activeLoopControl.set(previousState);
        }
    }

    private static WaitActionConfig parseWaitAction(JsonElement element, boolean pause) {
        int ticks = 0;
        JsonObject stopCondition = null;
        JsonObject continueCondition = null;
        if (element != null && element.isJsonObject()) {
            JsonObject waitObject = element.getAsJsonObject();
            JsonElement duration = waitObject.has("for") ? waitObject.get("for")
                : waitObject.has("duration") ? waitObject.get("duration")
                : waitObject.get("time");
            ticks = parseTimeWithUnit(duration);
            JsonElement stop = waitObject.has("stop_if") ? waitObject.get("stop_if")
                : waitObject.get("cancel_if");
            if (stop != null && stop.isJsonObject()) stopCondition = stop.getAsJsonObject();
            JsonElement continuation = pause && waitObject.has("until")
                ? waitObject.get("until") : waitObject.get("continue_if");
            if (continuation != null && continuation.isJsonObject()) {
                continueCondition = continuation.getAsJsonObject();
            }
        } else {
            ticks = parseTimeWithUnit(element);
        }

        boolean waitForCondition = continueCondition != null;
        if (ticks <= 0 && !waitForCondition) return null;
        return new WaitActionConfig(ticks, stopCondition, continueCondition, waitForCondition);
    }

    private static boolean matchesActionCondition(JsonObject condition, PendingActionQueue queue) {
        return condition != null && checkNestedCondition(condition, queue.level, queue.pos, queue.entity);
    }

    public static void processWorldTick(ServerLevel level, CustomDefinitions.CustomScriptDefinition script, boolean isCustomScript){
        JsonObject ifObj = script.ifCondition();
        if (isEquipTrigger(script.trigger())) {
            processEquipScripts(level, script, ifObj == null ? new JsonObject() : ifObj, isCustomScript);
            return;
        }
        if (ifObj == null || isGlobalEventTrigger(script.trigger()) || hasGuiOpenWho(ifObj)) return;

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
                Map<String, Object> variables = ScriptRuntimeServices.loadWorldVariables();
                if (parseLong(variables.get(variableKey), -1L) == currentDay) return;
                if (!checkConditions(ifObj, null, level, null, null)) return;

                variables.put(variableKey, (double) currentDay);
                ScriptRuntimeServices.saveWorldVariables(variables);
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
            || "block_place".equalsIgnoreCase(who) || "item_craft".equalsIgnoreCase(who)
            || "item_pickup".equalsIgnoreCase(who)) {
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

    static boolean isGlobalEventTrigger(String trigger) {
        if (trigger == null) return false;
        String normalized = trigger.trim();
        return "join".equalsIgnoreCase(normalized)
            || "leave".equalsIgnoreCase(normalized)
            || "dimension_change".equalsIgnoreCase(normalized)
            || "block_break".equalsIgnoreCase(normalized)
            || "block_place".equalsIgnoreCase(normalized)
            || "item_pickup".equalsIgnoreCase(normalized)
            || "item_craft".equalsIgnoreCase(normalized)
            || "energy_full".equalsIgnoreCase(normalized)
            || "energy_empty".equalsIgnoreCase(normalized)
            || isGuiOpenTrigger(normalized);
    }

    private static boolean isEquipTrigger(String trigger) {
        return trigger != null && ("equip".equalsIgnoreCase(trigger.trim())
            || "unequip".equalsIgnoreCase(trigger.trim()));
    }

    static boolean matchesEquipTransition(String trigger, boolean wasEquipped, boolean isEquipped) {
        if (trigger == null) return false;
        String normalized = trigger.trim();
        return ("equip".equalsIgnoreCase(normalized) && !wasEquipped && isEquipped)
            || ("unequip".equalsIgnoreCase(normalized) && wasEquipped && !isEquipped);
    }

    private static boolean isGuiOpenTrigger(String trigger) {
        return trigger != null && ("open_gui".equalsIgnoreCase(trigger.trim())
            || trigger.trim().regionMatches(true, 0, "open_gui_", 0, "open_gui_".length()));
    }

    private static boolean hasGuiOpenWho(JsonObject ifObj) {
        return ifObj.has("who") && ifObj.get("who").isJsonPrimitive()
            && ifObj.getAsJsonPrimitive("who").isString()
            && isGuiOpenTrigger(ifObj.get("who").getAsString());
    }

    private static boolean hasScriptTrigger(CustomDefinitions.CustomScriptDefinition script, String trigger) {
        return script.trigger() != null && trigger.equalsIgnoreCase(script.trigger().trim());
    }

    static boolean matchesScriptTriggerOrLegacyWho(CustomDefinitions.CustomScriptDefinition script, String trigger,
                                                   JsonObject ifObj) {
        if (script.trigger() != null && !script.trigger().isBlank()) {
            return hasScriptTrigger(script, trigger);
        }
        return ifObj != null && ifObj.has("who") && ifObj.get("who").isJsonPrimitive()
            && ifObj.getAsJsonPrimitive("who").isString()
            && trigger.equalsIgnoreCase(ifObj.get("who").getAsString().trim());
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

        List<Entity> entitiesToCheck = new ArrayList<>();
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

        List<LivingEntity> entitiesToCheck = new ArrayList<>();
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
        boolean hasTopLevelEquipTrigger = isEquipTrigger(script.trigger());
        String triggerKey = hasTopLevelEquipTrigger ? script.trigger().trim() : "legacy";

        for (LivingEntity entity : entitiesToCheck) {
            if (!entity.isAlive()) continue;

            String currentArmor = getArmorSignature(entity, itemFilter);
            String key = entity.getUUID() + ":" + script.id() + ":" + itemFilter + ":" + triggerKey;
            String previousArmor = equipStateTracker.getOrDefault(key, "");

            boolean wasEquipped = !previousArmor.isEmpty();
            boolean isEquipped = !currentArmor.isEmpty();

            equipStateTracker.put(key, currentArmor);

            if (hasTopLevelEquipTrigger && matchesEquipTransition(script.trigger(), wasEquipped, isEquipped)) {
                tryExecuteActions(script, script.thenActions(), level, entity.blockPosition(), entity, isCustomScript);
            } else if (!hasTopLevelEquipTrigger && isEquipped && !wasEquipped) {
                if (hasEquip) {
                    tryExecuteActions(script, thenObj.get("equip"), level, entity.blockPosition(), entity,
                                                                                          isCustomScript);
                }
            } else if (!hasTopLevelEquipTrigger && !isEquipped && wasEquipped) {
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

        List<LivingEntity> entitiesToCheck = new ArrayList<>();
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

        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition();
            if (ifObj == null) ifObj = new JsonObject();
            if (!matchesScriptTriggerOrLegacyWho(script, "join", ifObj)) continue;

            if (checkConditions(ifObj, null, player.serverLevel(), player.blockPosition(), player)) {
                tryExecuteActions(script, script.thenActions(), player.serverLevel(), player.blockPosition(), player,
                                                                                          false);
            }
        }
    }

    public static void processLeaveScripts(ServerPlayer player) {
        if (player == null) return;

        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        ServerLevel level = player.serverLevel();
        if (level == null) return;

        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition();
            if (ifObj == null) ifObj = new JsonObject();
            if (!matchesScriptTriggerOrLegacyWho(script, "leave", ifObj)) continue;

            if (checkConditions(ifObj, null, level, player.blockPosition(), player)) {
                tryExecuteActions(script, script.thenActions(), level, player.blockPosition(), player, false);
            }
        }
    }

    public static void processDimensionChangeScripts(ServerPlayer player, String fromDimension, String toDimension) {
        if (player == null || player.level().isClientSide()) return;

        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition() == null ? new JsonObject() : script.ifCondition();
            if (!hasScriptTrigger(script, "dimension_change")
                || !matchesDimensionChangeConditions(ifObj, fromDimension, toDimension)) continue;

            if (checkConditions(ifObj, null, level, pos, player)) {
                tryExecuteActions(script, script.thenActions(), level, pos, player, false);
            }
        }
    }

    static boolean matchesDimensionChangeConditions(JsonObject conditions, String fromDimension, String toDimension) {
        if (conditions == null) return true;
        if (conditions.has("from_dimension")
            && !matchesResourceSelector(conditions.get("from_dimension"), fromDimension)) return false;
        if (conditions.has("to_dimension")
            && !matchesResourceSelector(conditions.get("to_dimension"), toDimension)) return false;
        return !conditions.has("dimension")
            || matchesResourceSelector(conditions.get("dimension"), toDimension);
    }

    public static void processBlockBreakScripts(ServerPlayer player,Block block,BlockPos pos) {
        if (player == null || player.level().isClientSide()) return;

        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        ServerLevel level = player.serverLevel();
        if (level == null) return;

        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition();
            if (ifObj == null) ifObj = new JsonObject();
            if (!matchesScriptTriggerOrLegacyWho(script, "block_break", ifObj)) continue;

            if (checkConditions(ifObj, null, level, pos, player)) {
                tryExecuteActions(script, script.thenActions(), level, pos, player, false);
            }
        }
    }

    public static void processBlockPlaceScripts(ServerPlayer player, BlockState placedBlock, BlockPos pos) {
        if (player == null || player.level().isClientSide() || placedBlock == null || pos == null) return;

        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        ServerLevel level = player.serverLevel();
        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition() == null ? new JsonObject() : script.ifCondition();
            if (!hasScriptTrigger(script, "block_place")) continue;

            if (checkConditions(ifObj, placedBlock, level, pos, player)) {
                tryExecuteActions(script, script.thenActions(), level, pos, player, false);
            }
        }
    }

    public static void processItemPickupScripts(ServerPlayer player, ItemStack pickedStack) {
        if (player == null || player.level().isClientSide() || pickedStack == null || pickedStack.isEmpty()) return;

        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        String pickedItemId = BuiltInRegistries.ITEM.getKey(pickedStack.getItem()).toString();
        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition() == null ? new JsonObject() : script.ifCondition();
            if (!hasScriptTrigger(script, "item_pickup")) continue;

            if (checkConditions(ifObj, null, level, pos, player, pickedStack)) {
                tryExecuteActions(script, script.thenActions(), level, pos, player, false, pickedItemId, null);
            }
        }
    }

    public static void processCraftScripts(ServerPlayer player, ItemStack craftedStack) {
        if (player == null || player.level().isClientSide() || craftedStack == null || craftedStack.isEmpty()) return;

        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);

        ServerLevel level = player.serverLevel();
        if (level == null) return;

        BlockPos pos = player.blockPosition();
        String craftedItemId = BuiltInRegistries.ITEM.getKey(craftedStack.getItem()).toString();
        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition() == null ? new JsonObject() : script.ifCondition();

            if (!hasScriptTrigger(script, "item_craft")) continue;

            if (checkConditions(ifObj, null, level, pos, player, craftedStack)) {
                tryExecuteActions(script, script.thenActions(), level, pos, player, false, craftedItemId, null);
            }
        }
    }

    public static void processItemTrigger(ServerPlayer player, ItemStack stack, BlockPos pos, String trigger,
                                          BlockState blockState) {
        if (player == null || stack == null || stack.isEmpty() || trigger == null || player.level().isClientSide()) {
            return;
        }
        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
        if (worldDataDir == null) return;

        ResourceLocation itemLocation = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemLocation == null) return;
        String itemId = itemLocation.toString();
        String droppedItemId = "throw".equalsIgnoreCase(trigger) ? itemId : null;
        ServerLevel level = player.serverLevel();
        BlockPos targetPos = pos == null ? player.blockPosition() : pos;

        for (CustomDefinitions.CustomScriptDefinition script : CustomDefinitions.loadScripts(worldDataDir)) {
            if (!matchesElementId(script.id(), itemId) || !matchesItemTrigger(script.trigger(), trigger)) continue;
            JsonObject ifObj = script.ifCondition() == null ? new JsonObject() : script.ifCondition();
            if (checkConditions(ifObj, blockState, level, targetPos, player, stack)) {
                tryExecuteActions(script, script.thenActions(), level, targetPos, player, false, itemId, droppedItemId);
            }
        }

        for (CustomDefinitions.CustomItemDefinition definition : CustomDefinitions.loadItems(worldDataDir)) {
            if (!matchesElementId(definition.id(), itemId) || !matchesItemTrigger(definition.trigger(), trigger)) continue;
            JsonObject ifObj = definition.ifCondition() == null ? new JsonObject() : definition.ifCondition();
            if (checkConditions(ifObj, blockState, level, targetPos, player, stack)) {
                CustomDefinitions.CustomScriptDefinition script = new CustomDefinitions.CustomScriptDefinition(
                    definition.id(), definition.trigger(), definition.ifCondition(), definition.thenActions());
                tryExecuteActions(script, script.thenActions(), level, targetPos, player, false, itemId, droppedItemId);
            }
        }
    }

    private static boolean matchesElementId(String configuredId, String itemId) {
        if (configuredId == null) return false;
        String normalized = configuredId.trim().toLowerCase(Locale.ROOT);
        String full = itemId.toLowerCase(Locale.ROOT);
        String path = full.substring(full.indexOf(':') + 1);
        return normalized.equals(full) || normalized.equals(path);
    }

    static boolean matchesItemTrigger(String configured, String current) {
        if (configured == null || current == null) return false;
        if (configured.trim().equalsIgnoreCase(current)) return true;
        if ("right_click".equalsIgnoreCase(configured)) {
            return "right_click_block".equalsIgnoreCase(current) || "interact_entity".equalsIgnoreCase(current);
        }
        if ("left_click".equalsIgnoreCase(configured)) {
            return "left_click_block".equalsIgnoreCase(current) || "attack_entity".equalsIgnoreCase(current);
        }
        return false;
    }

    public static void processGuiOpenScripts(ServerPlayer player, String guiType) {
        if (player == null || player.level().isClientSide()) return;

        Path worldDataDir = ScriptRuntimeServices.worldDataDirectory();
        if (worldDataDir == null) return;
        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDir);
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();

        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            JsonObject ifObj = script.ifCondition();
            if (ifObj == null) ifObj = new JsonObject();

            String configuredTrigger = script.trigger();
            if (configuredTrigger == null || configuredTrigger.isBlank()) {
                configuredTrigger = hasGuiOpenWho(ifObj) ? ifObj.get("who").getAsString() : null;
            }
            if (!matchesGuiOpenTrigger(configuredTrigger, guiType)) continue;

            if (checkConditions(ifObj, null, level, pos, player)) {
                tryExecuteActions(script, script.thenActions(), level, pos, player, false);
            }
        }
    }

    static boolean matchesGuiOpenTrigger(String trigger, String guiType) {
        if (trigger == null || guiType == null) return false;
        String normalizedTrigger = trigger.trim();
        return "open_gui".equalsIgnoreCase(normalizedTrigger)
            || ("open_gui_" + guiType).equalsIgnoreCase(normalizedTrigger)
            || ("anvil".equalsIgnoreCase(guiType) && "open_gui_anvail".equalsIgnoreCase(normalizedTrigger));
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
        tryExecuteActions(script, thenActions, level, pos, entity, isCustomScript, null, null);
    }

    public static void tryExecuteActions(
        CustomDefinitions.CustomScriptDefinition script,
        JsonElement thenActions,
        ServerLevel level,
        BlockPos pos,
        Entity entity,
        boolean isCustomScript,
        String triggerItemId,
        String droppedItemId
    ) {
        if (isLimitedResponseExhausted(script)) return;
        JsonElement expandedActions = expandForLoops(thenActions, level, pos, entity);
        if (containsWaitOrDelay(expandedActions)) {
            JsonArray array = expandedActions.isJsonArray() ? expandedActions.getAsJsonArray() : null;
            if (array != null && !array.isEmpty()) {
                UUID queueId = UUID.randomUUID();
                pendingActionQueues.put(queueId, new PendingActionQueue(array, level, pos, entity, script,
                    isCustomScript, triggerItemId, droppedItemId));
            }
        } else {
            executeActions(expandedActions, level, pos, entity, isCustomScript, triggerItemId, droppedItemId);
        }
    }

    private static JsonElement expandForLoops(JsonElement actions, ServerLevel level, BlockPos pos, Entity entity) {
        try {
            actions = ScriptFunctionExpander.expand(actions, ScriptRuntimeServices.loadWorldFunctions());
        } catch (IllegalArgumentException exception) {
            String message = exception.getMessage() == null ? "invalid function call" : exception.getMessage();
            if (invalidFunctionExpansionsLogged.add(message)) {
                LOGGER.warn("Ignoring RadLink actions because function expansion failed: {}", message);
            }
            return new JsonArray();
        }
        return expandForLoops(actions, level, pos, entity, new ForExpansionState());
    }

    private static JsonElement expandForLoops(JsonElement actions, ServerLevel level, BlockPos pos, Entity entity,
                                              ForExpansionState state) {
        if (actions == null || actions.isJsonNull()) return actions;
        if (actions.isJsonArray()) return expandForActionList(actions, level, pos, entity, state);
        if (actions.isJsonObject()) {
            JsonObject action = actions.getAsJsonObject();
            if (action.has("for")) {
                JsonArray expanded = new JsonArray();
                appendForAction(action, expanded, level, pos, entity, state);
                return expanded;
            }
            return expandNestedActionLists(action, level, pos, entity, state);
        }
        return actions.deepCopy();
    }

    private static JsonArray expandForActionList(JsonElement actions, ServerLevel level, BlockPos pos, Entity entity,
                                                 ForExpansionState state) {
        JsonArray expanded = new JsonArray();
        if (actions == null || actions.isJsonNull()) return expanded;
        if (actions.isJsonArray()) {
            for (JsonElement action : actions.getAsJsonArray()) {
                appendAction(action, expanded, level, pos, entity, state);
            }
        } else {
            appendAction(actions, expanded, level, pos, entity, state);
        }
        return expanded;
    }

    private static void appendAction(JsonElement action, JsonArray output, ServerLevel level, BlockPos pos,
                                     Entity entity, ForExpansionState state) {
        if (action == null || !action.isJsonObject()) return;
        JsonObject actionObject = action.getAsJsonObject();
        if (actionObject.has("for")) {
            appendForAction(actionObject, output, level, pos, entity, state);
            return;
        }
        if (state.hasLoop && state.actions >= MAX_FOR_EXPANDED_ACTIONS) {
            logForLoopLimit("expanded-actions");
            return;
        }
        state.actions++;
        output.add(expandNestedActionLists(actionObject, level, pos, entity, state));
    }

    private static void appendForAction(JsonObject action, JsonArray output, ServerLevel level, BlockPos pos,
                                        Entity entity, ForExpansionState state) {
        JsonElement loopElement = action.get("for");
        if (loopElement == null || !loopElement.isJsonObject()) {
            logInvalidForLoop(String.valueOf(loopElement));
            return;
        }

        JsonObject loop = loopElement.getAsJsonObject();
        String variable = loop.has("var") && loop.get("var").isJsonPrimitive()
            ? loop.get("var").getAsString() : "";
        JsonElement rangeElement = loop.get("range");
        JsonElement body = loop.has("actions") ? loop.get("actions") : loop.get("do");
        if (!variable.matches("[A-Za-z_][A-Za-z0-9_]*") || rangeElement == null || body == null) {
            logInvalidForLoop(loop.toString());
            return;
        }

        final int requestedIterations;
        try {
            requestedIterations = ScriptForLoop.iterationCount(parseValueOrVar(rangeElement, level, pos, entity));
        } catch (IllegalArgumentException exception) {
            logInvalidForLoop(loop.toString());
            return;
        }
        if (requestedIterations > ScriptForLoop.MAX_ITERATIONS) {
            logForLoopLimit(loop.toString());
        }
        int boundedIterations = Math.min(requestedIterations, ScriptForLoop.MAX_ITERATIONS);
        if (boundedIterations == 0) return;
        state.hasLoop = true;
        String loopId = Long.toString(System.nanoTime()) + "-" + UUID.randomUUID();
        output.add(ScriptLoopControl.marker("start", loopId));

        for (int index = 0; index < boundedIterations; index++) {
            if (state.iterations >= MAX_FOR_EXPANSION_ITERATIONS) {
                logForLoopLimit("total-iterations");
                break;
            }
            state.iterations++;
            output.add(ScriptLoopControl.marker("iteration_start", loopId));
            JsonArray iterationActions = ScriptForLoop.actionsForIteration(body, variable, index);
            for (JsonElement iterationAction : iterationActions) {
                appendAction(iterationAction, output, level, pos, entity, state);
            }
            output.add(ScriptLoopControl.marker("iteration_end", loopId));
        }
        output.add(ScriptLoopControl.marker("end", loopId));
    }

    private static JsonObject expandNestedActionLists(JsonObject action, ServerLevel level, BlockPos pos,
                                                       Entity entity, ForExpansionState state) {
        JsonObject expanded = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : action.entrySet()) {
            String key = entry.getKey();
            JsonElement value = entry.getValue();
            if (isNestedActionList(key)) {
                expanded.add(key, expandForActionList(value, level, pos, entity, state));
            } else if ("case".equalsIgnoreCase(key) && value.isJsonArray()) {
                JsonArray cases = new JsonArray();
                for (JsonElement caseElement : value.getAsJsonArray()) {
                    cases.add(caseElement.isJsonObject()
                        ? expandNestedActionLists(caseElement.getAsJsonObject(), level, pos, entity, state)
                        : caseElement.deepCopy());
                }
                expanded.add(key, cases);
            } else {
                expanded.add(key, value.deepCopy());
            }
        }
        return expanded;
    }

    private static boolean isNestedActionList(String key) {
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "then", "else", "run", "on_enter", "on_leave", "equip", "unequip" -> true;
            default -> false;
        };
    }

    private static void logInvalidForLoop(String signature) {
        if (invalidForLoopsLogged.add("invalid:" + signature)) {
            LOGGER.warn("Ignoring invalid RadLink for loop: {}", signature);
        }
    }

    private static void logForLoopLimit(String signature) {
        if (invalidForLoopsLogged.add("limit:" + signature)) {
            LOGGER.warn("RadLink for loop reached a safety limit: {}", signature);
        }
    }

    private static boolean containsWaitOrDelay(JsonElement elem) {
        if (elem == null || elem.isJsonNull()) return false;
        if (elem.isJsonArray()) {
            for (JsonElement e : elem.getAsJsonArray()) {
                if (e.isJsonObject()) {
                    JsonObject obj = e.getAsJsonObject();
                    if (obj.has("wait") || obj.has("delay") || obj.has("pause")) return true;
                }
            }
        }
        return false;
    }

    public static boolean checkConditions(JsonObject ifObj, BlockState state,ServerLevel level,
                                                                                     BlockPos pos,Entity entity) {
        return checkConditions(ifObj, state, level, pos, entity, null);
    }

    private static boolean checkConditions(JsonObject ifObj, BlockState state, ServerLevel level,
                                           BlockPos pos, Entity entity, ItemStack eventItem) {
        if (ifObj.has("entity") && !matchesEntityCondition(ifObj.get("entity"), entity)) {
            return false;
        }

        if (ifObj.has("mob_on_block")) {
            JsonElement mobOnBlockCondition = ifObj.get("mob_on_block");
            if (level == null || pos == null || !mobOnBlockCondition.isJsonPrimitive()
                || !mobOnBlockCondition.getAsJsonPrimitive().isBoolean()
                || hasMobStandingOnBlock(level, pos) != mobOnBlockCondition.getAsBoolean()) {
                return false;
            }
        }

        if (ifObj.has("block") && ifObj.get("block").isJsonObject()
            && !matchesBlockCondition(ifObj.getAsJsonObject("block"), state, level, pos)) {
            return false;
        }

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

        if (ifObj.has("item") && eventItem != null
            && !matchesItemStackCondition(ifObj.get("item"), eventItem)) {
            return false;
        }

        if (ifObj.has("item") && eventItem == null && entity instanceof LivingEntity living) {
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

        if (ifObj.has("energy") && !matchesEnergyCondition(ifObj.get("energy"), ifObj, level, pos, entity,
            eventItem)) {
            return false;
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
                    if (ScriptRuntimeServices.isKeyPressed(entity, keyName)) {
                        anyPressed = true;
                        break;
                    }
                }
                if (!anyPressed) return false;
            } else if (keyPressElem.isJsonObject()) {
                JsonObject kpObj = keyPressElem.getAsJsonObject();
                if (kpObj.has("==")) {
                    String keyName = KeyPressTracker.normalizeKey(kpObj.get("==").getAsString());
                    if (!ScriptRuntimeServices.isKeyPressed(entity, keyName)) return false;
                }
                if (kpObj.has("!=")) {
                    String keyName = KeyPressTracker.normalizeKey(kpObj.get("!=").getAsString());
                    if (ScriptRuntimeServices.isKeyPressed(entity, keyName)) return false;
                }
            } else {
                String keyName = KeyPressTracker.normalizeKey(keyPressElem.getAsString());
                if (!ScriptRuntimeServices.isKeyPressed(entity, keyName)) return false;
            }
        }

        if (state != null) {
            for (Map.Entry<String, JsonElement> entry : ifObj.entrySet()) {
                String key = entry.getKey();
                if (key.equalsIgnoreCase("block") || key.equalsIgnoreCase("who") || key.equalsIgnoreCase("If") ||
                    key.equalsIgnoreCase("timeCycles") || key.equalsIgnoreCase("query") ||
                    key.equalsIgnoreCase("calc") ||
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

    private static boolean matchesEntityCondition(JsonElement selector, Entity entity) {
        if (entity == null) {
            return false;
        }
        if (selector.isJsonArray()) {
            for (JsonElement element : selector.getAsJsonArray()) {
                if (matchesEntityCondition(element, entity)) {
                    return true;
                }
            }
            return false;
        }

        String entityId = EntityType.getKey(entity.getType()).toString();
        if (selector.isJsonPrimitive()) {
            return matchesResourceSelector(selector, entityId);
        }
        if (!selector.isJsonObject()) {
            return false;
        }

        JsonObject condition = selector.getAsJsonObject();
        if (condition.has("==") && !matchesResourceSelector(condition.get("=="), entityId)) {
            return false;
        }
        if (condition.has("!=") && matchesResourceSelector(condition.get("!="), entityId)) {
            return false;
        }
        if (condition.has("item") && (!(entity instanceof ItemEntity itemEntity)
            || !matchesItemStackCondition(condition.get("item"), itemEntity.getItem()))) {
            return false;
        }
        return true;
    }

    private static boolean matchesItemStackCondition(JsonElement selector, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (selector.isJsonArray()) {
            for (JsonElement element : selector.getAsJsonArray()) {
                if (matchesItemStackCondition(element, stack)) {
                    return true;
                }
            }
            return false;
        }

        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (selector.isJsonObject()) {
            JsonObject condition = selector.getAsJsonObject();
            if (condition.has("==") && !matchesResourceSelector(condition.get("=="), itemId)) {
                return false;
            }
            return !condition.has("!=") || !matchesResourceSelector(condition.get("!="), itemId);
        }
        return matchesResourceSelector(selector, itemId);
    }

    private static boolean matchesBlockCondition(
        JsonObject condition,
        BlockState contextState,
        ServerLevel level,
        BlockPos pos
    ) {
        JsonElement expected = condition.has("this") ? condition.get("this") : condition.get("==");
        JsonElement unexpected = condition.get("!=");
        if (expected == null && unexpected == null) {
            return true;
        }

        BlockPos targetPos = pos;
        if (condition.has("coordinates_1") && condition.get("coordinates_1").isJsonArray()) {
            targetPos = parseCustomCoords(condition.getAsJsonArray("coordinates_1"), targetPos);
        }

        BlockState targetState = contextState != null && (pos == null || pos.equals(targetPos))
            ? contextState
            : targetPos != null && level != null ? level.getBlockState(targetPos) : null;
        if (targetState == null) {
            return false;
        }

        String actualId = BuiltInRegistries.BLOCK.getKey(targetState.getBlock()).toString();
        return (expected == null || matchesResourceSelector(expected, actualId))
            && (unexpected == null || !matchesResourceSelector(unexpected, actualId));
    }

    private static boolean hasMobStandingOnBlock(ServerLevel level, BlockPos blockPos) {
        return hasMobStandingOnBlock(level, blockPos, new JsonObject());
    }

    private static boolean hasMobStandingOnBlock(ServerLevel level, BlockPos blockPos, JsonObject condition) {
        if (level == null || blockPos == null) return false;
        AABB searchArea = new AABB(
            blockPos.getX(), blockPos.getY() + 1.0D, blockPos.getZ(),
            blockPos.getX() + 1.0D, blockPos.getY() + 3.0D, blockPos.getZ() + 1.0D
        );
        return !level.getEntitiesOfClass(Mob.class, searchArea, mob -> mob.isAlive()
            && isMobStandingOnBlock(mob.onGround(), mob.getOnPos(), blockPos)
            && matchesMobOnBlockEntity(condition, EntityType.getKey(mob.getType()).toString())).isEmpty();
    }

    private static boolean hasEntityAtRelativeCoordinates(
        ServerLevel level,
        BlockPos origin,
        JsonObject condition,
        Entity ignoredEntity
    ) {
        JsonElement relativeCoordinates = condition.get("relCoordinates");
        if (level == null || origin == null || relativeCoordinates == null || !relativeCoordinates.isJsonArray()) {
            return false;
        }

        for (JsonElement coordinateElement : relativeCoordinates.getAsJsonArray()) {
            BlockPos targetPosition = parseRelativeEntityPosition(origin, coordinateElement);
            if (targetPosition == null) {
                continue;
            }

            AABB targetArea = new AABB(
                targetPosition.getX(), targetPosition.getY(), targetPosition.getZ(),
                targetPosition.getX() + 1.0D, targetPosition.getY() + 1.0D, targetPosition.getZ() + 1.0D
            );
            List<Entity> entitiesAtPosition = level.getEntitiesOfClass(Entity.class, targetArea,
                candidate -> candidate != ignoredEntity && candidate.isAlive()
                    && targetPosition.equals(candidate.blockPosition()));
            if (entitiesAtPosition.isEmpty()) {
                if (allowsMissingEntity(condition)) {
                    return true;
                }
                continue;
            }
            for (Entity candidate : entitiesAtPosition) {
                if (matchesEntityAtRelativeCoordinates(condition, origin, candidate.blockPosition(),
                    EntityType.getKey(candidate.getType()).toString())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean allowsMissingEntity(JsonObject condition) {
        if (condition.has("==")) {
            return false;
        }
        if (condition.has("type") && !isNegativeOnlySelector(condition.get("type"))) {
            return false;
        }
        return condition.has("!=") || condition.has("type");
    }

    private static boolean isNegativeOnlySelector(JsonElement selector) {
        if (selector == null || !selector.isJsonObject()) {
            return false;
        }
        JsonObject comparison = selector.getAsJsonObject();
        return comparison.has("!=") && !comparison.has("==");
    }

    private static boolean matchesEntityAtRelativeCoordinates(
        JsonObject condition,
        BlockPos origin,
        BlockPos entityPosition,
        String entityId
    ) {
        if (condition == null || origin == null || entityPosition == null
            || !matchesEntityTypeCondition(condition, entityId)) {
            return false;
        }

        JsonElement relativeCoordinates = condition.get("relCoordinates");
        if (relativeCoordinates == null || !relativeCoordinates.isJsonArray()) {
            return false;
        }
        for (JsonElement coordinateElement : relativeCoordinates.getAsJsonArray()) {
            BlockPos targetPosition = parseRelativeEntityPosition(origin, coordinateElement);
            if (targetPosition != null && targetPosition.equals(entityPosition)) {
                return true;
            }
        }
        return false;
    }

    private static BlockPos parseRelativeEntityPosition(BlockPos origin, JsonElement coordinateElement) {
        if (origin == null || coordinateElement == null || !coordinateElement.isJsonObject()) {
            return null;
        }

        JsonObject coordinates = coordinateElement.getAsJsonObject();
        Integer x = parseEntityCoordinate(coordinates.get("x"), origin.getX());
        Integer y = parseEntityCoordinate(coordinates.get("y"), origin.getY());
        Integer z = parseEntityCoordinate(coordinates.get("z"), origin.getZ());
        return x == null || y == null || z == null ? null : new BlockPos(x, y, z);
    }

    private static Integer parseEntityCoordinate(JsonElement coordinate, int origin) {
        if (coordinate == null || coordinate.isJsonNull()) {
            return null;
        }

        boolean relative = false;
        String value;
        if (coordinate.isJsonObject()) {
            JsonObject relativeCoordinate = coordinate.getAsJsonObject();
            if (!relativeCoordinate.has("~")) {
                return null;
            }
            relative = true;
            value = relativeCoordinate.get("~").getAsString();
        } else if (coordinate.isJsonPrimitive()) {
            value = coordinate.getAsString();
            if ("~".equals(value)) {
                return origin;
            }
            if (value.startsWith("~")) {
                relative = true;
                value = value.substring(1);
            }
        } else {
            return null;
        }

        try {
            double parsed = value.isEmpty() ? 0.0D : Double.parseDouble(value);
            double result = relative ? origin + parsed : parsed;
            if (!Double.isFinite(result) || result < Integer.MIN_VALUE || result > Integer.MAX_VALUE) {
                return null;
            }
            return (int) Math.floor(result);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static boolean matchesMobOnBlockEntity(JsonObject condition, String entityId) {
        return matchesEntityTypeCondition(condition, entityId);
    }

    private static boolean matchesEntityTypeCondition(JsonObject condition, String entityId) {
        if (condition.has("type") && !matchesResourceSelector(condition.get("type"), entityId)) {
            return false;
        }
        JsonElement expected = condition.get("==");
        JsonElement unexpected = condition.get("!=");
        return (expected == null || matchesResourceSelector(expected, entityId))
            && (unexpected == null || !matchesResourceSelector(unexpected, entityId));
    }

    private static boolean isMobStandingOnBlock(boolean onGround, BlockPos supportPosition, BlockPos blockPos) {
        return onGround && supportPosition != null && supportPosition.equals(blockPos);
    }

    private static boolean isCoordinatesReference(JsonElement reference) {
        return reference != null && reference.isJsonPrimitive()
            && "coordinates".equalsIgnoreCase(reference.getAsString());
    }

    private static Vec3 getSummonPosition(BlockPos pos, Entity entity) {
        if (pos != null) {
            return new Vec3(pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D);
        }
        return entity == null ? Vec3.ZERO : entity.position();
    }

    private static List<SummonDefinition> parseSummonDefinitions(JsonObject summonObj) {
        List<SummonDefinition> definitions = new ArrayList<>();
        JsonElement typeElement = summonObj.get("type");
        JsonElement defaultNbt = summonObj.get("nbt");

        if (typeElement != null && typeElement.isJsonArray()) {
            for (JsonElement entry : typeElement.getAsJsonArray()) {
                if (entry.isJsonObject()) {
                    JsonObject definition = entry.getAsJsonObject();
                    JsonElement entityId = definition.has("entity") ? definition.get("entity") : definition.get("id");
                    JsonElement nbt = definition.has("nbt") ? definition.get("nbt") : defaultNbt;
                    addSummonDefinition(definitions, entityId, nbt);
                } else {
                    addSummonDefinition(definitions, entry, defaultNbt);
                }
            }
        } else {
            JsonElement entityId = typeElement != null ? typeElement : summonObj.get("id");
            addSummonDefinition(definitions, entityId, defaultNbt);
        }
        return definitions;
    }

    private static void addSummonDefinition(
        List<SummonDefinition> definitions,
        JsonElement entityIdElement,
        JsonElement nbtElement
    ) {
        if (entityIdElement == null || !entityIdElement.isJsonPrimitive()) {
            LOGGER.warn("Ignoring summon type without a valid entity ID: {}", entityIdElement);
            return;
        }

        ResourceLocation entityId = ResourceLocation.tryParse(entityIdElement.getAsString());
        EntityType<?> entityType = entityId == null ? null : BuiltInRegistries.ENTITY_TYPE.get(entityId);
        if (entityType == null) {
            LOGGER.warn("Ignoring summon type with unknown entity ID: {}", entityIdElement);
            return;
        }

        SummonNbt nbt = parseSummonNbt(nbtElement);
        definitions.add(new SummonDefinition(entityType, nbt.tag(), nbt.isBaby()));
    }

    private static SummonNbt parseSummonNbt(JsonElement nbtElement) {
        CompoundTag tag = new CompoundTag();
        Boolean isBaby = null;
        if (nbtElement == null || nbtElement.isJsonNull()) {
            return new SummonNbt(tag, null);
        }

        List<JsonElement> entries = new ArrayList<>();
        if (nbtElement.isJsonArray()) {
            nbtElement.getAsJsonArray().forEach(entries::add);
        } else {
            entries.add(nbtElement);
        }

        for (JsonElement entry : entries) {
            if (!entry.isJsonObject()) {
                LOGGER.warn("Ignoring non-object entry in summon nbt: {}", entry);
                continue;
            }

            JsonObject nbtObject = entry.getAsJsonObject().deepCopy();
            JsonElement isBabyElement = nbtObject.remove("isBaby");
            if (isBabyElement != null && isBabyElement.isJsonPrimitive()
                && isBabyElement.getAsJsonPrimitive().isBoolean()) {
                isBaby = isBabyElement.getAsBoolean();
            }

            Tag converted = JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, nbtObject);
            if (converted instanceof CompoundTag compoundTag) {
                tag.merge(compoundTag);
            }
        }
        return new SummonNbt(tag, isBaby);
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
        executeActions(thenElement, level, pos, entity, isCustomScript, null, null);
    }

    private static void executeActions(JsonElement thenElement, ServerLevel level, BlockPos pos, Entity entity,
                                       boolean isCustomScript, String triggerItemId, String droppedItemId) {
        executeActions(thenElement, level, pos, entity, isCustomScript, triggerItemId, droppedItemId, null);
    }

    private static void executeActions(JsonElement thenElement, ServerLevel level, BlockPos pos, Entity entity,
                                       boolean isCustomScript, String triggerItemId, String droppedItemId,
                                       Vec3 iterationOrigin) {
        thenElement = expandForLoops(thenElement, level, pos, entity);
        if (thenElement == null) return;

        ScriptLoopControl.State state = activeLoopControl.get();
        boolean ownsState = state == null;
        if (ownsState) {
            state = new ScriptLoopControl.State();
            activeLoopControl.set(state);
        }

        state.enterExecution();
        try {
            if (thenElement.isJsonArray()) {
                executeActionArray(thenElement.getAsJsonArray(), level, pos, entity, isCustomScript, triggerItemId,
                    droppedItemId, iterationOrigin, state);
            } else if (thenElement.isJsonObject()) {
                JsonArray singleAction = new JsonArray();
                singleAction.add(thenElement);
                executeActionArray(singleAction, level, pos, entity, isCustomScript, triggerItemId, droppedItemId,
                    iterationOrigin, state);
            }
        } finally {
            state.exitExecution();
            if (ownsState) activeLoopControl.remove();
        }
    }

    private static void executeActionArray(JsonArray actions, ServerLevel level, BlockPos pos, Entity entity,
                                           boolean isCustomScript, String triggerItemId, String droppedItemId,
                                           Vec3 iterationOrigin, ScriptLoopControl.State state) {
        for (int index = 0; index < actions.size(); index++) {
            int nextIndex = handleLoopSignal(actions, index, state);
            if (nextIndex == -2) return;
            if (nextIndex >= 0) {
                index = nextIndex - 1;
                continue;
            }

            JsonElement element = actions.get(index);
            ScriptLoopControl.Marker marker = ScriptLoopControl.readMarker(element);
            if (marker != null) {
                handleLoopMarker(marker, state);
            } else if (element.isJsonObject()) {
                executSingleAction(element.getAsJsonObject(), level, pos, entity, isCustomScript, triggerItemId,
                    droppedItemId, iterationOrigin);
            }
        }
    }

    private static void handleLoopMarker(ScriptLoopControl.Marker marker, ScriptLoopControl.State state) {
        if ("start".equals(marker.event())) {
            state.push(ScriptLoopControl.Kind.FOR, marker.loopId());
        } else if ("end".equals(marker.event())) {
            ScriptLoopControl.Frame frame = state.find(marker.loopId());
            state.pop(frame);
        }
    }

    private static int handleLoopSignal(JsonArray actions, int currentIndex, ScriptLoopControl.State state) {
        ScriptLoopControl.Signal signal = state.signal();
        if (signal == null) return -1;

        ScriptLoopControl.Frame frame = state.find(signal.loopId());
        if (frame == null) {
            state.clearSignal();
            return -1;
        }
        if (frame.ownerDepth() != state.executionDepth() || frame.kind() != ScriptLoopControl.Kind.FOR) return -2;

        String boundary = signal.command() == ScriptLoopControl.Command.BREAK ? "end" : "iteration_end";
        int markerIndex = ScriptLoopControl.findMarker(actions, currentIndex + 1, frame.id(), boundary);
        if (markerIndex < 0) {
            state.consume(frame);
            state.pop(frame);
            return actions.size();
        }

        state.consume(frame);
        if (signal.command() == ScriptLoopControl.Command.BREAK) state.pop(frame);
        return markerIndex + 1;
    }

    static JsonElement selectConditionalActions(JsonObject action, boolean conditionMatches) {
        if (conditionMatches) return action.get("Then");

        if (action.has("Else")) return action.get("Else");
        return action.get("else");
    }

    private static void executSingleAction(JsonObject thenObj, ServerLevel level, BlockPos pos, Entity entity,
                                           boolean isCustomScript, String triggerItemId, String droppedItemId,
                                           Vec3 iterationOrigin) {
        if (executeLoopControl(thenObj)) return;

        JsonObject ifPart = null;
        if (thenObj.has("If") && thenObj.get("If").isJsonObject()) ifPart = thenObj.getAsJsonObject("If");

        if (ifPart != null && thenObj.has("Then")) {
            JsonElement branchActions = selectConditionalActions(thenObj,
                checkNestedCondition(ifPart, level, pos, entity));
            executeActions(branchActions, level, pos, entity, isCustomScript, triggerItemId, droppedItemId,
                iterationOrigin);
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
                        executeActions(caseItem.get("Then"), level, pos, entity, isCustomScript,
                            triggerItemId, droppedItemId, iterationOrigin);
                        break;
                    }
                }
            }
        }
        if (hasPendingLoopControl()) return;

        if (thenObj.has("while")) {
            scheduleWhileLoop(thenObj.get("while"), level, pos, entity, isCustomScript,
                triggerItemId, droppedItemId);
        }

        if (thenObj.has("doWhile")) {
            scheduleDoWhileLoop(thenObj.get("doWhile"), level, pos, entity, isCustomScript,
                triggerItemId, droppedItemId);
        }

        if (isCustomScript) {
            if (thenObj.has("command")) {
                LOGGER.warn("RadLink: Custom scripts cannot execute commands");
                return;
            }
        }

        if (thenObj.has("add") && thenObj.get("add").isJsonObject()) {
            JsonObject addObj = thenObj.getAsJsonObject("add");
            Map<String, Object> vars = ScriptRuntimeServices.loadWorldVariables();

            boolean changed = false;
            for (Map.Entry<String, JsonElement> entry : addObj.entrySet()) {
                String varName = resolveStoredVarName(entry.getKey(), level, pos, entity, vars);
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
                ScriptRuntimeServices.saveWorldVariables(vars);
            }
        }

        if (thenObj.has("replace_inventory_items")) {
            replaceInventoryItems(thenObj.get("replace_inventory_items"), entity);
        }

        boolean energyItemTransaction = thenObj.has("remove_item") && thenObj.has("add_energy");
        if (energyItemTransaction) {
            if (canRemoveDroppedItem(thenObj.get("remove_item"), entity)
                && addEnergy(thenObj.get("add_energy"), level, pos)) {
                removeDroppedItem(thenObj.get("remove_item"), entity);
            }
        } else {
            if (thenObj.has("remove_item")) {
                removeDroppedItem(thenObj.get("remove_item"), entity);
            }

            if (thenObj.has("add_energy")) {
                addEnergy(thenObj.get("add_energy"), level, pos);
            }
        }

        if (thenObj.has("sound") && thenObj.get("sound").isJsonObject()) {
            JsonObject soundObj = thenObj.getAsJsonObject("sound");
            String soundId = soundObj.get("id").getAsString();
            float volume = soundObj.has("volume") ? soundObj.get("volume").getAsFloat() : 1.0f;
            float pitch = soundObj.has("pitch") ? soundObj.get("pitch").getAsFloat() : 1.0f;

            ResourceLocation soundLoc = ResourceLocation.tryParse(soundId);
            SoundEvent soundEvent = soundLoc != null ? BuiltInRegistries.SOUND_EVENT.get(soundLoc) : null;

            if (soundEvent != null && level != null) {
                if (entity != null) {
                    level.playSound(null,entity.getX(),entity.getY(),entity.getZ(),
                                                                           soundEvent,SoundSource.PLAYERS,volume,pitch);
                } else if (pos != null) {
                    level.playSound(null, pos, soundEvent, SoundSource.BLOCKS, volume, pitch);
                }
            }
        }

        if (thenObj.has("stop_sound")) {
            executeStopSound(thenObj.get("stop_sound"), level);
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
            Map<String, Object> vars = ScriptRuntimeServices.loadWorldVariables();
            for (Map.Entry<String, JsonElement> entry : setObj.entrySet()) {
                String varName = resolveStoredVarName(entry.getKey(), level, pos, entity, vars);
                JsonElement valueElement = entry.getValue();
                if (valueElement.isJsonPrimitive() && valueElement.getAsJsonPrimitive().isBoolean()) {
                    vars.put(varName, valueElement.getAsBoolean());
                } else {
                    vars.put(varName, parseValueOrVar(valueElement, level, pos, entity));
                }
            }
            if (!setObj.entrySet().isEmpty()) {
                ScriptRuntimeServices.saveWorldVariables(vars);
            }
        }

        if (thenObj.has("calculate")) {
            try {
                ScriptCalculation.Result calculation = ScriptCalculation.evaluate(
                    thenObj.get("calculate"), expression -> formatTextWithVariables(
                        expression, level, pos, entity, triggerItemId, droppedItemId));
                Map<String, Object> vars = ScriptRuntimeServices.loadWorldVariables();
                String variableName = resolveStoredVarName(calculation.target(), level, pos, entity, vars);
                vars.put(variableName, calculation.value());
                ScriptRuntimeServices.saveWorldVariables(vars);
            } catch (RuntimeException exception) {
                LOGGER.warn("RadLink: calculate action failed: {}", exception.getMessage());
            }
        }

        if (thenObj.has("run")) {
            executeActions(thenObj.get("run"), level, pos, entity, isCustomScript, triggerItemId, droppedItemId,
                iterationOrigin);
            if (hasPendingLoopControl()) return;
        }

        if (thenObj.has("command")) {
            String commandText = thenObj.get("command").getAsString();

            if (entity != null) {
                commandText = commandText.replace("${player}", entity.getName().getString())
                    .replace("$player", entity.getName().getString());
            }

            commandText = formatTextWithVariables(commandText, level, pos, entity, triggerItemId, droppedItemId);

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

        if (thenObj.has("velocity")) {
            executeVelocityAction(thenObj.get("velocity"), level, pos, entity, iterationOrigin, false);
        }

        if (thenObj.has("push")) {
            executeVelocityAction(thenObj.get("push"), level, pos, entity, iterationOrigin, true);
        }

        if (thenObj.has("ignite") && entity != null) {
            JsonElement igniteElement = thenObj.get("ignite");
            JsonElement durationElement = igniteElement != null && igniteElement.isJsonObject()
                ? (igniteElement.getAsJsonObject().has("duration")
                    ? igniteElement.getAsJsonObject().get("duration") : igniteElement.getAsJsonObject().get("seconds"))
                : igniteElement;
            int seconds = durationElement == null ? 5 : (int) parseValueOrVar(durationElement, level, pos, entity);
            if (seconds > 0) entity.setSecondsOnFire(seconds);
        }

        if (thenObj.has("for_each_entity")) {
            executeForEachEntity(thenObj.get("for_each_entity"), level, pos, entity, isCustomScript,
                triggerItemId, droppedItemId);
        }

        if (thenObj.has("for_each_block")) {
            executeForEachBlock(thenObj.get("for_each_block"), level, pos, entity, isCustomScript,
                triggerItemId, droppedItemId);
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

        if (thenObj.has("move") && thenObj.get("move").isJsonObject() && entity instanceof Mob mob) {
            ScriptRuntimeServices.startMobPath(mob, thenObj.getAsJsonObject("move"));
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
                    part -> formatTextWithVariables(part, level, pos, entity, triggerItemId, droppedItemId));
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
            List<SummonDefinition> definitions = parseSummonDefinitions(summonObj);
            if (!definitions.isEmpty() && livingEntity.level() instanceof ServerLevel serverLevel) {
                int count = summonObj.has("count") ? summonObj.get("count").getAsInt() : 1;

                for (SummonDefinition definition : definitions) {
                    for (int i = 0; i < count; i++) {
                        Entity spawned = definition.entityType().create(serverLevel);
                        if (spawned == null) {
                            continue;
                        }

                        CompoundTag spawnNbt = definition.nbt().copy();
                        if (definition.isBaby() != null && !(spawned instanceof AgeableMob)) {
                            spawnNbt.putBoolean("IsBaby", definition.isBaby());
                        }
                        if (!spawnNbt.isEmpty()) {
                            spawned.load(spawnNbt);
                        }
                        if (definition.isBaby() != null && spawned instanceof AgeableMob ageableMob) {
                            ageableMob.setBaby(definition.isBaby());
                        }

                        Vec3 spawnPosition = getSummonPosition(pos, livingEntity);
                        spawned.moveTo(spawnPosition.x, spawnPosition.y, spawnPosition.z,
                            livingEntity.getYRot(), livingEntity.getXRot());
                        serverLevel.addFreshEntity(spawned);
                        if (spawned instanceof Mob mob && summonObj.has("path")) {
                            ScriptRuntimeServices.startMobPath(mob, summonObj);
                        }
                    }
                }
            }
        }

        if (thenObj.has("effect") && entity instanceof LivingEntity livingEntity) {
            JsonObject eff = thenObj.getAsJsonObject("effect");
            String effectId = eff.has("type") ? eff.get("type").getAsString() :
                                                                    (eff.has("id") ? eff.get("id").getAsString() : "");
            ResourceLocation effectLocation = ResourceLocation.tryParse(effectId);
            var effect = effectLocation == null ? null : BuiltInRegistries.MOB_EFFECT.get(effectLocation);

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
            String formattedText = formatTextWithVariables(rawText, level, pos, entity,
                triggerItemId, droppedItemId);
            for (ServerPlayer player : level.players()) player.sendSystemMessage(Component.literal(formattedText));
        }

        if (thenObj.has("grant_privilege") && thenObj.get("grant_privilege").isJsonObject()) {
            JsonObject privObj = thenObj.getAsJsonObject("grant_privilege");
            String privilege = privObj.has("privilege") ? privObj.get("privilege").getAsString() : "";
            String target = privObj.has("target") ? privObj.get("target").getAsString() : "";

            if (!privilege.isEmpty() && !target.isEmpty()) {
                ServerPlayer targetPlayer = findPlayer(level, target);
                if (targetPlayer != null) {
                    ScriptRuntimeServices.grantPrivilege(targetPlayer.getUUID(), privilege);
                    for (ServerPlayer p : level.players()) {
                        p.sendSystemMessage(Component.literal(
                            "[RadLink] player " + targetPlayer.getName().getString()+" privilege granted: "+privilege));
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
                    ScriptRuntimeServices.revokePrivilege(targetPlayer.getUUID(), privilege);
                    for (ServerPlayer p : level.players()) {
                        p.sendSystemMessage(Component.literal(
                            "[RadLink] The player has "+targetPlayer.getName().getString()+" privilege removed: " +privilege));
                    }
                }
            }
        }

    }

    private static void executeStopSound(JsonElement action, ServerLevel level) {
        if (level == null) return;

        JsonElement soundElement = action;
        String sourceName = null;
        if (action != null && action.isJsonObject()) {
            JsonObject soundObject = action.getAsJsonObject();
            soundElement = soundObject.get("id");
            if (soundObject.has("source")) sourceName = soundObject.get("source").getAsString();
        }

        ResourceLocation soundId = null;
        if (soundElement != null && !soundElement.isJsonNull()) {
            if (!soundElement.isJsonPrimitive() || !soundElement.getAsJsonPrimitive().isString()) return;
            soundId = ResourceLocation.tryParse(soundElement.getAsString());
            if (soundId == null) return;
        }

        SoundSource source = null;
        if (sourceName != null && !sourceName.isBlank()) {
            try {
                source = SoundSource.valueOf(sourceName.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                LOGGER.warn("Ignoring stop_sound action with unknown source '{}'.", sourceName);
                return;
            }
        }

        ClientboundStopSoundPacket packet = new ClientboundStopSoundPacket(soundId, source);
        for (ServerPlayer player : level.players()) {
            player.connection.send(packet);
        }
    }

    private static boolean executeLoopControl(JsonObject action) {
        for (String key : action.keySet()) {
            ScriptLoopControl.Command command = key.equalsIgnoreCase("break") ? ScriptLoopControl.Command.BREAK
                : key.equalsIgnoreCase("continue") ? ScriptLoopControl.Command.CONTINUE : null;
            if (command == null) continue;

            JsonElement value = action.get(key);
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()
                || !value.getAsBoolean()) {
                String signature = "invalid-" + command.name().toLowerCase(Locale.ROOT);
                if (invalidLoopControlsLogged.add(signature)) {
                    LOGGER.warn("RadLink {} action requires the value true", command.name().toLowerCase(Locale.ROOT));
                }
                return true;
            }

            ScriptLoopControl.State state = activeLoopControl.get();
            if (state == null || !state.request(command)) {
                String signature = command.name().toLowerCase(Locale.ROOT);
                if (invalidLoopControlsLogged.add(signature)) {
                    LOGGER.warn("RadLink {} action is only valid inside a loop", signature);
                }
            }
            return true;
        }
        return false;
    }

    private static boolean hasPendingLoopControl() {
        ScriptLoopControl.State state = activeLoopControl.get();
        return state != null && state.signal() != null;
    }

    private static void executeVelocityAction(JsonElement action, ServerLevel level, BlockPos pos, Entity entity,
                                              Vec3 iterationOrigin, boolean addImpulse) {
        if (entity == null) return;

        Vec3 velocity = parseVelocityAction(action, level, pos, entity, iterationOrigin);
        if (velocity == null || !VelocityVector.isFinite(velocity)) return;

        Vec3 result = addImpulse ? entity.getDeltaMovement().add(velocity) : velocity;
        if (!VelocityVector.isFinite(result)) return;
        entity.setDeltaMovement(result);
        entity.hasImpulse = true;
    }

    private static Vec3 parseVelocityAction(JsonElement action, ServerLevel level, BlockPos pos, Entity entity,
                                            Vec3 iterationOrigin) {
        if (action == null || action.isJsonNull()) return null;
        if (action.isJsonArray()) {
            return parseVelocityComponents(action.getAsJsonArray(), level, pos, entity);
        }
        if (!action.isJsonObject()) return null;

        JsonObject definition = action.getAsJsonObject();
        if (definition.has("vector")) {
            return parseVelocityAction(definition.get("vector"), level, pos, entity, iterationOrigin);
        }
        if (!definition.has("direction")) {
            if (definition.has("x") && definition.has("y") && definition.has("z")) {
                return new Vec3(parseValueOrVar(definition.get("x"), level, pos, entity),
                    parseValueOrVar(definition.get("y"), level, pos, entity),
                    parseValueOrVar(definition.get("z"), level, pos, entity));
            }
            return null;
        }

        JsonElement directionElement = definition.get("direction");
        if (!directionElement.isJsonPrimitive() || !directionElement.getAsJsonPrimitive().isString()) return null;
        String directionName = directionElement.getAsString().trim().toLowerCase(Locale.ROOT);
        double strength = definition.has("strength")
            ? parseValueOrVar(definition.get("strength"), level, pos, entity) : 1.0;
        if (!Double.isFinite(strength)) return null;

        Vec3 direction = switch (directionName) {
            case "up" -> new Vec3(0, 1, 0);
            case "down" -> new Vec3(0, -1, 0);
            case "north" -> new Vec3(0, 0, -1);
            case "south" -> new Vec3(0, 0, 1);
            case "east" -> new Vec3(1, 0, 0);
            case "west" -> new Vec3(-1, 0, 0);
            case "look_vector", "look" -> entity.getLookAngle();
            case "away_from" -> {
                Vec3 origin = resolveVelocityOrigin(definition.get("origin"), level, pos, entity, iterationOrigin);
                yield origin == null ? null : entity.position().subtract(origin);
            }
            default -> null;
        };
        return direction == null ? null : VelocityVector.scaleDirection(direction, strength);
    }

    private static Vec3 parseVelocityComponents(JsonArray components, ServerLevel level, BlockPos pos, Entity entity) {
        if (components.size() < 3) return null;
        return new Vec3(parseValueOrVar(components.get(0), level, pos, entity),
            parseValueOrVar(components.get(1), level, pos, entity),
            parseValueOrVar(components.get(2), level, pos, entity));
    }

    private static Vec3 resolveVelocityOrigin(JsonElement originElement, ServerLevel level, BlockPos pos,
                                              Entity entity, Vec3 iterationOrigin) {
        if (originElement == null || originElement.isJsonNull()) return null;
        if (originElement.isJsonPrimitive() && originElement.getAsJsonPrimitive().isString()) {
            String originName = originElement.getAsString().trim().toLowerCase(Locale.ROOT);
            if ("loop_center".equals(originName)) return iterationOrigin;
            if ("entity".equals(originName) || "trigger_entity".equals(originName)) {
                return entity == null ? null : entity.position();
            }
            return null;
        }

        Vec3 base = iterationOrigin != null ? iterationOrigin
            : entity != null ? entity.position() : pos != null ? Vec3.atCenterOf(pos) : null;
        if (base == null) return null;

        if (originElement.isJsonArray()) {
            JsonArray coordinates = originElement.getAsJsonArray();
            if (coordinates.size() < 3) return null;
            return new Vec3(parseWorldCoordinate(coordinates.get(0), base.x, level, pos, entity),
                parseWorldCoordinate(coordinates.get(1), base.y, level, pos, entity),
                parseWorldCoordinate(coordinates.get(2), base.z, level, pos, entity));
        }
        if (originElement.isJsonObject()) {
            JsonObject coordinates = originElement.getAsJsonObject();
            if (!coordinates.has("x") || !coordinates.has("y") || !coordinates.has("z")) return null;
            return new Vec3(parseWorldCoordinate(coordinates.get("x"), base.x, level, pos, entity),
                parseWorldCoordinate(coordinates.get("y"), base.y, level, pos, entity),
                parseWorldCoordinate(coordinates.get("z"), base.z, level, pos, entity));
        }
        return null;
    }

    private static double parseWorldCoordinate(JsonElement coordinate, double base, ServerLevel level,
                                               BlockPos pos, Entity entity) {
        if (coordinate.isJsonPrimitive() && coordinate.getAsJsonPrimitive().isString()) {
            String value = coordinate.getAsString().trim();
            if ("~".equals(value)) return base;
            if (value.startsWith("~")) {
                String offset = value.substring(1);
                return base + (offset.isEmpty() ? 0.0
                    : parseValueOrVar(new JsonPrimitive(offset), level, pos, entity));
            }
        }
        return parseValueOrVar(coordinate, level, pos, entity);
    }

    private static void executeForEachEntity(JsonElement action, ServerLevel level, BlockPos pos, Entity source,
                                             boolean isCustomScript, String triggerItemId, String droppedItemId) {
        if (level == null || action == null || !action.isJsonObject()) {
            logInvalidEntityLoop(String.valueOf(action));
            return;
        }

        JsonObject loop = action.getAsJsonObject();
        JsonElement radiusElement = loop.get("radius");
        JsonElement actions = loop.has("actions") ? loop.get("actions") : loop.get("do");
        if (radiusElement == null || actions == null) {
            logInvalidEntityLoop(loop.toString());
            return;
        }

        double radius = parseValueOrVar(radiusElement, level, pos, source);
        if (!EntityRadiusSelector.isValidRadius(radius)) {
            logInvalidEntityLoop(loop.toString());
            return;
        }

        Vec3 center = source != null ? source.position() : pos != null ? Vec3.atCenterOf(pos) : null;
        if (center == null) return;

        AABB bounds = new AABB(center.x - radius, center.y - radius, center.z - radius,
            center.x + radius, center.y + radius, center.z + radius);
        List<Entity> candidates = level.getEntities((Entity) null, bounds, candidate -> candidate != source
            && candidate.isAlive()
            && EntityRadiusSelector.isWithinRadius(center.x, center.y, center.z,
                candidate.getX(), candidate.getY(), candidate.getZ(), radius));
        JsonObject condition = loop.has("if") && loop.get("if").isJsonObject()
            ? loop.getAsJsonObject("if") : null;
        int processed = 0;
        for (Entity target : candidates) {
            if (!target.isAlive()) continue;
            if (condition != null && !checkNestedCondition(condition, level, target.blockPosition(), target)) continue;
            if (processed >= EntityRadiusSelector.MAX_TARGETS) {
                logEntityLoopLimit(loop.toString());
                break;
            }
            processed++;
            ScriptLoopControl.Command command = executeLoopBody(actions, level, target.blockPosition(), target,
                isCustomScript, triggerItemId, droppedItemId, ScriptLoopControl.Kind.FOR_EACH_ENTITY);
            if (command == ScriptLoopControl.Command.BREAK) break;
        }
    }

    private static void logInvalidEntityLoop(String signature) {
        if (invalidEntityLoopsLogged.add("invalid:" + signature)) {
            LOGGER.warn("Ignoring invalid RadLink for_each_entity action: {}", signature);
        }
    }

    private static void logEntityLoopLimit(String signature) {
        if (invalidEntityLoopsLogged.add("limit:" + signature)) {
            LOGGER.warn("RadLink for_each_entity reached its target limit: {}", signature);
        }
    }

    private static void executeForEachBlock(JsonElement action, ServerLevel level, BlockPos pos, Entity source,
                                            boolean isCustomScript, String triggerItemId, String droppedItemId) {
        if (level == null || action == null || !action.isJsonObject()) {
            logInvalidBlockLoop(String.valueOf(action));
            return;
        }

        JsonObject loop = action.getAsJsonObject();
        JsonElement radiusElement = loop.get("radius");
        JsonElement actions = loop.has("actions") ? loop.get("actions") : loop.get("do");
        if (radiusElement == null || actions == null) {
            logInvalidBlockLoop(loop.toString());
            return;
        }

        double radius = parseValueOrVar(radiusElement, level, pos, source);
        if (!BlockRadiusSelector.isValidRadius(radius)) {
            logInvalidBlockLoop(loop.toString());
            return;
        }

        Vec3 center = source != null ? source.position() : pos != null ? Vec3.atCenterOf(pos) : null;
        if (center == null) return;

        int minX = (int) Math.floor(center.x - radius);
        int maxX = (int) Math.floor(center.x + radius);
        int minY = (int) Math.floor(center.y - radius);
        int maxY = (int) Math.floor(center.y + radius);
        int minZ = (int) Math.floor(center.z - radius);
        int maxZ = (int) Math.floor(center.z + radius);
        boolean includeAir = loop.has("include_air") && loop.get("include_air").getAsBoolean();
        JsonObject condition = loop.has("if") && loop.get("if").isJsonObject()
            ? loop.getAsJsonObject("if") : null;
        int processed = 0;

        blockLoop:
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (!BlockRadiusSelector.isWithinRadius(center.x, center.y, center.z,
                        x + 0.5, y + 0.5, z + 0.5, radius)) continue;

                    BlockPos targetPos = new BlockPos(x, y, z);
                    if (!level.isInWorldBounds(targetPos) || !level.hasChunkAt(targetPos)) continue;
                    BlockState state = level.getBlockState(targetPos);
                    if (!includeAir && state.isAir()) continue;
                    if (condition != null && !checkNestedCondition(condition, level, targetPos, source)) continue;
                    if (processed >= BlockRadiusSelector.MAX_BLOCKS) {
                        logBlockLoopLimit(loop.toString());
                        return;
                    }

                    processed++;
                    ScriptLoopControl.Command command = executeLoopBody(actions, level, targetPos, source,
                        isCustomScript, triggerItemId, droppedItemId, ScriptLoopControl.Kind.FOR_EACH_BLOCK);
                    if (command == ScriptLoopControl.Command.BREAK) break blockLoop;
                }
            }
        }
    }

    private static void logInvalidBlockLoop(String signature) {
        if (invalidBlockLoopsLogged.add("invalid:" + signature)) {
            LOGGER.warn("Ignoring invalid RadLink for_each_block action: {}", signature);
        }
    }

    private static void logBlockLoopLimit(String signature) {
        if (invalidBlockLoopsLogged.add("limit:" + signature)) {
            LOGGER.warn("RadLink for_each_block reached its block limit: {}", signature);
        }
    }

    private static void replaceInventoryItems(JsonElement action, Entity entity) {
        if (!(entity instanceof Player player) || !action.isJsonObject()) return;

        JsonObject replacement = action.getAsJsonObject();
        JsonElement selector = replacement.get("item");
        JsonElement replacementId = replacement.get("replace_with");
        if (selector == null || replacementId == null || !replacementId.isJsonPrimitive()
            || !replacementId.getAsJsonPrimitive().isString()) {
            LOGGER.warn("Ignoring replace_inventory_items action without 'item' and string 'replace_with': {}",
                replacement);
            return;
        }

        ResourceLocation itemLocation = parseInventoryItemId(replacementId.getAsString());
        Item replacementItem = itemLocation == null ? null : BuiltInRegistries.ITEM.get(itemLocation);
        if (replacementItem == null || replacementItem == Items.AIR) {
            LOGGER.warn("Ignoring replace_inventory_items action with unknown replacement item: {}", replacementId);
            return;
        }

        var inventory = player.getInventory();
        List<Integer> matchedSlots = new ArrayList<>();
        int matchedCount = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.getItem() != replacementItem
                && matchesInventoryItemSelector(stack, selector)) {
                matchedSlots.add(slot);
                matchedCount += stack.getCount();
            }
        }

        if (matchedCount == 0) return;
        for (int slot : matchedSlots) {
            inventory.setItem(slot, ItemStack.EMPTY);
        }

        ItemStack replacementStack = new ItemStack(replacementItem, matchedCount);
        inventory.add(replacementStack);
    }

    private static void removeDroppedItem(JsonElement action, Entity entity) {
        if (!(entity instanceof ItemEntity itemEntity) || !itemEntity.isAlive() || !action.isJsonObject()) {
            return;
        }

        JsonObject definition = action.getAsJsonObject();
        JsonElement itemSelector = definition.get("item");
        JsonElement amountElement = definition.get("amount");
        int amount = parseItemActionAmount(amountElement, 1);
        if (amount <= 0) {
            return;
        }

        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty() || (itemSelector != null && !matchesItemStackCondition(itemSelector, stack))) {
            return;
        }

        stack.shrink(amount);
        if (stack.isEmpty()) {
            itemEntity.discard();
        } else {
            itemEntity.setItem(stack);
        }
    }

    private static boolean canRemoveDroppedItem(JsonElement action, Entity entity) {
        if (!(entity instanceof ItemEntity itemEntity) || !itemEntity.isAlive() || action == null
            || !action.isJsonObject()) {
            return false;
        }

        JsonObject definition = action.getAsJsonObject();
        int amount = parseItemActionAmount(definition.get("amount"), 1);
        ItemStack stack = itemEntity.getItem();
        JsonElement itemSelector = definition.get("item");
        return amount > 0 && !stack.isEmpty()
            && (itemSelector == null || matchesItemStackCondition(itemSelector, stack));
    }

    private static boolean addEnergy(JsonElement action, ServerLevel level, BlockPos pos) {
        if (!action.isJsonObject() || level == null || pos == null) {
            return false;
        }

        JsonObject definition = action.getAsJsonObject();
        int amount = parseItemActionAmount(definition.get("amount"), -1);
        JsonElement coordinatesElement = definition.get("coordinates");
        JsonElement blockSelector = definition.get("block");
        if (amount <= 0 || (coordinatesElement != null && (!coordinatesElement.isJsonArray()
            || coordinatesElement.getAsJsonArray().size() < 3))) {
            return false;
        }

        BlockPos targetPos = coordinatesElement == null ? pos
            : parseCustomCoords(coordinatesElement.getAsJsonArray(), pos);
        if (blockSelector != null) {
            BlockState targetState = level.getBlockState(targetPos);
            String targetBlockId = BuiltInRegistries.BLOCK.getKey(targetState.getBlock()).toString();
            if (!matchesResourceSelector(blockSelector, targetBlockId)) {
                return false;
            }
        }

        return ScriptRuntimeServices.addEnergy(level, targetPos, amount);
    }

    private static int parseItemActionAmount(JsonElement amountElement, int defaultAmount) {
        if (amountElement == null) {
            return defaultAmount;
        }

        if (!amountElement.isJsonPrimitive() || !amountElement.getAsJsonPrimitive().isNumber()) {
            return -1;
        }
        double amount = amountElement.getAsDouble();
        if (!Double.isFinite(amount) || amount < 1 || amount > Integer.MAX_VALUE || amount != Math.floor(amount)) {
            return -1;
        }
        return (int) amount;
    }

    private static boolean matchesInventoryItemSelector(ItemStack stack, JsonElement selector) {
        if (selector.isJsonArray()) {
            for (JsonElement element : selector.getAsJsonArray()) {
                if (matchesInventoryItemSelector(stack, element)) return true;
            }
            return false;
        }

        if (selector.isJsonObject()) {
            JsonObject object = selector.getAsJsonObject();
            if (object.has("item")) return matchesInventoryItemSelector(stack, object.get("item"));
            if (object.has("tag") && object.get("tag").isJsonPrimitive()
                && object.getAsJsonPrimitive("tag").isString()) {
                String rawTag = object.get("tag").getAsString();
                ResourceLocation tagLocation = parseInventoryItemId(rawTag.startsWith("#")
                    ? rawTag.substring(1) : rawTag);
                return tagLocation != null && stack.is(TagKey.create(Registries.ITEM, tagLocation));
            }
            return false;
        }

        if (!selector.isJsonPrimitive() || !selector.getAsJsonPrimitive().isString()) return false;
        String rawId = selector.getAsString();
        if (rawId.startsWith("#")) {
            ResourceLocation tagLocation = parseInventoryItemId(rawId.substring(1));
            return tagLocation != null && stack.is(TagKey.create(Registries.ITEM, tagLocation));
        }

        ResourceLocation itemLocation = parseInventoryItemId(rawId);
        Item item = itemLocation == null ? null : BuiltInRegistries.ITEM.get(itemLocation);
        return item != null && item != Items.AIR && stack.is(item);
    }

    private static ResourceLocation parseInventoryItemId(String rawId) {
        if (rawId == null || rawId.isBlank()) return null;
        return ResourceLocation.tryParse(rawId.contains(":") ? rawId : "minecraft:" + rawId);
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
        final UUID entityUUID = entity.getUUID();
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

        if (shouldReturn) ScriptRuntimeServices.scheduleReturn(entityUUID, backDimension, backX, backY, backZ,
            backYaw, backPitch, returnDelayTicks);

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

        Map<String, Object> vars = ScriptRuntimeServices.loadWorldVariables();
        long lastDay = parseLong(vars.get("global_last_day"), -1L);

        if (lastDay == -1L) {
            vars.put("global_last_day", (double) currentDay);
            ScriptRuntimeServices.saveWorldVariables(vars);
            isNewDayThisTick = false;
            return false;
        }

        if (currentDay > lastDay) {
            vars.put("global_last_day", (double) currentDay);
            ScriptRuntimeServices.saveWorldVariables(vars);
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
        if (varCheck.has("energy") && !matchesEnergyCondition(varCheck.get("energy"), varCheck, level, pos,
            entity, null)) {
            return false;
        }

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

            if (entElem.isJsonObject()) {
                JsonObject entObj = entElem.getAsJsonObject();
                if (entObj.has("on")) {
                    boolean matchesCoordinates = entObj.has("relCoordinates")
                        ? hasEntityAtRelativeCoordinates(level, pos, entObj, entity)
                        : hasMobStandingOnBlock(level, pos, entObj);
                    if (!isCoordinatesReference(entObj.get("on")) || !matchesCoordinates) {
                        return false;
                    }
                } else {
                    String actualEntityFull = entity != null
                        ? EntityType.getKey(entity.getType()).toString()
                        : "";
                    if (entObj.has("==")
                        && !matchesResourceSelector(entObj.get("=="), actualEntityFull)) {
                        return false;
                    }
                    if (entObj.has("!=")
                        && matchesResourceSelector(entObj.get("!="), actualEntityFull)) {
                        return false;
                    }
                }
            }
        }

        if (!hasProjectileHitCondition && varCheck.has("block")) {
            JsonElement blockElem = varCheck.get("block");

            if (blockElem.isJsonObject()) {
                JsonObject blockCheck = blockElem.getAsJsonObject();
                BlockPos targetPos = pos != null ? pos : entity != null ? entity.blockPosition() : null;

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
                Map<String, Object> vars = ScriptRuntimeServices.loadWorldVariables();
                String varName = cleanVarName(resolveStoredVarName(blockElem.getAsString(), level, pos, entity, vars));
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
                    JsonElement comparison = entry.getValue();
                    double currentValue;
                    String queryName = cleanVarName(entry.getKey());
                    if (isBlockEnergyPlaceholder(queryName)) {
                        BlockEnergyValues energyValues = resolveBlockEnergyValues(varCheck, level, pos, entity);
                        if (energyValues == null) {
                            return false;
                        }
                        currentValue = getBlockEnergyValue(queryName, energyValues);
                        comparison = resolveBlockEnergyPlaceholders(comparison, energyValues);
                    } else {
                        Map<String, Object> vars = ScriptRuntimeServices.loadWorldVariables();
                        String varName = cleanVarName(resolveStoredVarName(entry.getKey(), level, pos, entity, vars));
                        currentValue = parseDouble(vars.getOrDefault(varName, 0.0));
                    }

                    if (!evalComparison(currentValue, comparison, level, pos, entity)) {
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
                key.equalsIgnoreCase("calc") ||
                key.equalsIgnoreCase("any") || key.equalsIgnoreCase("var") || key.equalsIgnoreCase("energy")
                || key.equals(">") || key.equals(">=") || key.equals("<") || key.equals("<=")
                || key.equals("==") || key.equals("!=")) continue;

            Map<String, Object> vars = ScriptRuntimeServices.loadWorldVariables();
            String varName = cleanVarName(resolveStoredVarName(key, level, pos, entity, vars));
            double currentValue = parseDouble(vars.getOrDefault(varName, 0.0));

            if (!evalComparison(currentValue, entry.getValue(), level, pos, entity)) return false;
        }

        String rawVar = null;
        if (varCheck.has("var")) rawVar = varCheck.get("var").getAsString();

        if (rawVar != null) {
            Map<String, Object> vars = ScriptRuntimeServices.loadWorldVariables();
            String varName = cleanVarName(resolveStoredVarName(rawVar, level, pos, entity, vars));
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

    private static BlockEnergyValues resolveBlockEnergyValues(JsonObject condition, ServerLevel level, BlockPos pos,
                                                               Entity entity) {
        if (level == null) {
            return null;
        }

        BlockPos targetPos = pos != null ? pos : entity != null ? entity.blockPosition() : null;
        JsonElement blockElement = condition.get("block");
        if (targetPos != null && blockElement != null && blockElement.isJsonObject()) {
            JsonObject blockCondition = blockElement.getAsJsonObject();
            JsonElement coordinates = blockCondition.has("coordinates_1")
                ? blockCondition.get("coordinates_1") : blockCondition.get("coordinates");
            if (coordinates != null && coordinates.isJsonArray()) {
                targetPos = parseCustomCoords(coordinates.getAsJsonArray(), targetPos);
            }
        }
        if (targetPos == null) {
            return null;
        }

        ScriptRuntimeServices.EnergySnapshot energy = ScriptRuntimeServices.blockEnergy(level, targetPos);
        return energy == null ? null : new BlockEnergyValues(energy.stored(), energy.capacity());
    }

    private static boolean matchesEnergyCondition(JsonElement condition, JsonObject fullCondition,
                                                  ServerLevel level, BlockPos pos, Entity entity,
                                                  ItemStack eventItem) {
        EnergyValues values = resolveEnergyValues(condition, fullCondition, level, pos, entity, eventItem);
        if (values == null) return false;
        if (condition.isJsonPrimitive() && condition.getAsJsonPrimitive().isNumber()) {
            return evalComparison(values.currentEnergy(), condition, level, pos, entity);
        }
        if (!condition.isJsonObject()) return false;

        JsonObject energyCondition = condition.getAsJsonObject();
        boolean hasFilter = false;
        if (hasComparisonOperator(energyCondition)) {
            hasFilter = true;
            if (!evalComparison(values.currentEnergy(), energyCondition, level, pos, entity)) return false;
        }

        for (String key : List.of("current", "stored", "amount", "current_energy")) {
            if (energyCondition.has(key)) {
                hasFilter = true;
                if (!evalComparison(values.currentEnergy(), energyCondition.get(key), level, pos, entity)) {
                    return false;
                }
            }
        }
        for (String key : List.of("capacity", "energy_capacity")) {
            if (energyCondition.has(key)) {
                hasFilter = true;
                if (!evalComparison(values.capacity(), energyCondition.get(key), level, pos, entity)) return false;
            }
        }
        if (energyCondition.has("percent")) {
            hasFilter = true;
            double percent = values.capacity() <= 0 ? 0.0
                : values.currentEnergy() * 100.0 / values.capacity();
            if (!evalComparison(percent, energyCondition.get("percent"), level, pos, entity)) return false;
        }
        if (energyCondition.has("type")) {
            hasFilter = true;
            if (!energyCondition.get("type").getAsString().equalsIgnoreCase(values.type())) return false;
        }
        return hasFilter;
    }

    private static boolean hasComparisonOperator(JsonObject object) {
        return object.has(">") || object.has(">=") || object.has("<") || object.has("<=")
            || object.has("==") || object.has("!=");
    }

    private static EnergyValues resolveEnergyValues(JsonElement condition, JsonObject fullCondition,
                                                    ServerLevel level, BlockPos pos, Entity entity,
                                                    ItemStack eventItem) {
        JsonObject options = condition != null && condition.isJsonObject() ? condition.getAsJsonObject() : new JsonObject();
        String source = options.has("source") ? options.get("source").getAsString() : "";
        if ("item".equalsIgnoreCase(source)) {
            return resolveItemEnergyValues(resolveEnergyItem(options, entity, eventItem));
        }
        if ("block".equalsIgnoreCase(source)) {
            return resolveConditionBlockEnergyValues(fullCondition, level, pos, entity);
        }
        if (!source.isEmpty()) return null;

        EnergyValues itemValues = resolveItemEnergyValues(resolveEnergyItem(options, entity, eventItem));
        return itemValues != null ? itemValues : resolveConditionBlockEnergyValues(fullCondition, level, pos, entity);
    }

    private static ItemStack resolveEnergyItem(JsonObject options, Entity entity, ItemStack eventItem) {
        if (eventItem != null && !eventItem.isEmpty()) return eventItem;
        if (!(entity instanceof LivingEntity living)) return null;
        String hand = options.has("hand") ? options.get("hand").getAsString() : "main";
        return "off".equalsIgnoreCase(hand) || "offhand".equalsIgnoreCase(hand)
            ? living.getOffhandItem() : living.getMainHandItem();
    }

    private static EnergyValues resolveItemEnergyValues(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        ScriptRuntimeServices.EnergySnapshot energy = ScriptRuntimeServices.itemEnergy(stack);
        return energy == null ? null : new EnergyValues(energy.stored(), energy.capacity(), energy.type());
    }

    private static EnergyValues resolveConditionBlockEnergyValues(JsonObject condition, ServerLevel level,
                                                                  BlockPos pos, Entity entity) {
        if (level == null) return null;
        BlockPos targetPos = pos != null ? pos : entity != null ? entity.blockPosition() : null;
        JsonElement blockElement = condition.get("block");
        if (targetPos != null && blockElement != null && blockElement.isJsonObject()) {
            JsonObject blockCondition = blockElement.getAsJsonObject();
            JsonElement coordinates = blockCondition.has("coordinates_1")
                ? blockCondition.get("coordinates_1") : blockCondition.get("coordinates");
            if (coordinates != null && coordinates.isJsonArray()) {
                targetPos = parseCustomCoords(coordinates.getAsJsonArray(), targetPos);
            }
        }
        if (targetPos == null || !level.hasChunkAt(targetPos)) return null;

        ScriptRuntimeServices.EnergySnapshot energy = ScriptRuntimeServices.blockEnergy(level, targetPos);
        return energy == null ? null : new EnergyValues(energy.stored(), energy.capacity(), energy.type());
    }

    private static boolean isBlockEnergyPlaceholder(String name) {
        String normalized = cleanVarName(name);
        return "block.current_energy".equalsIgnoreCase(normalized)
            || "block.energy_capacity".equalsIgnoreCase(normalized);
    }

    private static double getBlockEnergyValue(String name, BlockEnergyValues values) {
        return "block.current_energy".equalsIgnoreCase(cleanVarName(name))
            ? values.currentEnergy() : values.capacity();
    }

    private static JsonElement resolveBlockEnergyPlaceholders(JsonElement element, BlockEnergyValues values) {
        if (element == null || element.isJsonNull()) {
            return element;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String name = cleanVarName(element.getAsString());
            if (isBlockEnergyPlaceholder(name)) {
                return new JsonPrimitive(getBlockEnergyValue(name, values));
            }
            return element.deepCopy();
        }
        if (element.isJsonObject()) {
            JsonObject resolved = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                resolved.add(entry.getKey(), resolveBlockEnergyPlaceholders(entry.getValue(), values));
            }
            return resolved;
        }
        if (element.isJsonArray()) {
            JsonArray resolved = new JsonArray();
            for (JsonElement value : element.getAsJsonArray()) {
                resolved.add(resolveBlockEnergyPlaceholders(value, values));
            }
            return resolved;
        }
        return element.deepCopy();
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
        String varName = VariableKeyResolver.normalize(rawVar);

        if (VariableKeyResolver.isExplicitlyShared(rawVar)) return varName;
        if (entity != null) return varName + "_" + entity.getUUID().toString();

        if (level != null && pos != null) {
            return varName+"_"+level.dimension().location().getPath()+"_"+pos.getX()+"_"+pos.getY() + "_" + pos.getZ();
        }

        return varName;
    }

    private static String resolveStoredVarName(String rawVar, Level level, BlockPos pos, Entity entity,
                                               Map<String, Object> vars) {
        String scopedName = resolveVarName(rawVar, level, pos, entity);
        return VariableKeyResolver.resolve(rawVar, scopedName, vars.keySet());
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
        return MathExpression.evaluate(expression);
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
}