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
package com.viaversion.viaversion.protocols.v1_16_4to1_17.storage;

import com.viaversion.viaversion.api.minecraft.ChunkPosition;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import java.util.LinkedHashMap;
import java.util.Map;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Block states of sections sent as partial chunk updates, so that later ones only need to send what changed.
 */
public final class PartialChunkStorage {

    private static final int MAX_CHUNKS = 32;
    private Map<Long, short[][]> chunks;

    public short[][] sections(final int chunkX, final int chunkZ, final int sectionCount) {
        if (chunks == null) {
            chunks = new LinkedHashMap<>(16, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(final Map.Entry<Long, short[][]> eldest) {
                    return size() > MAX_CHUNKS;
                }
            };
        }
        return chunks.computeIfAbsent(ChunkPosition.chunkKey(chunkX, chunkZ), key -> new short[sectionCount][]);
    }

    public boolean isEmpty() {
        return chunks == null || chunks.isEmpty();
    }

    public short @Nullable [] section(final int chunkX, final int sectionY, final int chunkZ) {
        if (isEmpty()) {
            return null;
        }

        final short[][] sections = chunks.get(ChunkPosition.chunkKey(chunkX, chunkZ));
        return sections != null && sectionY >= 0 && sectionY < sections.length ? sections[sectionY] : null;
    }

    public void setBlock(final int x, final int y, final int z, final int blockState) {
        final short[] section = section(x >> 4, y >> 4, z >> 4);
        if (section != null) {
            section[ChunkSection.index(x & 0xF, y & 0xF, z & 0xF)] = (short) blockState;
        }
    }

    public void removeChunk(final int chunkX, final int chunkZ) {
        if (chunks != null) {
            chunks.remove(ChunkPosition.chunkKey(chunkX, chunkZ));
        }
    }

    public void clear() {
        chunks = null;
    }
}
