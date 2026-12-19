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
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections.providers.UserBlockData;
import java.util.Arrays;

public abstract class AbstractFenceConnectionHandler implements ConnectionHandler {
    private static final StairConnectionHandler STAIR_CONNECTION_HANDLER = new StairConnectionHandler();
    private final int[] connectedBlockStates = new int[statesSize()];
    private final int blockConnectionsTypeId;

    protected AbstractFenceConnectionHandler(String blockConnections) {
        this.blockConnectionsTypeId = blockConnections != null ? BlockFaceConnections.connectionTypeId(blockConnections) : -1;
        Arrays.fill(connectedBlockStates, -1);
    }

    void registerInitAction(final String key) {
        ConnectionData.registerInitAction(key, blockData -> {
            if (blockData.hasData("waterlogged") && blockData.getValue("waterlogged").equals("true")) {
                return;
            }

            ConnectionData.registerConnectionHandler(blockData.getSavedBlockStateId(), this);
            byte internalStateId = getStates(blockData);
            connectedBlockStates[internalStateId] = blockData.getSavedBlockStateId();
        });
    }

    protected byte getStates(WrappedBlockData blockData) {
        byte states = 0;
        if (blockData.getValue("east").equals("true")) states |= 1;
        if (blockData.getValue("north").equals("true")) states |= 2;
        if (blockData.getValue("south").equals("true")) states |= 4;
        if (blockData.getValue("west").equals("true")) states |= 8;
        return states;
    }

    protected byte getStates(UserConnection user, UserBlockData blockData, BlockPosition position) {
        byte states = 0;
        boolean pre1_12 = user.getProtocolInfo().serverProtocolVersion().olderThan(ProtocolVersion.v1_12);
        if (connects(BlockFace.EAST, getBlockData(user, blockData, position.getRelative(BlockFace.EAST)), pre1_12)) states |= 1;
        if (connects(BlockFace.NORTH, getBlockData(user, blockData, position.getRelative(BlockFace.NORTH)), pre1_12)) states |= 2;
        if (connects(BlockFace.SOUTH, getBlockData(user, blockData, position.getRelative(BlockFace.SOUTH)), pre1_12)) states |= 4;
        if (connects(BlockFace.WEST, getBlockData(user, blockData, position.getRelative(BlockFace.WEST)), pre1_12)) states |= 8;
        return states;
    }

    protected byte statesSize() {
        return 16;
    }

    /**
     * Returns the block state at the given position, with stairs already connected, given their
     * connection profiles depend on their connected shape.
     *
     * @param user      user connection
     * @param blockData block data to read from
     * @param position  position of the block
     * @return block state at the position
     */
    @Override
    public int getBlockData(UserConnection user, UserBlockData blockData, BlockPosition position) {
        return STAIR_CONNECTION_HANDLER.connect(user, blockData, position, blockData.getBlockData(position.x(), position.y(), position.z()));
    }

    @Override
    public int connect(UserConnection user, UserBlockData blockData, BlockPosition position, int blockState) {
        final int newBlockState = connectedBlockStates[getStates(user, blockData, position)];
        return newBlockState == -1 ? blockState : newBlockState;
    }

    protected boolean connects(BlockFace side, int blockState, boolean pre1_12) {
        // Same block: all of its non-waterlogged states are registered to this handler, see registerInitAction
        if (ConnectionData.getConnectionHandler(blockState) == this) return true;
        if (blockConnectionsTypeId == -1) return false;

        return ConnectionData.connectsTo(blockState, blockConnectionsTypeId, side.opposite(), pre1_12);
    }
}
