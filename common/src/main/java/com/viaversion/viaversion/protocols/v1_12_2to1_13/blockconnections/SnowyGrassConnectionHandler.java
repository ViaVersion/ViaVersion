/*
 * This file is part of ViaVersion - https://github.com/ViaVersion/ViaVersion
 * Copyright (C) 2016-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections.providers.UserBlockData;

public class SnowyGrassConnectionHandler implements ConnectionHandler {
    // Snow itself never changes, but only blocks with a handler or connection profile are definitely stored
    private static final ConnectionHandler SNOW_HANDLER = (user, blockData, position, blockState) -> blockState;
    private final int snowyState;
    private final int bareState;

    private SnowyGrassConnectionHandler(int snowyState, int bareState) {
        this.snowyState = snowyState;
        this.bareState = bareState;
    }

    static void init() {
        final ConnectionData.ConnectorInitAction grassAction = blockData -> {
            blockData.set("snowy", "true");
            int snowyState = blockData.getBlockStateId();
            blockData.set("snowy", "false");
            int bareState = blockData.getBlockStateId();
            ConnectionData.registerConnectionHandler(blockData.getSavedBlockStateId(), new SnowyGrassConnectionHandler(snowyState, bareState));
        };
        ConnectionData.registerInitAction("minecraft:grass_block", grassAction);
        ConnectionData.registerInitAction("minecraft:podzol", grassAction);
        ConnectionData.registerInitAction("minecraft:mycelium", grassAction);

        final ConnectionData.ConnectorInitAction snowAction = blockData -> ConnectionData.registerConnectionHandler(blockData.getSavedBlockStateId(), SNOW_HANDLER);
        ConnectionData.registerInitAction("minecraft:snow", snowAction);
        ConnectionData.registerInitAction("minecraft:snow_block", snowAction);
    }

    @Override
    public int connect(UserConnection user, UserBlockData blockData, BlockPosition position, int blockState) {
        int blockAbove = blockData.getBlockData(position.x(), position.y() + 1, position.z());
        return ConnectionData.getConnectionHandler(blockAbove) == SNOW_HANDLER ? snowyState : bareState;
    }
}
