package org.Lyosha008.radlink;

import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;

public final class ForgeConnectionAccess {
    private ForgeConnectionAccess() {}

    public static Connection get(ServerPlayer player) {
        return player.connection.getConnection();
    }
}