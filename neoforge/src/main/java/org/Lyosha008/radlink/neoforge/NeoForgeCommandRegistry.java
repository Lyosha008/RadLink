package org.Lyosha008.radlink.neoforge;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.Lyosha008.radlink.RadlinkConfigValidator;

import java.nio.file.Path;
import java.util.List;

final class NeoForgeCommandRegistry {
    private NeoForgeCommandRegistry() {
    }

    static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("radlink")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("reload").executes(context -> reload(context.getSource().getServer(),
                context.getSource())))
            .then(Commands.literal("validate").executes(context -> validate(context.getSource().getServer(),
                context.getSource())))
            .then(Commands.literal("getDimension")
                .then(Commands.argument("player", EntityArgument.player())
                    .executes(context -> {
                        ServerPlayer player = EntityArgument.getPlayer(context, "player");
                        context.getSource().sendSuccess(() -> Component.literal("[RadLink] "
                            + player.getName().getString() + " is in dimension "
                            + player.level().dimension().location()), false);
                        return 1;
                    }))));
        registerPrivilegeCommands(event);
    }

    private static void registerPrivilegeCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("radlink")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("privilege")
                .then(Commands.literal("grant")
                    .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("privilege", StringArgumentType.greedyString())
                            .executes(context -> {
                                ServerPlayer player = EntityArgument.getPlayer(context, "player");
                                String privilege = StringArgumentType.getString(context, "privilege");
                                NeoForgePrivilegeHandler.grantPrivilege(player.getUUID(), privilege);
                                context.getSource().sendSuccess(() -> Component.literal("[RadLink] player "
                                    + player.getName().getString() + " privilege granted: " + privilege), true);
                                return 1;
                            }))))
                .then(Commands.literal("revoke")
                    .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("privilege", StringArgumentType.greedyString())
                            .executes(context -> {
                                ServerPlayer player = EntityArgument.getPlayer(context, "player");
                                String privilege = StringArgumentType.getString(context, "privilege");
                                NeoForgePrivilegeHandler.revokePrivilege(player.getUUID(), privilege);
                                context.getSource().sendSuccess(() -> Component.literal("[RadLink] The player has "
                                    + player.getName().getString() + " privilege removed: " + privilege), true);
                                return 1;
                            }))))
                .then(Commands.literal("list")
                    .then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> {
                            ServerPlayer player = EntityArgument.getPlayer(context, "player");
                            var privileges = NeoForgePrivilegeHandler.getPrivileges(player.getUUID());
                            String list = privileges.isEmpty() ? "no privileges" : String.join(", ", privileges);
                            context.getSource().sendSuccess(() -> Component.literal("[RadLink] Player privileges "
                                + player.getName().getString() + ": " + list), true);
                            return 1;
                        })))
                .then(Commands.literal("clear")
                    .then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> {
                            ServerPlayer player = EntityArgument.getPlayer(context, "player");
                            NeoForgePrivilegeHandler.clearPrivileges(player.getUUID());
                            context.getSource().sendSuccess(() -> Component.literal("[RadLink] Cleared privileges for "
                                + player.getName().getString()), true);
                            return 1;
                        })))));
    }

    private static int reload(MinecraftServer server, CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("[RadLink] Reloading server data and resources..."), true);
        server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((unused, failure) ->
            server.execute(() -> {
                if (failure == null) {
                    source.sendSuccess(() -> Component.literal("[RadLink] Reload complete."), true);
                } else {
                    source.sendFailure(Component.literal("[RadLink] Reload failed: " + failure.getMessage()));
                }
            }));
        return 1;
    }

    private static int validate(MinecraftServer server, CommandSourceStack source) {
        Path contentDirectory = server.getWorldPath(LevelResource.ROOT).resolve("radlink");
        List<RadlinkConfigValidator.ValidationError> errors = RadlinkConfigValidator.validate(contentDirectory);
        if (errors.isEmpty()) {
            source.sendSuccess(() -> Component.literal("[RadLink] Configuration validation passed."), false);
            return 1;
        }
        source.sendFailure(Component.literal("[RadLink] Found " + errors.size() + " configuration error(s):"));
        errors.stream().limit(50).forEach(error -> source.sendFailure(Component.literal(error.format())));
        if (errors.size() > 50) {
            source.sendFailure(Component.literal("[RadLink] " + (errors.size() - 50)
                + " additional error(s) omitted."));
        }
        return 0;
    }
}
