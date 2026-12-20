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
import com.viaversion.viaversion.util.Key;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class FireConnectionHandler implements ConnectionHandler {
    private static final String[] WOOD_TYPES = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak"};
    private static final String[] COLORS = {
        "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
        "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"
    };
    private static final IntSet FLAMMABLE_BLOCKS = new IntOpenHashSet();
    private static final IntSet FLAMMABLE_BLOCKS_1_8 = new IntOpenHashSet();

    private static Support[] supports = new Support[0];
    private final int[] connectedBlocks = new int[32];

    private enum Support {
        ALWAYS, ONLY_1_8, SINCE_1_9, BEFORE_1_11, SINCE_1_11
    }

    private static void addWoodTypes(Set<String> set, String suffix) {
        for (String woodType : WOOD_TYPES) {
            set.add(Key.namespaced(woodType + suffix));
        }
    }

    private static void addColorTypes(Set<String> set, String suffix) {
        for (String color : COLORS) {
            set.add(Key.namespaced(color + suffix));
        }
    }

    static void init() {
        supports = new Support[ConnectionData.blockStateCount()];
        Set<String> flammableIds = new HashSet<>(List.of(
            "minecraft:tnt", "minecraft:vine", "minecraft:bookshelf", "minecraft:hay_block", "minecraft:coal_block",
            "minecraft:dead_bush", "minecraft:grass", "minecraft:fern", "minecraft:tall_grass", "minecraft:large_fern",
            "minecraft:dandelion", "minecraft:poppy", "minecraft:blue_orchid", "minecraft:allium", "minecraft:azure_bluet",
            "minecraft:red_tulip", "minecraft:orange_tulip", "minecraft:white_tulip", "minecraft:pink_tulip",
            "minecraft:oxeye_daisy", "minecraft:sunflower", "minecraft:lilac", "minecraft:rose_bush", "minecraft:peony"
        ));
        addWoodTypes(flammableIds, "_wood");
        addWoodTypes(flammableIds, "_slab");
        addWoodTypes(flammableIds, "_log");
        addWoodTypes(flammableIds, "_planks");
        addWoodTypes(flammableIds, "_leaves");
        addWoodTypes(flammableIds, "_fence");
        addWoodTypes(flammableIds, "_fence_gate");
        addWoodTypes(flammableIds, "_stairs");
        addColorTypes(flammableIds, "_wool");
        addColorTypes(flammableIds, "_carpet");

        for (String id : flammableIds) {
            boolean flammableIn1_8 = !id.equals("minecraft:acacia_stairs") && !id.equals("minecraft:dark_oak_stairs");
            ConnectionData.registerInitAction(id, blockData -> {
                int state = blockData.getSavedBlockStateId();
                FLAMMABLE_BLOCKS.add(state);
                if (flammableIn1_8) FLAMMABLE_BLOCKS_1_8.add(state);
            });
        }

        // Each age has its own set of shapes. Updating a connection must not change the age.
        FireConnectionHandler[] byAge = new FireConnectionHandler[16];
        for (int age = 0; age < byAge.length; age++) {
            byAge[age] = new FireConnectionHandler();
        }
        ConnectionData.registerInitAction("minecraft:fire", blockData -> {
            int id = blockData.getSavedBlockStateId();
            FireConnectionHandler handler = byAge[Integer.parseInt(blockData.getValue("age"))];
            handler.connectedBlocks[getStates(blockData)] = id;
            ConnectionData.registerConnectionHandler(id, handler);
        });
    }

    // A solid upper face is not quite the same as an occluding block.
    static void registerSupport(String identifier, String key, int id) {
        supports[id] = switch (identifier) {
            case "minecraft:glowstone" -> null;
            case "minecraft:hopper", "minecraft:redstone_block", "minecraft:observer" -> Support.ALWAYS;
            case "minecraft:end_portal_frame" -> Support.ONLY_1_8;
            case "minecraft:piston", "minecraft:sticky_piston" ->
                key.contains("extended=false") || key.contains("facing=down") ? Support.SINCE_1_9 : null;
            case "minecraft:piston_head" -> key.contains("facing=up") ? Support.SINCE_1_9 : null;
            case "minecraft:snow" -> switch (key) {
                case "snow[layers=7]" -> Support.BEFORE_1_11;
                case "snow[layers=8]" -> Support.SINCE_1_11;
                default -> null;
            };
            default -> ConnectionData.occludes(id)
                || (identifier.endsWith("_slab") && key.contains("type=top"))
                || (identifier.endsWith("_stairs") && key.contains("half=top")) ? Support.ALWAYS : null;
        };
    }

    static boolean needsStorage(int id) {
        return id >= 0 && id < supports.length && (supports[id] != null || FLAMMABLE_BLOCKS.contains(id));
    }

    private static boolean hasSolidTop(ProtocolVersion version, int id) {
        if (id < 0 || id >= supports.length) return false;
        Support support = supports[id];
        if (support == null) return false;
        return switch (support) {
            case ALWAYS -> true;
            case ONLY_1_8 -> version.olderThan(ProtocolVersion.v1_9);
            case SINCE_1_9 -> version.newerThanOrEqualTo(ProtocolVersion.v1_9);
            case BEFORE_1_11 -> version.olderThan(ProtocolVersion.v1_11);
            case SINCE_1_11 -> version.newerThanOrEqualTo(ProtocolVersion.v1_11);
        };
    }

    private static byte getStates(WrappedBlockData blockData) {
        byte states = 0;
        if (blockData.getValue("east").equals("true")) states |= 1;
        if (blockData.getValue("north").equals("true")) states |= 2;
        if (blockData.getValue("south").equals("true")) states |= 4;
        if (blockData.getValue("up").equals("true")) states |= 8;
        if (blockData.getValue("west").equals("true")) states |= 16;
        return states;
    }

    @Override
    public int connect(UserConnection user, UserBlockData blockData, BlockPosition position, int blockState) {
        // Legacy fire only attaches to adjacent blocks when it cannot burn on the ground.
        ProtocolVersion version = user.getProtocolInfo().serverProtocolVersion();
        IntSet flammable = version.olderThan(ProtocolVersion.v1_9) ? FLAMMABLE_BLOCKS_1_8 : FLAMMABLE_BLOCKS;
        int below = blockData.getBlockData(position.x(), position.y() - 1, position.z());
        if (hasSolidTop(version, below) || flammable.contains(below)) {
            return connectedBlocks[0];
        }

        byte states = 0;
        if (flammable.contains(getBlockData(user, blockData, position.getRelative(BlockFace.EAST)))) states |= 1;
        if (flammable.contains(getBlockData(user, blockData, position.getRelative(BlockFace.NORTH)))) states |= 2;
        if (flammable.contains(getBlockData(user, blockData, position.getRelative(BlockFace.SOUTH)))) states |= 4;
        if (flammable.contains(getBlockData(user, blockData, position.getRelative(BlockFace.TOP)))) states |= 8;
        if (flammable.contains(getBlockData(user, blockData, position.getRelative(BlockFace.WEST)))) states |= 16;
        return connectedBlocks[states];
    }
}
