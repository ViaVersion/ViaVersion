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
import java.util.List;
import java.util.Locale;
import org.checkerframework.checker.nullness.qual.Nullable;

public class StairConnectionHandler implements ConnectionHandler {
    private static final int[] CONNECTED_BLOCKS = new int[2048];
    private static StairData[] stairData;

    static void init() {
        final List<String> baseStairs = Arrays.asList(
            "minecraft:oak_stairs",
            "minecraft:cobblestone_stairs",
            "minecraft:brick_stairs",
            "minecraft:stone_brick_stairs",
            "minecraft:nether_brick_stairs",
            "minecraft:sandstone_stairs",
            "minecraft:spruce_stairs",
            "minecraft:birch_stairs",
            "minecraft:jungle_stairs",
            "minecraft:quartz_stairs",
            "minecraft:acacia_stairs",
            "minecraft:dark_oak_stairs",
            "minecraft:red_sandstone_stairs",
            "minecraft:purpur_stairs",
            "minecraft:prismarine_stairs",
            "minecraft:prismarine_brick_stairs",
            "minecraft:dark_prismarine_stairs"
        );

        stairData = new StairData[ConnectionData.blockStateCount()];
        Arrays.fill(CONNECTED_BLOCKS, -1);

        final StairConnectionHandler connectionHandler = new StairConnectionHandler();
        final ConnectionData.ConnectorInitAction action = blockData -> {
            int type = baseStairs.indexOf(blockData.getMinecraftKey());
            if (type == -1) return;

            if (blockData.getValue("waterlogged").equals("true")) return;

            byte shape;
            switch (blockData.getValue("shape")) {
                case "straight" -> shape = 0;
                case "inner_left" -> shape = 1;
                case "inner_right" -> shape = 2;
                case "outer_left" -> shape = 3;
                case "outer_right" -> shape = 4;
                default -> {
                    return;
                }
            }

            StairData data = new StairData(
                blockData.getValue("half").equals("bottom"),
                shape, (byte) type,
                BlockFace.valueOf(blockData.getValue("facing").toUpperCase(Locale.ROOT))
            );

            stairData[blockData.getSavedBlockStateId()] = data;
            CONNECTED_BLOCKS[getStates(data)] = blockData.getSavedBlockStateId();

            ConnectionData.registerConnectionHandler(blockData.getSavedBlockStateId(), connectionHandler);
        };
        for (String key : baseStairs) {
            ConnectionData.registerInitAction(key, action);
        }
    }

    private static short getStates(StairData stairData) {
        short s = 0;
        if (stairData.bottom()) s |= 1;
        s |= stairData.shape() << 1;
        s |= stairData.type() << 4;
        s |= stairData.facing().ordinal() << 9;
        return s;
    }

    @Override
    public int connect(UserConnection user, UserBlockData blockData, BlockPosition position, int blockState) {
        StairData stair = stairDataFor(blockState);
        if (stair == null) return blockState;

        short s = 0;
        if (stair.bottom()) s |= 1;
        s |= getShape(blockData, position, stair) << 1;
        s |= stair.type() << 4;
        s |= stair.facing().ordinal() << 9;

        int connectedState = CONNECTED_BLOCKS[s];
        return connectedState != -1 ? connectedState : blockState;
    }

    private static @Nullable StairData stairDataFor(int blockState) {
        StairData[] stairs = stairData;
        return stairs != null && blockState >= 0 && blockState < stairs.length ? stairs[blockState] : null;
    }

    private static @Nullable StairData stairDataFor(UserBlockData blockData, BlockPosition position) {
        return stairDataFor(blockData.getBlockData(position.x(), position.y(), position.z()));
    }

    private int getShape(UserBlockData blockData, BlockPosition position, StairData stair) {
        BlockFace facing = stair.facing();

        StairData relativeStair = stairDataFor(blockData, position.getRelative(facing));
        if (relativeStair != null && relativeStair.bottom() == stair.bottom()) {
            BlockFace facing2 = relativeStair.facing();
            if (facing.axis() != facing2.axis() && checkOpposite(blockData, stair, position, facing2.opposite())) {
                return facing2 == rotateAntiClockwise(facing) ? 3 : 4; // outer_left : outer_right
            }
        }

        relativeStair = stairDataFor(blockData, position.getRelative(facing.opposite()));
        if (relativeStair != null && relativeStair.bottom() == stair.bottom()) {
            BlockFace facing2 = relativeStair.facing();
            if (facing.axis() != facing2.axis() && checkOpposite(blockData, stair, position, facing2)) {
                return facing2 == rotateAntiClockwise(facing) ? 1 : 2; // inner_left : inner_right
            }
        }

        return 0; // straight
    }

    private boolean checkOpposite(UserBlockData blockData, StairData stair, BlockPosition position, BlockFace face) {
        StairData relativeStair = stairDataFor(blockData, position.getRelative(face));
        return relativeStair == null || relativeStair.facing() != stair.facing() || relativeStair.bottom() != stair.bottom();
    }

    private BlockFace rotateAntiClockwise(BlockFace face) {
        return switch (face) {
            case NORTH -> BlockFace.WEST;
            case SOUTH -> BlockFace.EAST;
            case EAST -> BlockFace.NORTH;
            case WEST -> BlockFace.SOUTH;
            default -> face;
        };
    }

    private record StairData(boolean bottom, byte shape, byte type, BlockFace facing) {
    }
}
