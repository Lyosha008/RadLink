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
                            () -> Component.literal("[RadLink] Перезагружаются наборы данных сервера..."),
                            true
                        );
                        server.reloadResources(server.getPackRepository().getSelectedIds())
                            .whenComplete((result, error) -> server.execute(() -> {
                                if (error != null) {
                                    source.sendFailure(Component.literal(
                                        "[RadLink] Не удалось перезагрузить ресурсы сервера: "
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
                                        "[RadLink] Наборы данных сервера обновлены: перезагружены текстуры, модели, "
                                            + "звуки, JSON-команды, кэши скриптов и креатив-таб клиентов. "
                                            + "Новые блоки, предметы и мобы требуют перезапуска Minecraft."
                                    ),
                                    true
                                );
                            }));
                        return 1;
                    })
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
                                        () -> Component.literal("[RadLink] Игроку " + target.getName().getString() +
                                                                               " выдана привилегия: " + privilege), true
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
                                        () -> Component.literal("[RadLink] У игрока " + target.getName().getString() +
                                                                                 " снята привилегия: " + privilege),true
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
                                String privList = privs.isEmpty() ? "нет привилегий" : String.join(", ", privs);
                                context.getSource().sendSuccess(
                                    () -> Component.literal("[RadLink] Привилегии игрока " +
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
                                // Remove stealth and hidden effects
                                applyStealthTeam(context.getSource().getServer(), target, false);
                                applyHiddenScoreboard(context.getSource().getServer(), target, false);
                                context.getSource().sendSuccess(
                                    () -> Component.literal("[RadLink] Все привилегии игрока " +
                                                                           target.getName().getString() + " сняты"), true
                                );
                                return 1;
                            })
                        )
                    )
                )
        );
    }

    /**
     * Applies or removes the stealth team for a player to hide join/quit messages.
     */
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

    /**
     * Hides a player from the tab list using a collapsed scoreboard objective.
     * Minecraft's scoreboard collapse feature hides players with a score on the objective from the tab.
     */
    static void applyHiddenScoreboard(MinecraftServer server, ServerPlayer player, boolean hide) {
        if (server == null) return;
        String objectiveName = "radlink_hidden";
        if (hide) {
            // Create a hidden scoreboard objective if it doesn't exist
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/scoreboard objectives add " + objectiveName + " dummy"
            );
            // Set the objective to collapse (hide) in tab list
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/scoreboard objectives modify " + objectiveName + " display list hidden"
            );
            // Set the player's score to 1 to hide them
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "/scoreboard players set " + player.getName().getString() + " " + objectiveName + " 1"
            );
        } else {
            // Remove the player's score to make them visible again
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