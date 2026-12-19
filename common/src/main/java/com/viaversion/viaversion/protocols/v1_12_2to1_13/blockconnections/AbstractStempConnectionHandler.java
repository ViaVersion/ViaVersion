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
import java.util.Arrays;
import java.util.Locale;

public abstract class AbstractStempConnectionHandler implements ConnectionHandler {
    private static final BlockFace[] BLOCK_FACES = {BlockFace.EAST, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST};

    private final IntSet blockId = new IntOpenHashSet();
    private final int baseStateId;

    private final int[] stemps = new int[BlockFace.values().length]; // Attached stem state by face ordinal

    protected AbstractStempConnectionHandler(String baseStateId) {
        this.baseStateId = ConnectionData.getId(baseStateId);
        Arrays.fill(stemps, this.baseStateId);
    }

    void registerInitActions(final String stemKey, final String blockId, final String toKey) {
        ConnectionData.registerInitAction(stemKey, blockData -> {
            if (blockData.getSavedBlockStateId() == baseStateId) {
                ConnectionData.registerConnectionHandler(baseStateId, this);
            }
        });
        ConnectionData.registerInitAction(blockId, blockData -> {
            this.blockId.add(blockData.getSavedBlockStateId());
            ConnectionData.registerConnectionHandler(blockData.getSavedBlockStateId(), this);
        });
        ConnectionData.registerInitAction(toKey, blockData -> {
            String facing = blockData.getValue("facing").toUpperCase(Locale.ROOT);
            stemps[BlockFace.valueOf(facing).ordinal()] = blockData.getSavedBlockStateId();
        });
    }

    @Override
    public int connect(UserConnection user, UserBlockData blockData, BlockPosition position, int blockState) {
        if (blockState != baseStateId) {
            return blockState;
        }
        for (BlockFace blockFace : BLOCK_FACES) {
            if (blockId.contains(getBlockData(user, blockData, position.getRelative(blockFace)))) {
                return stemps[blockFace.ordinal()];
            }
        }
        return baseStateId;
    }
}
