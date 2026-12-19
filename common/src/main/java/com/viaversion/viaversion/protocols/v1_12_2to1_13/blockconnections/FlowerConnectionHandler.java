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

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockFace;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections.providers.UserBlockData;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;


public class FlowerConnectionHandler implements ConnectionHandler {
    private static final String[] BASE_FLOWERS = {
        "minecraft:rose_bush",
        "minecraft:sunflower",
        "minecraft:peony",
        "minecraft:tall_grass",
        "minecraft:large_fern",
        "minecraft:lilac"
    };
    private static final Int2IntMap FLOWERS = new Int2IntOpenHashMap();

    static void init() {
        final FlowerConnectionHandler handler = new FlowerConnectionHandler();
        final ConnectionData.ConnectorInitAction action = blockData -> {
            ConnectionData.registerConnectionHandler(blockData.getSavedBlockStateId(), handler);
            if (blockData.getValue("half").equals("lower")) {
                blockData.set("half", "upper");
                FLOWERS.put(blockData.getSavedBlockStateId(), blockData.getBlockStateId());
            }
        };
        for (String key : BASE_FLOWERS) {
            ConnectionData.registerInitAction(key, action);
        }
    }

    @Override
    public int connect(UserConnection user, UserBlockData blockData, BlockPosition position, int blockState) {
        int blockBelowId = getBlockData(user, blockData, position.getRelative(BlockFace.BOTTOM));
        int connectBelow = FLOWERS.get(blockBelowId);
        if (connectBelow != 0) {
            int blockAboveId = getBlockData(user, blockData, position.getRelative(BlockFace.TOP));
            if (Via.getConfig().isStemWhenBlockAbove()) {
                if (blockAboveId == 0) {
                    return connectBelow;
                }
            } else if (!FLOWERS.containsKey(blockAboveId)) {
                return connectBelow;
            }
        }
        return blockState;
    }
}
