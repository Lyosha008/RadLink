package org.Lyosha008.radlink.neoforge;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.Lyosha008.radlink.ScriptEngine;
import org.Lyosha008.radlink.TextJoiner;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class NeoForgeCustomCommandLoader extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new Gson();
    private static final Map<String, JsonObject> LOADED_COMMANDS = new ConcurrentHashMap<>();
    private final CommandDispatcher<CommandSourceStack> dispatcher;

    private NeoForgeCustomCommandLoader(CommandDispatcher<CommandSourceStack> dispatcher) {
        super(GSON, "commands");
        this.dispatcher = dispatcher;
    }

    static void onAddReloadListener(AddReloadListenerEvent event) {
        ReloadableServerResources resources = event.getServerResources();
        event.addListener(new NeoForgeCustomCommandLoader(resources.getCommands().getDispatcher()));
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objectMap, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        LOADED_COMMANDS.clear();
        objectMap.forEach((location, json) -> {
            if (json.isJsonObject()) {
                LOADED_COMMANDS.put(location.getPath(), json.getAsJsonObject());
            }
        });
        registerCustomCommands(dispatcher);
    }

    private static void registerCustomCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        LOADED_COMMANDS.forEach((commandName, json) -> {
            int permissionLevel = json.has("permission_level") ? json.get("permission_level").getAsInt() : 0;
            var command = Commands.literal(commandName)
                .requires(source -> source.hasPermission(permissionLevel))
                .executes(context -> execute(json, context.getSource(), context.getSource().getEntity()));

            if (json.has("arguments") && json.get("arguments").isJsonArray()) {
                for (JsonElement argumentElement : json.getAsJsonArray("arguments")) {
                    if (!argumentElement.isJsonObject()) continue;
                    JsonObject argument = argumentElement.getAsJsonObject();
                    if (!argument.has("name") || !argument.has("type")
                        || !"player".equalsIgnoreCase(argument.get("type").getAsString())) continue;

                    String argumentName = argument.get("name").getAsString();
                    command.then(Commands.argument(argumentName, EntityArgument.player())
                        .executes(context -> execute(json, context.getSource(),
                            EntityArgument.getPlayer(context, argumentName))));
                    break;
                }
            }
            dispatcher.register(command);
        });
    }

    private static int execute(JsonObject command, CommandSourceStack source, Entity entity) {
        if (!command.has("actions")) return 1;
        JsonElement actions = command.get("actions");
        if (actions.isJsonArray()) {
            for (JsonElement action : actions.getAsJsonArray()) executeAction(action, source, entity);
        } else {
            executeAction(actions, source, entity);
        }
        return 1;
    }

    private static void executeAction(JsonElement action, CommandSourceStack source, Entity entity) {
        if (action.isJsonObject()) {
            JsonObject actionObject = action.getAsJsonObject();
            if (actionObject.has("type") && "chat_message".equalsIgnoreCase(actionObject.get("type").getAsString())
                && actionObject.has("say")) {
                String message = TextJoiner.join(actionObject.get("say"), part -> ScriptEngine.formatTextWithVariables(
                    part, source.getLevel(), BlockPos.containing(source.getPosition()), entity));
                source.sendSuccess(() -> Component.literal(message), false);
                return;
            }
        }
        ScriptEngine.executeActions(action, source.getLevel(), BlockPos.containing(source.getPosition()), entity);
    }
}
