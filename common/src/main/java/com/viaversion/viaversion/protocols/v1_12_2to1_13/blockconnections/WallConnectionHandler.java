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

public class WallConnectionHandler extends AbstractFenceConnectionHandler {

    static void init() {
        new WallConnectionHandler("cobbleWall").registerInitAction("minecraft:cobblestone_wall");
        new WallConnectionHandler("cobbleWall").registerInitAction("minecraft:mossy_cobblestone_wall");
    }

    public WallConnectionHandler(String blockConnections) {
        super(blockConnections);
    }

    @Override
    protected byte getStates(WrappedBlockData blockData) {
        byte states = super.getStates(blockData);
        if (blockData.getValue("up").equals("true")) states |= 16;
        return states;
    }

    @Override
    protected byte getStates(UserConnection user, UserBlockData blockData, BlockPosition position) {
        byte states = super.getStates(user, blockData, position);
        if (up(blockData, position, states)) states |= 16;
        return states;
    }

    @Override
    protected byte statesSize() {
        return 32;
    }

    private boolean up(UserBlockData blockData, BlockPosition position, byte states) {
        // Only straight walls with air above have no post, see BlockWall#getActualState
        boolean straight = states == (2 | 4) || states == (1 | 8);
        return !straight || blockData.getBlockData(position.x(), position.y() + 1, position.z()) != 0;
    }
}
