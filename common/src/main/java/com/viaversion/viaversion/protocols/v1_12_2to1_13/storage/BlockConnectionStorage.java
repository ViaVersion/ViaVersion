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
package com.viaversion.viaversion.protocols.v1_12_2to1_13.storage;

import com.google.common.collect.EvictingQueue;
import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections.ConnectionData;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.Queue;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.checkerframework.checker.nullness.qual.Nullable;

public class BlockConnectionStorage implements StorableObject {
    private final Long2ObjectMap<DataPalette> blockStorage = new Long2ObjectOpenHashMap<>();
    @SuppressWarnings("UnstableApiUsage")
    private final Queue<BlockPosition> modified = EvictingQueue.create(5);

    // Cache to retrieve section quicker
    private long lastIndex = -1;
    private DataPalette lastSection;

    public static void init() {
    }

    public void store(int x, int y, int z, int blockState) {
        long index = getChunkSectionIndex(x, y, z);
        DataPalette section = getSection(index);
        if (section == null) {
            if (blockState == 0) {
                // No need to store empty sections
                return;
            }

            section = new DataPaletteImpl(ChunkSection.SIZE);
            section.addId(0);
            blockStorage.put(index, section);
            lastSection = section;
            lastIndex = index;
        }

        section.setIdAt(encodeBlockPos(x, y, z), blockState);
    }

    /**
     * Stores a whole section, replacing previous data. The palette is kept as-is,
     * so any further modification of it will be reflected in this storage.
     *
     * @param chunkX        chunk x
     * @param chunkSectionY chunk section y
     * @param chunkZ        chunk z
     * @param blocks        blocks of the section
     */
    public void storeSection(int chunkX, int chunkSectionY, int chunkZ, DataPalette blocks) {
        long index = getChunkSectionIndex(chunkX << 4, chunkSectionY << 4, chunkZ << 4);
        blockStorage.put(index, blocks);
        if (lastIndex == index) {
            lastSection = blocks;
        }
    }

    /**
     * Returns whether the section might contain blocks with a connection handler.
     *
     * @param chunkX        chunk x
     * @param chunkSectionY chunk section y
     * @param chunkZ        chunk z
     * @return false if the section is known to hold no such blocks
     */
    public boolean hasConnectableBlocks(int chunkX, int chunkSectionY, int chunkZ) {
        DataPalette section = getSection(getChunkSectionIndex(chunkX << 4, chunkSectionY << 4, chunkZ << 4));
        if (section == null) {
            return false;
        }

        // Palette entries might no longer be in use, but are never removed
        for (int i = 0; i < section.size(); i++) {
            if (ConnectionData.connects(section.idByIndex(i))) {
                return true;
            }
        }
        return false;
    }

    public int get(int x, int y, int z) {
        long pair = getChunkSectionIndex(x, y, z);
        DataPalette section = getSection(pair);
        if (section == null) {
            return 0;
        }

        return section.idAt(encodeBlockPos(x, y, z));
    }

    public void remove(int x, int y, int z) {
        long index = getChunkSectionIndex(x, y, z);
        DataPalette section = getSection(index);
        if (section == null) {
            return;
        }

        section.setIdAt(encodeBlockPos(x, y, z), 0);
    }

    public void markModified(BlockPosition pos) {
        // Avoid saving the same pos twice
        if (!modified.contains(pos)) {
            this.modified.add(pos);
        }
    }

    public boolean recentlyModified(BlockPosition pos) {
        for (BlockPosition p : modified) {
            if (Math.abs(pos.x() - p.x()) + Math.abs(pos.y() - p.y()) + Math.abs(pos.z() - p.z()) <= 2) {
                return true;
            }
        }
        return false;
    }

    public void clear() {
        blockStorage.clear();
        lastSection = null;
        lastIndex = -1;
        modified.clear();
    }

    public void unloadChunk(int x, int z) {
        for (int y = 0; y < 16; y++) {
            unloadSection(x, y, z);
        }
    }

    public void unloadSection(int x, int y, int z) {
        removeSection(getChunkSectionIndex(x << 4, y << 4, z << 4));
    }

    private @Nullable DataPalette getSection(long index) {
        if (lastIndex == index) {
            return lastSection;
        }
        lastIndex = index;
        return lastSection = blockStorage.get(index);
    }

    private void removeSection(long index) {
        blockStorage.remove(index);
        if (lastIndex == index) {
            lastIndex = -1;
            lastSection = null;
        }
    }

    private static long getChunkSectionIndex(int x, int y, int z) {
        return (((x >> 4) & 0x3FFFFFFL) << 38) | (((y >> 4) & 0xFFFL) << 26) | ((z >> 4) & 0x3FFFFFFL);
    }

    private static int encodeBlockPos(int x, int y, int z) {
        return ChunkSection.index(x & 0xF, y & 0xF, z & 0xF);
    }
}
