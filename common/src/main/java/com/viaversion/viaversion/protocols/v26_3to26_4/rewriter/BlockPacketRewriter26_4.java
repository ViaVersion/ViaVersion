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
package com.viaversion.viaversion.protocols.v26_3to26_4.rewriter;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.ChunkPosition;
import com.viaversion.viaversion.api.minecraft.chunks.*;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType1_21_5;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType26_4;
import com.viaversion.viaversion.api.type.types.chunk.ChunkType26_1;
import com.viaversion.viaversion.api.type.types.chunk.ChunkType26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.ProtocolStorables26_4;
import com.viaversion.viaversion.rewriter.block.BlockRewriter1_21_5;
import com.viaversion.viaversion.util.CompactArrayUtil;
import com.viaversion.viaversion.util.MathUtil;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Arrays;

import static com.viaversion.viaversion.util.MathUtil.ceilLog2;

public final class BlockPacketRewriter26_4 extends BlockRewriter1_21_5<ClientboundPacket26_3> {

    public BlockPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol, ChunkType26_1::new, ChunkType26_4::new);
    }

    public void registerChunksBiomes(final ClientboundPacket26_3 packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            final EntityTracker tracker = protocol.getEntityRewriter().tracker(wrapper.user());
            final int globalPaletteBiomeBits = ceilLog2(tracker.biomesSent());
            final Type<DataPalette[]> biomesType = new ChunkBiomesType1_21_5(tracker.currentWorldSectionHeight(), globalPaletteBiomeBits);
            final Type<DataPalette[]> newBiomesType = new ChunkBiomesType26_4(tracker.currentWorldSectionHeight(), globalPaletteBiomeBits);

            final int size = wrapper.passthrough(Types.VAR_INT);
            for (int i = 0; i < size; i++) {
                final ChunkPosition position = wrapper.passthrough(Types.CHUNK_POSITION);
                final DataPalette[] biomes = wrapper.passthroughAndMap(biomesType, newBiomesType);
                upgradeBiomes(wrapper.user(), biomes, position.chunkX(), position.chunkZ());
            }
        });
    }

    @Override
    public Chunk handleChunk1_18(final PacketWrapper wrapper) {
        final Chunk chunk = super.handleChunk1_18(wrapper);
        final ChunkSection[] sections = chunk.getSections();
        final DataPalette[] biomes = new DataPalette[sections.length];
        for (int i = 0; i < sections.length; i++) {
            biomes[i] = sections[i].palette(PaletteType.BIOMES);
        }

        upgradeBiomes(wrapper.user(), biomes, chunk.getX(), chunk.getZ());
        for (int i = 0; i < sections.length; i++) {
            sections[i].addPalette(PaletteType.BIOMES, biomes[i]);
        }
        return chunk;
    }

    private void upgradeBiomes(final UserConnection connection, final DataPalette[] biomes, final int chunkX, final int chunkZ) {
        if (connection.getProtocolInfo().serverProtocolVersion().olderThan(ProtocolVersion.v1_15)) {
            expandBiomes1_15(biomes);
            return;
        }
        if (!Via.getConfig().emulate26_3BiomeZoom()) {
            expandBiomes(biomes);
            return;
        }

        final EntityTracker tracker = protocol.getEntityRewriter().tracker(connection);
        final ProtocolStorables26_4 storables = connection.storables(protocol);
        zoomBiomes(biomes, chunkX, chunkZ, tracker.currentMinY() >> 4, storables.biomeZoomSeed());
    }

    // Biomes are now sent per block instead of 4x4x4 quarts...
    // Which means 16x the amount of biome data sent whenever it isn't a single value storage!
    private static void expandBiomes(final DataPalette[] biomes) {
        byte[] indexes = null;
        for (int section = 0; section < biomes.length; section++) {
            final DataPalette quarts = biomes[section];
            final int paletteSize = quarts.size();
            final DataPaletteImpl expanded = new DataPaletteImpl(ChunkSection.SIZE, paletteSize);
            for (int i = 0; i < paletteSize; i++) {
                expanded.addId(quarts.idByIndex(i));
            }
            biomes[section] = expanded;
            if (paletteSize <= 1) {
                continue;
            }

            if (indexes == null) {
                indexes = new byte[ChunkSection.SIZE];
            }

            // Fill by quarts instead of reading it block by block
            for (int quartY = 0; quartY < 4; quartY++) {
                final int layerStart = quartY << 10;
                for (int quartZ = 0; quartZ < 4; quartZ++) {
                    final int rowStart = layerStart | quartZ << 6;
                    for (int quartX = 0; quartX < 4; quartX++) {
                        final int start = rowStart | quartX << 2;
                        Arrays.fill(indexes, start, start + 4, (byte) quarts.paletteIndexAt(quarts.index(quartX, quartY, quartZ)));
                    }
                    for (int z = 1; z < 4; z++) {
                        System.arraycopy(indexes, rowStart, indexes, rowStart + (z << 4), 16);
                    }
                }
                for (int y = 1; y < 4; y++) {
                    System.arraycopy(indexes, layerStart, indexes, layerStart + (y << 8), 256);
                }
            }
            setPaletteIndexes(expanded, indexes);
        }
    }

    // <1.15 biomes are one per column, we save the columns in the 1.15 rewriter, so we can expand them here.
    // This operates on the whole chunk instead of specific sections
    private static void expandBiomes1_15(final DataPalette[] sections) {
        // 1.15 rewriter copies 256 entries and the source palettes are 64 entries each
        final IntArrayList ids = new IntArrayList(4);
        final byte[] columns = new byte[256];
        for (int column = 0; column < 256; column++) {
            final int id = sections[column >> 6].idAt(column & 63);
            int index = ids.indexOf(id);
            if (index == -1) {
                index = ids.size();
                ids.add(id);
            }
            columns[column] = (byte) index;
        }

        // palettes are identical in each section because 1.14 only has column-wise data, so just replicate them
        final int size = ids.size();
        final int bitsPerValue = ceilLog2(size);
        long[] packed = null;
        if (size > 1) {
            final byte[] indexes = new byte[ChunkSection.SIZE];
            for (int y = 0; y < 16; y++) {
                System.arraycopy(columns, 0, indexes, y << 8, 256);
            }
            packed = pack(indexes, bitsPerValue);
        }

        for (int i = 0; i < sections.length; i++) {
            final DataPaletteImpl section = new DataPaletteImpl(ChunkSection.SIZE, size);
            for (int j = 0; j < size; j++) {
                section.addId(ids.getInt(j));
            }
            if (packed != null) {
                section.setPaletteIndexes(packed, bitsPerValue, 64 / bitsPerValue);
            }
            sections[i] = section;
        }
    }

    // Pack immediately to avoid expanding the storage
    private static void setPaletteIndexes(final DataPaletteImpl palette, final byte[] indexes) {
        final int bitsPerValue = ceilLog2(palette.size());
        palette.setPaletteIndexes(pack(indexes, bitsPerValue), bitsPerValue, 64 / bitsPerValue);
    }

    private static long[] pack(final byte[] indexes, final int bitsPerValue) {
        final int valuesPerLong = 64 / bitsPerValue;
        final long[] packed = new long[(ChunkSection.SIZE + valuesPerLong - 1) / valuesPerLong];
        CompactArrayUtil.packWithPadding(indexes, packed, bitsPerValue);
        return packed;
    }

    // Zooms like the 26.3 client did in BiomeManager#getBiome, which 26.4 servers now do when generating chunks
    // Quarts of neighboring chunks are unknown here, so corners outside of the chunk are clamped to its edge
    private static void zoomBiomes(final DataPalette[] biomes, final int chunkX, final int chunkZ, final int minSectionY, final long seed) {
        final DataPalette[] quarts = biomes.clone();
        final int maxQuartY = quarts.length * 4 - 1;
        final int[] window = new int[6 * 16];
        final int[] ids = new int[window.length];
        final int[] corners = new int[8];
        final double[] fiddles = new double[6 * 6 * 6 * 3];
        final double[] squares = new double[3 * 8 * 4];
        final byte[] indexes = new byte[ChunkSection.SIZE];
        for (int section = 0; section < quarts.length; section++) {
            // Corners reach one quart below and above the section, clamped to the world height like ChunkAccess#getNoiseBiome
            int size = 0;
            for (int i = 0; i < window.length; i++) {
                final int quartY = MathUtil.clamp(section * 4 + (i >> 4) - 1, 0, maxQuartY);
                final DataPalette palette = quarts[quartY >> 2];
                final int id = palette.size() == 1 ? palette.idByIndex(0) : palette.idAt((quartY & 3) << 4 | i & 15);
                int index = 0;
                while (index < size && ids[index] != id) {
                    index++;
                }
                if (index == size) {
                    ids[size++] = id;
                }
                window[i] = index;
            }

            final DataPaletteImpl zoomed = new DataPaletteImpl(ChunkSection.SIZE, size);
            for (int i = 0; i < size; i++) {
                zoomed.addId(ids[i]);
            }
            biomes[section] = zoomed;
            if (size == 1) {
                continue;
            }

            computeFiddles(fiddles, seed, chunkX * 4, (minSectionY + section) * 4, chunkZ * 4);
            zoomSection(indexes, window, corners, fiddles, squares);
            setPaletteIndexes(zoomed, indexes);
        }
    }

    private static void zoomSection(final byte[] indexes, final int[] window, final int[] corners, final double[] fiddles, final double[] squares) {
        // Blocks are shifted by half a quart, so each parent quart covers the blocks from parent * 4 + 2 to parent * 4 + 5
        for (int parentY = -1; parentY < 4; parentY++) {
            final int minY = Math.max(0, parentY * 4 + 2);
            final int maxY = Math.min(15, parentY * 4 + 5);
            for (int parentZ = -1; parentZ < 4; parentZ++) {
                final int minZ = Math.max(0, parentZ * 4 + 2);
                final int maxZ = Math.min(15, parentZ * 4 + 5);
                for (int parentX = -1; parentX < 4; parentX++) {
                    final int minX = Math.max(0, parentX * 4 + 2);
                    final int maxX = Math.min(15, parentX * 4 + 5);

                    boolean uniform = true;
                    for (int i = 0; i < 8; i++) {
                        final int cornerX = MathUtil.clamp(parentX + (i >> 2 & 1), 0, 3);
                        final int cornerZ = MathUtil.clamp(parentZ + (i & 1), 0, 3);
                        corners[i] = window[(parentY + (i >> 1 & 1) + 1) << 4 | cornerZ << 2 | cornerX];
                        uniform &= corners[i] == corners[0];
                    }

                    if (uniform) {
                        for (int y = minY; y <= maxY; y++) {
                            for (int z = minZ; z <= maxZ; z++) {
                                for (int x = minX; x <= maxX; x++) {
                                    indexes[(y << 4 | z) << 4 | x] = (byte) corners[0];
                                }
                            }
                        }
                        continue;
                    }

                    computeSquares(squares, fiddles, parentX, parentY, parentZ);
                    for (int y = minY; y <= maxY; y++) {
                        final int squareY = 32 + (y - 2 & 3);
                        for (int z = minZ; z <= maxZ; z++) {
                            final int squareZ = 64 + (z - 2 & 3);
                            for (int x = minX; x <= maxX; x++) {
                                final int squareX = x - 2 & 3;
                                int closest = 0;
                                double minDistance = Double.POSITIVE_INFINITY;
                                for (int i = 0; i < 8; i++) {
                                    // Same summation order as BiomeManager#getFiddledDistance to get identical results
                                    final double distance = squares[squareZ + i * 4] + squares[squareY + i * 4] + squares[squareX + i * 4];
                                    if (minDistance > distance) {
                                        minDistance = distance;
                                        closest = i;
                                    }
                                }
                                indexes[(y << 4 | z) << 4 | x] = (byte) corners[closest];
                            }
                        }
                    }
                }
            }
        }
    }

    // Squared fiddled distance per axis, corner and block offset within the parent quart, as each axis only depends on its own offset
    private static void computeSquares(final double[] squares, final double[] fiddles, final int parentX, final int parentY, final int parentZ) {
        for (int i = 0; i < 8; i++) {
            final int offsetX = i >> 2 & 1;
            final int offsetY = i >> 1 & 1;
            final int offsetZ = i & 1;
            final int fiddleIndex = (((parentY + offsetY + 1) * 6 + parentZ + offsetZ + 1) * 6 + parentX + offsetX + 1) * 3;
            for (int fract = 0; fract < 4; fract++) {
                final double distanceX = fract * 0.25 - offsetX + fiddles[fiddleIndex];
                final double distanceY = fract * 0.25 - offsetY + fiddles[fiddleIndex + 1];
                final double distanceZ = fract * 0.25 - offsetZ + fiddles[fiddleIndex + 2];
                squares[i * 4 + fract] = distanceX * distanceX;
                squares[32 + i * 4 + fract] = distanceY * distanceY;
                squares[64 + i * 4 + fract] = distanceZ * distanceZ;
            }
        }
    }

    // Fiddle offsets of the 6x6x6 corners around the section, using their unclamped position
    private static void computeFiddles(final double[] fiddles, final long seed, final int minQuartX, final int minQuartY, final int minQuartZ) {
        int index = 0;
        for (int y = minQuartY - 1; y < minQuartY + 5; y++) {
            for (int z = minQuartZ - 1; z < minQuartZ + 5; z++) {
                for (int x = minQuartX - 1; x < minQuartX + 5; x++) {
                    long rval = seed;
                    rval = nextRandom(rval, x);
                    rval = nextRandom(rval, y);
                    rval = nextRandom(rval, z);
                    rval = nextRandom(rval, x);
                    rval = nextRandom(rval, y);
                    rval = nextRandom(rval, z);
                    fiddles[index++] = fiddle(rval);
                    rval = nextRandom(rval, seed);
                    fiddles[index++] = fiddle(rval);
                    rval = nextRandom(rval, seed);
                    fiddles[index++] = fiddle(rval);
                }
            }
        }
    }

    private static long nextRandom(final long rval, final long increment) {
        return rval * (rval * 6364136223846793005L + 1442695040888963407L) + increment;
    }

    private static double fiddle(final long rval) {
        return (Math.floorMod(rval >> 24, 1024) / 1024.0 - 0.5) * 0.9;
    }
}
