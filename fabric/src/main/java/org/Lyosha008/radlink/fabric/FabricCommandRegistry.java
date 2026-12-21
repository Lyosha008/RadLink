package org.Lyosha008.radlink.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.Lyosha008.radlink.RadlinkConfigValidator;
import org.Lyosha008.radlink.ScriptEngine;
import org.Lyosha008.radlink.ScriptRuntimeServices;
import org.Lyosha008.radlink.TextJoiner;
import org.Lyosha008.radlink.fabric.config.FabricContentConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class FabricCommandRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/FabricCommands");
    private static final Pattern COMMAND_NAME = Pattern.compile("[a-z0-9_]{1,64}");

    private FabricCommandRegistry() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            registerRadlink(dispatcher);
            registerCustomCommands(dispatcher, FabricContentConfig.getConfiguredContentDirectory());
        });
    }

    private static void registerRadlink(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("radlink")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("reload").executes(context -> reload(context.getSource())))
            .then(Commands.literal("validate").executes(context -> validate(context.getSource())))
            .then(Commands.literal("getDimension")
                .then(Commands.argument("player", EntityArgument.player())
                    .executes(context -> {
                        ServerPlayer target = EntityArgument.getPlayer(context, "player");
                        String dimension = target.level().dimension().location().toString();
                        context.getSource().sendSuccess(() -> Component.literal("[RadLink] "
                            + target.getName().getString() + " is in dimension " + dimension), false);
                        return 1;
                    })))
            .then(Commands.literal("privilege")
                .then(Commands.literal("grant")
                    .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("privilege", StringArgumentType.greedyString())
                            .executes(context -> updatePrivilege(context.getSource(),
                                EntityArgument.getPlayer(context, "player"),
                                StringArgumentType.getString(context, "privilege"), true)))))
                .then(Commands.literal("revoke")
                    .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("privilege", StringArgumentType.greedyString())
                            .executes(context -> updatePrivilege(context.getSource(),
                                EntityArgument.getPlayer(context, "player"),
                                StringArgumentType.getString(context, "privilege"), false)))))
                .then(Commands.literal("list")
                    .then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> listPrivileges(context.getSource(),
                            EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("clear")
                    .then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> clearPrivileges(context.getSource(),
                            EntityArgument.getPlayer(context, "player")))))));
    }

    private static int reload(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        source.sendSuccess(() -> Component.literal("[RadLink] Reloading server data and resources..."), true);
        FabricContentPacks.reloadServerDataPack(server).whenComplete((unused, failure) -> server.execute(() -> {
            if (failure != null) {
                LOGGER.error("Fabric RadLink reload failed.", failure);
                source.sendFailure(Component.literal("[RadLink] Reload failed: " + failure.getMessage()));
                return;
            }
            ScriptEngine.resetCaches();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                FabricScriptNetworking.sendClientReload(player);
            }
            source.sendSuccess(() -> Component.literal("[RadLink] Data, scripts, commands and client resources "
                + "reloaded. New registered items, blocks and mobs still require a game restart."), true);
        }));
        return 1;
    }

    private static int validate(CommandSourceStack source) {
        Path root = FabricContentConfig.getConfiguredContentDirectory();
        if (root == null) {
            source.sendFailure(Component.literal("[RadLink] No Fabric content directory is configured."));
            return 0;
        }
        List<RadlinkConfigValidator.ValidationError> errors = RadlinkConfigValidator.validate(root);
        if (errors.isEmpty()) {
            source.sendSuccess(() -> Component.literal("[RadLink] Config validation passed; no errors found."), false);
            return 1;
        }
        source.sendFailure(Component.literal("[RadLink] Found " + errors.size() + " configuration error(s):"));
        int shown = Math.min(errors.size(), 50);
        for (int index = 0; index < shown; index++) {
            source.sendFailure(Component.literal("[RadLink] " + errors.get(index).format()));
        }
        if (errors.size() > shown) {
            source.sendFailure(Component.literal("[RadLink] " + (errors.size() - shown) + " more error(s) not shown."));
        }
        return 0;
    }

    private static int updatePrivilege(CommandSourceStack source, ServerPlayer player, String privilege, boolean grant) {
        if (grant) ScriptRuntimeServices.grantPrivilege(player.getUUID(), privilege);
        else ScriptRuntimeServices.revokePrivilege(player.getUUID(), privilege);
        String verb = grant ? "granted to " : "revoked from ";
        source.sendSuccess(() -> Component.literal("[RadLink] Privilege " + privilege + " " + verb
            + player.getName().getString() + "."), true);
        return 1;
    }

    private static int listPrivileges(CommandSourceStack source, ServerPlayer player) {
        Map<String, Object> privileges = readPlayerPrivileges(player.getUUID());
        String text = privileges.isEmpty() ? "no privileges" : String.join(", ", privileges.keySet());
        source.sendSuccess(() -> Component.literal("[RadLink] Privileges for "
            + player.getName().getString() + ": " + text), false);
        return 1;
    }

    private static int clearPrivileges(CommandSourceStack source, ServerPlayer player) {
        for (String privilege : readPlayerPrivileges(player.getUUID()).keySet()) {
            ScriptRuntimeServices.revokePrivilege(player.getUUID(), privilege);
        }
        source.sendSuccess(() -> Component.literal("[RadLink] Cleared privileges for "
            + player.getName().getString() + "."), true);
        return 1;
    }

    private static Map<String, Object> readPlayerPrivileges(UUID playerId) {
        Object raw = ScriptRuntimeServices.loadWorldVariables().get("player_privileges");
        if (!(raw instanceof Map<?, ?> allPlayers)) return Map.of();
        Object playerEntry = allPlayers.get(playerId.toString());
        if (!(playerEntry instanceof List<?> values)) return Map.of();
        Map<String, Object> result = new LinkedHashMap<>();
        for (Object value : values) result.put(String.valueOf(value), Boolean.TRUE);
        return result;
    }

    private static void registerCustomCommands(CommandDispatcher<CommandSourceStack> dispatcher, Path contentRoot) {
        if (contentRoot == null) return;
        Path dataDirectory = contentRoot.resolve("data");
        if (Files.isSymbolicLink(dataDirectory) || !Files.isDirectory(dataDirectory, LinkOption.NOFOLLOW_LINKS)) return;
        try (Stream<Path> namespaces = Files.list(dataDirectory)) {
            namespaces.filter(path -> !Files.isSymbolicLink(path)
                && Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)).sorted().forEach(namespace -> {
                Path commandDirectory = namespace.resolve("commands");
                if (Files.isSymbolicLink(commandDirectory)
                    || !Files.isDirectory(commandDirectory, LinkOption.NOFOLLOW_LINKS)) return;
                try (Stream<Path> files = Files.list(commandDirectory)) {
                    files.filter(path -> !Files.isSymbolicLink(path)
                            && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                            && path.getFileName().toString().endsWith(".json"))
                        .sorted().forEach(path -> registerCustomCommand(dispatcher, path));
                } catch (IOException exception) {
                    LOGGER.error("Unable to read Fabric command definitions from {}.", commandDirectory, exception);
                }
            });
        } catch (IOException exception) {
            LOGGER.error("Unable to scan Fabric command definitions in {}.", dataDirectory, exception);
        }
    }

    private static void registerCustomCommand(CommandDispatcher<CommandSourceStack> dispatcher, Path file) {
        String fileName = file.getFileName().toString();
        String commandName = fileName.substring(0, fileName.length() - ".json".length());
        if (!COMMAND_NAME.matcher(commandName).matches() || "radlink".equals(commandName)) {
            LOGGER.warn("Skipping invalid or reserved RadLink command name in {}.", file);
            return;
        }
        try (var reader = Files.newBufferedReader(file)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) {
                LOGGER.warn("Skipping RadLink command {}; expected a JSON object.", file);
                return;
            }
            JsonObject definition = parsed.getAsJsonObject();
            int permission = definition.has("permission_level")
                ? Math.max(0, Math.min(4, definition.get("permission_level").getAsInt())) : 0;
            var command = Commands.literal(commandName)
                .requires(source -> source.hasPermission(permission))
                .executes(context -> executeCustomCommand(definition, context.getSource(),
                    context.getSource().getEntity()));
            String playerArgument = firstPlayerArgument(definition);
            if (playerArgument != null) {
                command.then(Commands.argument(playerArgument, EntityArgument.player())
                    .executes(context -> executeCustomCommand(definition, context.getSource(),
                        EntityArgument.getPlayer(context, playerArgument))));
            }
            dispatcher.register(command);
            LOGGER.info("Loaded Fabric RadLink command '{}' from {}.", commandName, file);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Unable to load Fabric RadLink command from {}.", file, exception);
        }
    }

    private static String firstPlayerArgument(JsonObject definition) {
        if (!definition.has("arguments") || !definition.get("arguments").isJsonArray()) return null;
        for (JsonElement element : definition.getAsJsonArray("arguments")) {
            if (!element.isJsonObject()) continue;
            JsonObject argument = element.getAsJsonObject();
            if (argument.has("name") && argument.has("type")
                && "player".equalsIgnoreCase(argument.get("type").getAsString())) {
                return argument.get("name").getAsString();
            }
        }
        return null;
    }

    private static int executeCustomCommand(JsonObject definition, CommandSourceStack source, Entity entity) {
        if (!definition.has("actions")) return 1;
        JsonElement actions = definition.get("actions");
        if (actions.isJsonArray()) {
            for (JsonElement action : actions.getAsJsonArray()) executeCustomAction(action, source, entity);
        } else {
            executeCustomAction(actions, source, entity);
        }
        return 1;
    }

    private static void executeCustomAction(JsonElement action, CommandSourceStack source, Entity entity) {
        if (action.isJsonObject()) {
            JsonObject object = action.getAsJsonObject();
            if (object.has("type") && "chat_message".equalsIgnoreCase(object.get("type").getAsString())
                && object.has("say")) {
                BlockPos pos = BlockPos.containing(source.getPosition());
                String message = TextJoiner.join(object.get("say"), text -> ScriptEngine.formatTextWithVariables(
                    text, source.getLevel(), pos, entity));
                source.sendSuccess(() -> Component.literal(message), false);
                return;
            }
        }
        ScriptEngine.executeActions(action, source.getLevel(), BlockPos.containing(source.getPosition()), entity);
    }
}