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
import com.viaversion.viaversion.api.minecraft.BlockFace;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections.providers.UserBlockData;
import java.util.Arrays;

public class RedstoneConnectionHandler implements ConnectionHandler {
    private static final int[] CONNECTED_BLOCK_STATES = new int[4096];
    private static final int BLOCK_CONNECTION_TYPE_ID = BlockFaceConnections.connectionTypeId("redstone");
    private static boolean[] redstone;
    private static int[] powerMappings;

    static void init() {
        redstone = new boolean[ConnectionData.blockStateCount()];
        powerMappings = new int[ConnectionData.blockStateCount()];
        Arrays.fill(CONNECTED_BLOCK_STATES, -1);

        final RedstoneConnectionHandler connectionHandler = new RedstoneConnectionHandler();
        ConnectionData.registerInitAction("minecraft:redstone_wire", blockData -> {
            int id = blockData.getSavedBlockStateId();
            redstone[id] = true;
            ConnectionData.registerConnectionHandler(id, connectionHandler);
            CONNECTED_BLOCK_STATES[getStates(blockData)] = id;
            powerMappings[id] = Integer.parseInt(blockData.getValue("power"));
        });
    }

    private static short getStates(WrappedBlockData data) {
        short b = 0;
        b |= getState(data.getValue("east"));
        b |= getState(data.getValue("north")) << 2;
        b |= getState(data.getValue("south")) << 4;
        b |= getState(data.getValue("west")) << 6;
        b |= Integer.parseInt(data.getValue("power")) << 8;
        return b;
    }

    private static int getState(String value) {
        return switch (value) {
            case "side" -> 1;
            case "up" -> 2;
            default -> 0; // Implicit "none"
        };
    }

    @Override
    public int connect(UserConnection user, UserBlockData blockData, BlockPosition position, int blockState) {
        int b = connects(blockData, position, BlockFace.EAST)
            | connects(blockData, position, BlockFace.NORTH) << 2
            | connects(blockData, position, BlockFace.SOUTH) << 4
            | connects(blockData, position, BlockFace.WEST) << 6
            | powerMappings[blockState] << 8;
        int connectedState = CONNECTED_BLOCK_STATES[b];
        return connectedState != -1 ? connectedState : blockState;
    }

    private int connects(UserBlockData blockData, BlockPosition position, BlockFace side) {
        final BlockPosition relative = position.getRelative(side);
        int blockState = blockData.getBlockData(relative.x(), relative.y(), relative.z());
        if (connects(side, blockState)) {
            return 1; //side
        }
        int up = blockData.getBlockData(relative.x(), relative.y() + 1, relative.z());
        if (isRedstone(up) && !ConnectionData.occludes(blockData.getBlockData(position.x(), position.y() + 1, position.z()))) {
            return 2; //"up"
        }
        int down = blockData.getBlockData(relative.x(), relative.y() - 1, relative.z());
        if (isRedstone(down) && !ConnectionData.occludes(blockState)) {
            return 1; //side
        }
        return 0; //none
    }

    private boolean connects(BlockFace side, int blockState) {
        return ConnectionData.connectsTo(blockState, BLOCK_CONNECTION_TYPE_ID, side.opposite(), false);
    }

    private static boolean isRedstone(int blockState) {
        boolean[] wires = redstone;
        return blockState >= 0 && blockState < wires.length && wires[blockState];
    }
}
