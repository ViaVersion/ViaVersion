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
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

class VineConnectionHandler implements ConnectionHandler {
    private static final IntSet VINES = new IntOpenHashSet();

    static void init() {
        final VineConnectionHandler connectionHandler = new VineConnectionHandler();
        ConnectionData.registerInitAction("minecraft:vine", blockData -> {
            VINES.add(blockData.getSavedBlockStateId());
            ConnectionData.registerConnectionHandler(blockData.getSavedBlockStateId(), connectionHandler);
        });
    }

    @Override
    public int connect(UserConnection user, UserBlockData blockData, BlockPosition position, int blockState) {
        if (isAttachedToBlock(blockData, position)) return blockState;

        BlockPosition upperPos = position.getRelative(BlockFace.TOP);
        int upperBlock = blockData.getBlockData(upperPos.x(), upperPos.y(), upperPos.z());
        if (VINES.contains(upperBlock) && isAttachedToBlock(blockData, upperPos)) return blockState;

        // Map to air if not attached to block, and upper block is also not a vine attached to a block
        return 0;
    }

    private static boolean isAttachedToBlock(UserBlockData blockData, BlockPosition position) {
        return isAttachedToBlock(blockData, position, BlockFace.EAST)
            || isAttachedToBlock(blockData, position, BlockFace.WEST)
            || isAttachedToBlock(blockData, position, BlockFace.NORTH)
            || isAttachedToBlock(blockData, position, BlockFace.SOUTH);
    }

    private static boolean isAttachedToBlock(UserBlockData blockData, BlockPosition position, BlockFace blockFace) {
        return ConnectionData.occludes(blockData.getBlockData(position.x() + blockFace.modX(), position.y(), position.z() + blockFace.modZ()));
    }
}
