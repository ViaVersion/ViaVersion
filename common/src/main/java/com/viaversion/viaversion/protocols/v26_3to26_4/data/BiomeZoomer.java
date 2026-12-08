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
package com.viaversion.viaversion.protocols.v26_3to26_4.data;

import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;

/**
 * Converts noise biomes (one per 4x4x4 quart) to per block biomes, as sent to 26.4 clients.
 * <p>
 * Older clients picked the biome of a block out of the surrounding quarts with a seeded random offset to smooth borders,
 * this replicates that lookup. Quarts outside the chunk are taken from the closest quart inside it, as neighboring chunks
 * are not known here.
 */
public final class BiomeZoomer {

    private static final int QUARTS_PER_SECTION = 4;
    private static final int QUART_SIZE = 4 * 4 * 4;
    // Corner quarts of a section range from -1 to 4 on each axis
    private static final int CORNERS_PER_AXIS = QUARTS_PER_SECTION + 2;
    private static final int CORNERS = CORNERS_PER_AXIS * CORNERS_PER_AXIS * CORNERS_PER_AXIS;
    private static final long LCG_MULTIPLIER = 6364136223846793005L;
    private static final long LCG_INCREMENT = 1442695040888963407L;

    private BiomeZoomer() {
    }

    /**
     * Converts the noise biomes of all sections of a chunk to per block biomes.
     *
     * @param noiseBiomes  noise biome palettes of each section, from bottom to top
     * @param chunkX       chunk x coordinate
     * @param chunkZ       chunk z coordinate
     * @param minSectionY  section y coordinate of the lowest section
     * @param biomeZoomSeed hashed world seed
     * @return per block biome palettes of each section
     */
    public static DataPalette[] zoom(final DataPalette[] noiseBiomes, final int chunkX, final int chunkZ, final int minSectionY, final long biomeZoomSeed) {
        final DataPalette[] biomes = new DataPalette[noiseBiomes.length];
        final double[] fiddles = new double[CORNERS * 3];
        final int[] cornerBiomes = new int[CORNERS];
        for (int sectionIndex = 0; sectionIndex < noiseBiomes.length; sectionIndex++) {
            biomes[sectionIndex] = zoomSection(noiseBiomes, sectionIndex, chunkX, chunkZ, minSectionY + sectionIndex, biomeZoomSeed, fiddles, cornerBiomes);
        }
        return biomes;
    }

    private static DataPalette zoomSection(
        final DataPalette[] noiseBiomes, final int sectionIndex, final int chunkX, final int chunkZ, final int sectionY,
        final long seed, final double[] fiddles, final int[] cornerBiomes
    ) {
        // Collect the noise biomes of all quarts that may be picked by blocks in this section
        final int maxQuartY = noiseBiomes.length * QUARTS_PER_SECTION - 1;
        boolean singleBiome = true;
        for (int cornerX = 0; cornerX < CORNERS_PER_AXIS; cornerX++) {
            final int quartX = clamp(cornerX - 1, 0, QUARTS_PER_SECTION - 1);
            for (int cornerY = 0; cornerY < CORNERS_PER_AXIS; cornerY++) {
                final int quartY = clamp(sectionIndex * QUARTS_PER_SECTION + cornerY - 1, 0, maxQuartY);
                final DataPalette palette = noiseBiomes[quartY / QUARTS_PER_SECTION];
                for (int cornerZ = 0; cornerZ < CORNERS_PER_AXIS; cornerZ++) {
                    final int quartZ = clamp(cornerZ - 1, 0, QUARTS_PER_SECTION - 1);
                    final int biome = palette.idAt(palette.index(quartX, quartY % QUARTS_PER_SECTION, quartZ));
                    final int corner = cornerIndex(cornerX, cornerY, cornerZ);
                    cornerBiomes[corner] = biome;
                    singleBiome &= biome == cornerBiomes[0];
                }
            }
        }

        if (singleBiome) {
            final DataPaletteImpl palette = new DataPaletteImpl(ChunkSection.SIZE, 1);
            palette.addId(cornerBiomes[0]);
            return palette;
        }

        // Precompute the seeded offsets of each corner quart
        final int baseQuartX = chunkX * QUARTS_PER_SECTION - 1;
        final int baseQuartY = sectionY * QUARTS_PER_SECTION - 1;
        final int baseQuartZ = chunkZ * QUARTS_PER_SECTION - 1;
        for (int cornerX = 0; cornerX < CORNERS_PER_AXIS; cornerX++) {
            for (int cornerY = 0; cornerY < CORNERS_PER_AXIS; cornerY++) {
                for (int cornerZ = 0; cornerZ < CORNERS_PER_AXIS; cornerZ++) {
                    computeFiddles(seed, baseQuartX + cornerX, baseQuartY + cornerY, baseQuartZ + cornerZ, fiddles, cornerIndex(cornerX, cornerY, cornerZ) * 3);
                }
            }
        }

        final DataPaletteImpl palette = new DataPaletteImpl(ChunkSection.SIZE, QUART_SIZE);
        final int blockBaseX = chunkX << 4;
        final int blockBaseY = sectionY << 4;
        final int blockBaseZ = chunkZ << 4;
        for (int y = 0; y < 16; y++) {
            final int absY = blockBaseY + y - 2;
            final int parentY = (absY >> 2) - baseQuartY;
            final double fractY = (absY & 3) / 4.0;
            for (int z = 0; z < 16; z++) {
                final int absZ = blockBaseZ + z - 2;
                final int parentZ = (absZ >> 2) - baseQuartZ;
                final double fractZ = (absZ & 3) / 4.0;
                for (int x = 0; x < 16; x++) {
                    final int absX = blockBaseX + x - 2;
                    final int parentX = (absX >> 2) - baseQuartX;
                    final double fractX = (absX & 3) / 4.0;

                    int minCorner = 0;
                    double minFiddledDistance = Double.POSITIVE_INFINITY;
                    for (int i = 0; i < 8; i++) {
                        final boolean xEven = (i & 4) == 0;
                        final boolean yEven = (i & 2) == 0;
                        final boolean zEven = (i & 1) == 0;
                        final int corner = cornerIndex(xEven ? parentX : parentX + 1, yEven ? parentY : parentY + 1, zEven ? parentZ : parentZ + 1);
                        final double distanceX = xEven ? fractX : fractX - 1.0;
                        final double distanceY = yEven ? fractY : fractY - 1.0;
                        final double distanceZ = zEven ? fractZ : fractZ - 1.0;
                        final int fiddleIndex = corner * 3;
                        final double fiddledDistance = square(distanceZ + fiddles[fiddleIndex + 2])
                            + square(distanceY + fiddles[fiddleIndex + 1])
                            + square(distanceX + fiddles[fiddleIndex]);
                        if (minFiddledDistance > fiddledDistance) {
                            minCorner = corner;
                            minFiddledDistance = fiddledDistance;
                        }
                    }

                    palette.setIdAt(palette.index(x, y, z), cornerBiomes[minCorner]);
                }
            }
        }
        return palette;
    }

    private static void computeFiddles(final long seed, final int quartX, final int quartY, final int quartZ, final double[] fiddles, final int index) {
        long rval = seed;
        rval = next(rval, quartX);
        rval = next(rval, quartY);
        rval = next(rval, quartZ);
        rval = next(rval, quartX);
        rval = next(rval, quartY);
        rval = next(rval, quartZ);
        fiddles[index] = fiddle(rval);
        rval = next(rval, seed);
        fiddles[index + 1] = fiddle(rval);
        rval = next(rval, seed);
        fiddles[index + 2] = fiddle(rval);
    }

    private static long next(final long rval, final long value) {
        return rval * (rval * LCG_MULTIPLIER + LCG_INCREMENT) + value;
    }

    private static double fiddle(final long rval) {
        final double uniform = (double) Math.floorMod(rval >> 24, 1024) / 1024.0;
        return (uniform - 0.5) * 0.9;
    }

    private static double square(final double value) {
        return value * value;
    }

    private static int cornerIndex(final int x, final int y, final int z) {
        return (x * CORNERS_PER_AXIS + y) * CORNERS_PER_AXIS + z;
    }

    private static int clamp(final int value, final int min, final int max) {
        return value < min ? min : Math.min(value, max);
    }
}
