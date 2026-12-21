package org.Lyosha008.radlink;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CustomCommandRegistry {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        dispatcher.register(
            Commands.literal("radlink")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("reload")
                    .executes(context -> {
                        var source = context.getSource();
                        MinecraftServer server = source.getServer();
                        source.sendSuccess(
                            () -> Component.literal("[RadLink] Reloading server datasets..."),
                            true
                        );
                        server.reloadResources(server.getPackRepository().getSelectedIds())
                            .whenComplete((result, error) -> server.execute(() -> {
                                if (error != null) {
                                    source.sendFailure(Component.literal(
                                        "[RadLink] Failed to reload server resources: "
                                            + error.getMessage()
                                    ));
                                    return;
                                }
                                ScriptEngine.resetCaches();
                                PlayerPrivilegeHandler.loadPrivileges();
                                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                                    RadlinkNetwork.sendClientResourceReload(player);
                                }
                                source.sendSuccess(
                                    () -> Component.literal(
                                        "[RadLink] Server datasets have been updated: textures and models have been reloaded, "
                                            + "sounds, JSON commands, script caches, and client creative tabs. "
                                            + "New blocks, items, and mobs require a Minecraft restart.."
                                    ),
                                    true
                                );
                            }));
                        return 1;
                    })
                )
                .then(Commands.literal("validate")
                    .executes(context -> {
                        MinecraftServer server = context.getSource().getServer();
                        var configRoot = server.getWorldPath(LevelResource.ROOT).resolve("radlink");
                        var errors = RadlinkConfigValidator.validate(configRoot);
                        if (errors.isEmpty()) {
                            context.getSource().sendSuccess(
                                () -> Component.literal("[RadLink] Config validation passed; no errors found."),
                                false
                            );
                            return 1;
                        }

                        context.getSource().sendFailure(Component.literal(
                            "[RadLink] Found " + errors.size() + " configuration error(s):"
                        ));
                        int shown = Math.min(errors.size(), 50);
                        for (int index = 0; index < shown; index++) {
                            context.getSource().sendFailure(Component.literal(
                                "[RadLink] " + errors.get(index).format()
                            ));
                        }
                        if (errors.size() > shown) {
                            int remaining = errors.size() - shown;
                            context.getSource().sendFailure(Component.literal(
                                "[RadLink] " + remaining + " more error(s) not shown."
                            ));
                        }
                        return 0;
                    })
                )
                .then(Commands.literal("getDimension")
                    .then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> {
                            ServerPlayer target = EntityArgument.getPlayer(context, "player");
                            String dimensionId = target.level().dimension().location().toString();
                            context.getSource().sendSuccess(
                                () -> Component.literal("[RadLink] " + target.getName().getString()
                                    + " is in dimension " + dimensionId),
                                false
                            );
                            return 1;
                        })
                    )
                )
                .then(Commands.literal("privilege")
                    .then(Commands.literal("grant")
                        .then(Commands.argument("player", EntityArgument.player())
                            .then(Commands.argument("privilege", StringArgumentType.greedyString())
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "player");
                                    String privilege = StringArgumentType.getString(context, "privilege");
                                    PlayerPrivilegeHandler.grantPrivilege(target.getUUID(), privilege);
                                    context.getSource().sendSuccess(
                                        () -> Component.literal("[RadLink] player " + target.getName().getString() +
                                                                               " privilege granted: " + privilege), true
                                    );
                                    if ("stealth".equalsIgnoreCase(privilege)) {
                                        applyStealthTeam(context.getSource().getServer(), target, true);
                                    }
                                    if ("hidden".equalsIgnoreCase(privilege)) {
                                        applyHiddenScoreboard(context.getSource().getServer(), target, true);
                                    }
                                    return 1;
                                })
                            )
                        )
                    )
                    .then(Commands.literal("revoke")
                        .then(Commands.argument("player", EntityArgument.player())
                            .then(Commands.argument("privilege", StringArgumentType.greedyString())
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "player");
                                    String privilege = StringArgumentType.getString(context, "privilege");
                                    PlayerPrivilegeHandler.revokePrivilege(target.getUUID(), privilege);
                                    context.getSource().sendSuccess(
                                        () -> Component.literal("[RadLink] The player has " + target.getName().getString() +
                                                                                 " privilege removed: " + privilege),true
                                    );
                                    if ("stealth".equalsIgnoreCase(privilege)) {
                                        applyStealthTeam(context.getSource().getServer(), target, false);
                                    }
                                    if ("hidden".equalsIgnoreCase(privilege)) {
                                        applyHiddenScoreboard(context.getSource().getServer(), target, false);
                                    }
                                    return 1;
                                })
                            )
                        )
                    )
                    .then(Commands.literal("list")
                        .then(Commands.argument("player", EntityArgument.player())
                            .executes(context -> {
                                ServerPlayer target = EntityArgument.getPlayer(context, "player");
                                var privs = PlayerPrivilegeHandler.getPrivileges(target.getUUID());
                                String privList = privs.isEmpty() ? "no privileges" : String.join(", ", privs);
                                context.getSource().sendSuccess(
                                    () -> Component.literal("[RadLink] Player privileges " +
                                                                   target.getName().getString() + ": " + privList), true
                                );
                                return 1;
                            })
                        )
                    )
                    .then(Commands.literal("clear")
                        .then(Commands.argument("player", EntityArgument.player())
                            .executes(context -> {
                                ServerPlayer target = EntityArgument.getPlayer(context, "player");
                                PlayerPrivilegeHandler.clearPrivileges(target.getUUID());
                                applyStealthTeam(context.getSource().getServer(), target, false);
                                applyHiddenScoreboard(context.getSource().getServer(), target, false);
                                context.getSource().sendSuccess(
                                    () -> Component.literal("[RadLink] All player privileges " +
                                                                           target.getName().getString() + " have been removed"), true
                                );
                                return 1;
                            })
                        )
                    )
                )
        );
    }

    static void applyStealthTeam(MinecraftServer server, ServerPlayer player, boolean add) {
        if (server == null) return;
        String teamName = "radlink_stealth_" + player.getUUID().toString().replace("-", "");
        if (add) {
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/team add " + teamName + " -n " + player.getName().getString()
            );
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/team option " + teamName + " nameTagVisibility never"
            );
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/team option " + teamName + " deathMessageVisibility never"
            );
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/team option " + teamName + " seeFriendlyInvisibles false"
            );
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/team join " + teamName + " " + player.getName().getString()
            );
        } else {
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/team leave " + teamName + " " + player.getName().getString()
            );
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/team remove " + teamName
            );
        }
    }

    static void applyHiddenScoreboard(MinecraftServer server, ServerPlayer player, boolean hide) {
        if (server == null) return;
        String objectiveName = "radlink_hidden";
        if (hide) {
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/scoreboard objectives add " + objectiveName + " dummy"
            );
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/scoreboard objectives modify " + objectiveName + " display list hidden"
            );
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/scoreboard players set " + player.getName().getString() + " " + objectiveName + " 1"
            );
        } else {
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/scoreboard players reset " + player.getName().getString() + " " + objectiveName
            );
        }
    }

    static void registerCustomCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        CustomCommandLoader.LOADED_COMMANDS.forEach((commandName, json) -> {
            int permLevel = json.has("permission_level") ? json.get("permission_level").getAsInt() : 0;
            var command = Commands.literal(commandName)
                .requires(source -> source.hasPermission(permLevel))
                .executes(context -> execute(json, context.getSource(), context.getSource().getEntity()));

            if (json.has("arguments") && json.get("arguments").isJsonArray()) {
                for (JsonElement argumentElement : json.getAsJsonArray("arguments")) {
                    if (!argumentElement.isJsonObject()) {
                        continue;
                    }
                    JsonObject argument = argumentElement.getAsJsonObject();
                    if (!argument.has("name") || !argument.has("type")
                        || !"player".equalsIgnoreCase(argument.get("type").getAsString())) {
                        continue;
                    }

                    String argumentName = argument.get("name").getAsString();
                    command.then(Commands.argument(argumentName, EntityArgument.player())
                        .executes(context -> execute(
                            json,
                            context.getSource(),
                            EntityArgument.getPlayer(context, argumentName)
                        )));
                    break;
                }
            }

            dispatcher.register(command);
        });
    }

    private static int execute(JsonObject command, CommandSourceStack source, Entity entity) {
        if (command.has("actions")) {
            JsonElement actions = command.get("actions");
            if (actions.isJsonArray()) {
                for (JsonElement action : actions.getAsJsonArray()) {
                    executeAction(action, source, entity);
                }
            } else {
                executeAction(actions, source, entity);
            }
        }
        return 1;
    }

    private static void executeAction(JsonElement action, CommandSourceStack source, Entity entity) {
        if (action.isJsonObject()) {
            JsonObject actionObject = action.getAsJsonObject();
            if (actionObject.has("type")
                && "chat_message".equalsIgnoreCase(actionObject.get("type").getAsString())
                && actionObject.has("say")) {
                String message = TextJoiner.join(actionObject.get("say"),
                    part -> ScriptEngine.formatTextWithVariables(
                        part,
                        source.getLevel(),
                        BlockPos.containing(source.getPosition()),
                        entity
                    ));
                source.sendSuccess(() -> Component.literal(message), false);
                return;
            }
        }

        ScriptEngine.executeActions(
            action,
            source.getLevel(),
            BlockPos.containing(source.getPosition()),
            entity
        );
    }
}